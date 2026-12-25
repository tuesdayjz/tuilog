package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.export.ExportService
import com.example.data.model.ComposerDraft
import com.example.data.model.GeneratedToken
import com.example.data.model.MuseToken
import com.example.data.model.Post
import com.example.data.model.PostLink
import com.example.data.model.PostSource
import com.example.data.model.ToastLevel
import com.example.data.model.TuiToast
import com.example.data.model.UiState
import com.example.data.repository.LocalTuiPrefs
import com.example.data.repository.MEDIA_REF_PREFIX
import com.example.data.repository.MediaRepository
import com.example.data.repository.MuseRepository
import com.example.data.repository.PostRepository
import com.example.data.repository.PreferencesRepository
import com.example.ui.theme.TuiFontSizePreset
import com.example.ui.theme.TuiFrameStyle
import com.example.ui.theme.TuiThemeId
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TuiLogViewModel(
    val userId: String,
    private val postRepository: PostRepository,
    private val mediaRepository: MediaRepository,
    private val museRepository: MuseRepository,
    private val preferencesRepository: PreferencesRepository,
) : ViewModel() {

    val postsState: StateFlow<UiState<List<Post>>> = combine(
        postRepository.observePosts(userId),
        postRepository.observeMusePosts(userId),
    ) { ownPosts, musePosts ->
        mergeAndDedupePosts(ownPosts, musePosts)
    }
        .map<List<Post>, UiState<List<Post>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            emit(UiState.Error(root.message ?: "SYNC FAILED"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    private fun mergeAndDedupePosts(ownPosts: List<Post>, musePosts: List<Post>): List<Post> {
        val museByExtId = musePosts
            .mapNotNull { post ->
                post.externalId?.trim()?.takeIf(String::isNotEmpty)?.let { it to post }
            }
            .toMap()

        val seenExternalIds = mutableSetOf<String>()
        val merged = mutableListOf<Post>()

        for (post in ownPosts) {
            val ext = post.externalId?.trim()?.takeIf(String::isNotEmpty)
            if (ext == null || seenExternalIds.add(ext)) {
                val matchingMuse = ext?.let { museByExtId[it] }
                val enriched = if (post.author.isBlank() && matchingMuse != null && matchingMuse.author.isNotBlank()) {
                    post.copy(author = matchingMuse.author)
                } else {
                    post
                }
                merged.add(enriched)
            }
        }
        for (post in musePosts) {
            val ext = post.externalId?.trim()?.takeIf(String::isNotEmpty)
            if (ext == null || seenExternalIds.add(ext)) {
                merged.add(post)
            }
        }

        return merged.sortedWith(
            compareByDescending<Post> { it.createdAt?.seconds ?: 0L }
                .thenByDescending { it.createdAt?.nanoseconds ?: 0 }
        )
    }

    val tokensState: StateFlow<UiState<List<MuseToken>>> = museRepository.observeTokens(userId)
        .map<List<MuseToken>, UiState<List<MuseToken>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            emit(UiState.Error(root.message ?: "TOKEN SYNC FAILED"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    private val _toast = MutableStateFlow<TuiToast?>(null)
    val toast: StateFlow<TuiToast?> = _toast.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isRelaySyncing = MutableStateFlow(false)
    val isRelaySyncing: StateFlow<Boolean> = _isRelaySyncing.asStateFlow()

    private val _revealedToken = MutableStateFlow<GeneratedToken?>(null)
    val revealedToken: StateFlow<GeneratedToken?> = _revealedToken.asStateFlow()

    private val _composerDraft = MutableStateFlow<ComposerDraft?>(null)
    val composerDraft: StateFlow<ComposerDraft?> = _composerDraft.asStateFlow()

    private val _mediaBytesMap = MutableStateFlow<Map<String, ByteArray>>(emptyMap())
    val mediaBytesMap: StateFlow<Map<String, ByteArray>> = _mediaBytesMap.asStateFlow()

    private val _lastSyncMessage = MutableStateFlow<String?>(null)
    val lastSyncMessage: StateFlow<String?> = _lastSyncMessage.asStateFlow()

    private var activePrefs: LocalTuiPrefs = LocalTuiPrefs()

    init {
        viewModelScope.launch {
            preferencesRepository.localPrefsFlow.collect { local ->
                activePrefs = local
            }
        }
        viewModelScope.launch {
            preferencesRepository.observeCloudPreferences(userId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { cloud ->
                    if (cloud != null) {
                        preferencesRepository.applyCloudToLocal(cloud)
                    }
                }
        }
    }

    fun showToast(level: ToastLevel, message: String) {
        val t = TuiToast(level = level, message = message)
        _toast.value = t
        viewModelScope.launch {
            delay(3200)
            if (_toast.value?.id == t.id) {
                _toast.value = null
            }
        }
    }

    fun dismissToast() {
        _toast.value = null
    }

    fun openComposer(draft: ComposerDraft = ComposerDraft()) {
        _composerDraft.value = draft
    }

    fun closeComposer() {
        _composerDraft.value = null
    }

    fun dismissRevealedToken() {
        _revealedToken.value = null
    }

    fun loadMediaIfNeeded(ref: String) {
        if (!ref.startsWith(MEDIA_REF_PREFIX)) return
        val mediaId = ref.removePrefix(MEDIA_REF_PREFIX)
        if (_mediaBytesMap.value.containsKey(mediaId)) return
        viewModelScope.launch {
            mediaRepository.fetchMediaBytes(mediaId)
                .onSuccess { bytes ->
                    _mediaBytesMap.value = _mediaBytesMap.value + (mediaId to bytes)
                }
        }
    }

    fun publishPost(
        text: String,
        links: List<PostLink>,
        existingImageRefs: List<String>,
        newImageUris: List<Uri>,
        newImageUrls: List<String>,
        source: PostSource = PostSource.APP,
        parentPost: Post? = null,
        editingPost: Post? = null,
        onComplete: () -> Unit = {},
    ) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val uploadedRefs = mutableListOf<String>()
                for (uri in newImageUris) {
                    val uploadResult = mediaRepository.uploadImageUri(uri)
                    val ref = uploadResult.getOrElse { err ->
                        showToast(ToastLevel.ERR, err.message ?: "UPLOAD FAILED")
                        return@launch
                    }
                    uploadedRefs.add(ref)
                }
                val finalImageRefs = (existingImageRefs + uploadedRefs + newImageUrls)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(2)

                val result = if (editingPost != null) {
                    postRepository.updatePost(
                        postId = editingPost.id,
                        text = text,
                        links = links,
                        imageRefs = finalImageRefs,
                    )
                } else {
                    postRepository.createPost(
                        text = text,
                        links = links,
                        imageRefs = finalImageRefs,
                        source = source,
                        parentPost = parentPost,
                    ).map { Unit }
                }

                result.fold(
                    onSuccess = {
                        val msg = when {
                            editingPost != null -> "SAVED"
                            parentPost != null -> "REPLIED"
                            source == PostSource.MUSE -> "POSTED [MUSE]"
                            else -> "POSTED"
                        }
                        showToast(ToastLevel.OK, msg)
                        _composerDraft.value = null
                        onComplete()
                    },
                    onFailure = { err ->
                        showToast(ToastLevel.ERR, err.message ?: "SAVE FAILED")
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun toggleStar(post: Post) {
        if (post.isRemoteMuse) return
        viewModelScope.launch {
            postRepository.setStarred(post.id, !post.starred).fold(
                onSuccess = {
                    showToast(ToastLevel.OK, if (!post.starred) "STARRED" else "UNSTARRED")
                },
                onFailure = { err ->
                    showToast(ToastLevel.ERR, err.message ?: "UPDATE FAILED")
                }
            )
        }
    }

    fun togglePin(post: Post) {
        if (post.isRemoteMuse) return
        viewModelScope.launch {
            postRepository.setPinned(post.id, !post.pinned).fold(
                onSuccess = {
                    showToast(ToastLevel.OK, if (!post.pinned) "PINNED" else "UNPINNED")
                },
                onFailure = { err ->
                    showToast(ToastLevel.ERR, err.message ?: "UPDATE FAILED")
                }
            )
        }
    }

    fun deletePost(post: Post, onDeleted: () -> Unit = {}) {
        if (post.isRemoteMuse) return
        viewModelScope.launch {
            postRepository.deletePost(post).fold(
                onSuccess = {
                    post.imageRefs.filter { it.startsWith(MEDIA_REF_PREFIX) }.forEach { ref ->
                        mediaRepository.deleteMediaRef(ref)
                    }
                    showToast(ToastLevel.OK, "DELETED")
                    onDeleted()
                },
                onFailure = { err ->
                    showToast(ToastLevel.ERR, err.message ?: "DELETE FAILED")
                }
            )
        }
    }

    // --- Muse Connector Actions ---

    fun createMuseToken(label: String) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                museRepository.createToken(label).fold(
                    onSuccess = { generated ->
                        _revealedToken.value = generated
                        showToast(ToastLevel.OK, "TOKEN CREATED")
                    },
                    onFailure = { err ->
                        showToast(ToastLevel.ERR, err.message ?: "TOKEN FAILED")
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun toggleMuseToken(token: MuseToken) {
        viewModelScope.launch {
            museRepository.setTokenActive(token.id, !token.active).fold(
                onSuccess = {
                    showToast(ToastLevel.OK, if (!token.active) "TOKEN ON" else "TOKEN OFF")
                },
                onFailure = { err ->
                    showToast(ToastLevel.ERR, err.message ?: "UPDATE FAILED")
                }
            )
        }
    }

    fun deleteMuseToken(token: MuseToken) {
        viewModelScope.launch {
            museRepository.deleteToken(token.id).fold(
                onSuccess = { showToast(ToastLevel.OK, "TOKEN DELETED") },
                onFailure = { err -> showToast(ToastLevel.ERR, err.message ?: "DELETE FAILED") }
            )
        }
    }

    fun saveMuseRelayConfig(url: String, localBearerToken: String) {
        viewModelScope.launch {
            preferencesRepository.saveLocalMuseRelay(url, localBearerToken)
            preferencesRepository.syncCloudPreferences(
                userId = userId,
                themeId = activePrefs.themeId,
                frameStyle = activePrefs.frameStyle,
                fontSizePreset = activePrefs.fontSizePreset,
                museRelayUrl = url.trim().ifBlank { null },
            ).fold(
                onSuccess = { showToast(ToastLevel.OK, "RELAY SAVED") },
                onFailure = { showToast(ToastLevel.WARN, "SAVED LOCAL") },
            )
        }
    }

    fun syncFromMuseRelay(url: String, bearerToken: String) {
        if (_isRelaySyncing.value) return
        viewModelScope.launch {
            _isRelaySyncing.value = true
            try {
                val pulled = museRepository.pullFromRelay(url, bearerToken).getOrElse { err ->
                    _lastSyncMessage.value = "[ERR] ${err.message ?: "SYNC FAILED"}"
                    showToast(ToastLevel.ERR, err.message ?: "SYNC FAILED")
                    return@launch
                }
                val existingExtIds = (postsState.value as? UiState.Success)?.data
                    ?.mapNotNull { it.externalId?.takeIf(String::isNotBlank) }
                    ?.toSet()
                    .orEmpty()

                var imported = 0
                var skipped = 0
                for (item in pulled) {
                    if (item.externalId != null && item.externalId in existingExtIds) {
                        skipped++
                        continue
                    }
                    val res = postRepository.createPost(
                        text = item.text,
                        links = item.links,
                        imageRefs = item.imageUrls,
                        source = PostSource.MUSE,
                        externalId = item.externalId,
                        extraTags = item.tags,
                    )
                    if (res.isSuccess) imported++ else skipped++
                }
                val summary = "[OK] +$imported / skip $skipped"
                _lastSyncMessage.value = summary
                showToast(ToastLevel.OK, summary)
            } finally {
                _isRelaySyncing.value = false
            }
        }
    }

    fun importMuseJson(rawJson: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val parsed = museRepository.parseMusePayload(rawJson).getOrElse { err ->
                    showToast(ToastLevel.ERR, err.message ?: "INVALID JSON")
                    return@launch
                }
                val existingExtIds = (postsState.value as? UiState.Success)?.data
                    ?.mapNotNull { it.externalId?.takeIf(String::isNotBlank) }
                    ?.toSet()
                    .orEmpty()

                var imported = 0
                var skipped = 0
                for (item in parsed) {
                    if (item.externalId != null && item.externalId in existingExtIds) {
                        skipped++
                        continue
                    }
                    val res = postRepository.createPost(
                        text = item.text,
                        links = item.links,
                        imageRefs = item.imageUrls,
                        source = PostSource.MUSE,
                        externalId = item.externalId,
                        extraTags = item.tags,
                    )
                    if (res.isSuccess) imported++ else skipped++
                }
                showToast(ToastLevel.OK, "IMPORTED +$imported (skip $skipped)")
                if (imported > 0) onSuccess()
            } finally {
                _isBusy.value = false
            }
        }
    }

    // --- Theme & Preferences Sync ---

    fun updateTheme(themeId: TuiThemeId) {
        viewModelScope.launch {
            preferencesRepository.saveLocalTheme(themeId)
            preferencesRepository.syncCloudPreferences(
                userId = userId,
                themeId = themeId,
                frameStyle = activePrefs.frameStyle,
                fontSizePreset = activePrefs.fontSizePreset,
                museRelayUrl = activePrefs.museRelayUrl.ifBlank { null },
            )
            showToast(ToastLevel.INFO, "THEME -> ${themeId.shortTag}")
        }
    }

    fun updateFrameStyle(frameStyle: TuiFrameStyle) {
        viewModelScope.launch {
            preferencesRepository.saveLocalFrameStyle(frameStyle)
            preferencesRepository.syncCloudPreferences(
                userId = userId,
                themeId = activePrefs.themeId,
                frameStyle = frameStyle,
                fontSizePreset = activePrefs.fontSizePreset,
                museRelayUrl = activePrefs.museRelayUrl.ifBlank { null },
            )
            showToast(ToastLevel.INFO, "FRAME -> ${frameStyle.label.uppercase()}")
        }
    }

    fun updateFontSize(preset: TuiFontSizePreset) {
        viewModelScope.launch {
            preferencesRepository.saveLocalFontSize(preset)
            preferencesRepository.syncCloudPreferences(
                userId = userId,
                themeId = activePrefs.themeId,
                frameStyle = activePrefs.frameStyle,
                fontSizePreset = preset,
                museRelayUrl = activePrefs.museRelayUrl.ifBlank { null },
            )
            showToast(ToastLevel.INFO, "FONT -> ${preset.label.uppercase()}")
        }
    }

    fun buildExportJson(): String {
        val posts = (postsState.value as? UiState.Success)?.data.orEmpty()
        return ExportService.toJson(posts)
    }

    fun buildExportMarkdown(): String {
        val posts = (postsState.value as? UiState.Success)?.data.orEmpty()
        return ExportService.toMarkdown(posts)
    }
}
