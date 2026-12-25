package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.example.data.model.ComposerDraft
import com.example.data.model.Post
import com.example.data.model.PostLink
import com.example.data.model.PostSource
import com.example.data.model.ToastLevel
import com.example.data.model.UiState
import com.example.data.model.isValidHttpUrl
import com.example.data.repository.LocalTuiPrefs
import com.example.data.repository.MediaRepository
import com.example.data.repository.MuseRepository
import com.example.data.repository.PostRepository
import com.example.data.repository.PreferencesRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutGoogle
import com.example.ui.components.FullScreenImageDialog
import com.example.ui.components.TuiStatusBar
import com.example.ui.components.TuiToastBanner
import com.example.ui.screens.ComposerDialog
import com.example.ui.screens.MuseConnectScreen
import com.example.ui.screens.SearchTagsScreen
import com.example.ui.screens.SettingsExportScreen
import com.example.ui.screens.ThreadDetailScreen
import com.example.ui.screens.TimelineScreen
import com.example.ui.theme.LocalTuiColors
import com.example.ui.theme.TuiLogTheme
import com.example.ui.theme.TuiThemeId
import com.example.ui.viewmodel.TuiLogViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class TuiTab(
    val indexLabel: String,
    val titleRes: Int,
    val icon: ImageVector,
    val tag: String,
) {
    FEED("1:FEED", R.string.nav_feed, Icons.Default.DynamicFeed, "feed"),
    FIND("2:FIND", R.string.nav_find, Icons.Default.Search, "find"),
    MUSE("3:MUSE", R.string.nav_muse, Icons.Default.Hub, "muse"),
    CONF("4:CONF", R.string.nav_conf, Icons.Default.Tune, "conf"),
}

class MainActivity : ComponentActivity() {
    private var incomingDraftState = mutableStateOf<ComposerDraft?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incomingDraftState.value = parseIncomingIntent(intent)

        val db = FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
        val preferencesRepo = PreferencesRepository(applicationContext, db)

        setContent {
            val prefs by preferencesRepo.localPrefsFlow.collectAsStateWithLifecycle(initialValue = LocalTuiPrefs())
            val scope = rememberCoroutineScope()
            val incomingDraft by incomingDraftState

            TuiLogTheme(
                themeId = prefs.themeId,
                frameStyle = prefs.frameStyle,
                fontSizePreset = prefs.fontSizePreset,
            ) {
                var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
                DisposableEffect(Unit) {
                    val listener = FirebaseAuth.AuthStateListener { auth ->
                        currentUser = auth.currentUser
                    }
                    Firebase.auth.addAuthStateListener(listener)
                    onDispose { Firebase.auth.removeAuthStateListener(listener) }
                }

                if (currentUser == null) {
                    AuthScreen(
                        onSelectTheme = { themeId ->
                            scope.launch { preferencesRepo.saveLocalTheme(themeId) }
                        },
                        onAuthSuccess = {
                            currentUser = Firebase.auth.currentUser
                        },
                    )
                } else {
                    val user = currentUser!!
                    val uid = user.uid
                    key(uid) {
                        val vm: TuiLogViewModel = viewModel(
                            key = uid,
                            factory = viewModelFactory {
                                initializer {
                                    TuiLogViewModel(
                                        userId = uid,
                                        postRepository = PostRepository(db),
                                        mediaRepository = MediaRepository(applicationContext, db),
                                        museRepository = MuseRepository(db),
                                        preferencesRepository = preferencesRepo,
                                    )
                                }
                            },
                        )
                        TuiLogAppShell(
                            viewModel = vm,
                            userEmail = user.email.orEmpty(),
                            prefs = prefs,
                            incomingDraft = incomingDraft,
                            onConsumeIncomingDraft = { incomingDraftState.value = null },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseIncomingIntent(intent)?.let { draft ->
            incomingDraftState.value = draft
        }
    }

    private fun parseIncomingIntent(intent: Intent?): ComposerDraft? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/") != true) return null
                val raw = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                if (raw.isEmpty()) return null
                val urlRegex = Regex("""https?://\S+""")
                val foundUrls = urlRegex.findAll(raw).map { it.value }.distinct().take(4).toList()
                val textWithoutUrls = raw.replace(urlRegex, "").trim().take(140)
                ComposerDraft(
                    text = textWithoutUrls,
                    links = foundUrls.map { PostLink(url = it, label = "") },
                    source = PostSource.SHARE,
                )
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return null
                if (uri.scheme != "tuilog" || uri.host != "compose") return null
                val text = uri.getQueryParameter("text").orEmpty().take(140)
                val url = uri.getQueryParameter("url").orEmpty().trim()
                val srcParam = uri.getQueryParameter("source")
                val source = if (srcParam.equals("muse", ignoreCase = true)) PostSource.MUSE else PostSource.SHARE
                val links = if (isValidHttpUrl(url)) listOf(PostLink(url = url, label = "via $srcParam")) else emptyList()
                ComposerDraft(text = text, links = links, source = source)
            }
            else -> null
        }
    }
}

@Composable
private fun TuiLogAppShell(
    viewModel: TuiLogViewModel,
    userEmail: String,
    prefs: LocalTuiPrefs,
    incomingDraft: ComposerDraft?,
    onConsumeIncomingDraft: () -> Unit,
) {
    val colors = LocalTuiColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val postsState by viewModel.postsState.collectAsStateWithLifecycle()
    val tokensState by viewModel.tokensState.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val isRelaySyncing by viewModel.isRelaySyncing.collectAsStateWithLifecycle()
    val revealedToken by viewModel.revealedToken.collectAsStateWithLifecycle()
    val composerDraft by viewModel.composerDraft.collectAsStateWithLifecycle()
    val mediaBytesMap by viewModel.mediaBytesMap.collectAsStateWithLifecycle()
    val lastSyncMessage by viewModel.lastSyncMessage.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(TuiTab.FEED) }
    var activeThreadPost by remember { mutableStateOf<Post?>(null) }
    var pendingSearchTag by remember { mutableStateOf<String?>(null) }
    var fullscreenImageRef by remember { mutableStateOf<String?>(null) }
    var pendingDeletePost by remember { mutableStateOf<Post?>(null) }

    val allPosts = (postsState as? UiState.Success)?.data.orEmpty()
    val handle = remember(userEmail) {
        userEmail.substringBefore("@").ifBlank { "local" }.take(14)
    }

    LaunchedEffect(incomingDraft) {
        if (incomingDraft != null) {
            viewModel.openComposer(incomingDraft)
            onConsumeIncomingDraft()
        }
    }

    val copyText: (String) -> Unit = { value ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("TuiLog", value))
        viewModel.showToast(ToastLevel.OK, "COPIED")
    }

    val onTagClick: (String) -> Unit = { tag ->
        activeThreadPost = null
        pendingSearchTag = tag
        activeTab = TuiTab.FIND
    }

    val cycleTheme: () -> Unit = {
        val entries = TuiThemeId.entries
        val next = entries[(entries.indexOf(prefs.themeId) + 1) % entries.size]
        viewModel.updateTheme(next)
    }

    // Delete confirmation dialog
    if (pendingDeletePost != null) {
        val toDelete = pendingDeletePost!!
        AlertDialog(
            onDismissRequest = { pendingDeletePost = null },
            containerColor = colors.surface,
            title = { Text("[DEL] #${toDelete.id.take(5)}", color = colors.error, style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = "DELETE THIS LOG?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.text,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deletePost(toDelete) {
                            if (activeThreadPost?.id == toDelete.id) activeThreadPost = null
                        }
                        pendingDeletePost = null
                    },
                ) {
                    Text(stringResource(R.string.action_delete), color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePost = null }) {
                    Text(stringResource(R.string.action_cancel), color = colors.muted)
                }
            },
        )
    }

    // Composer Dialog
    if (composerDraft != null) {
        val draft = composerDraft!!
        ComposerDialog(
            draft = draft,
            isBusy = isBusy,
            mediaBytesMap = mediaBytesMap,
            onRequestMedia = viewModel::loadMediaIfNeeded,
            onDismiss = viewModel::closeComposer,
            onPublish = { text, links, existingRefs, newUris, newUrls, source ->
                viewModel.publishPost(
                    text = text,
                    links = links,
                    existingImageRefs = existingRefs,
                    newImageUris = newUris,
                    newImageUrls = newUrls,
                    source = source,
                    parentPost = draft.parentPost,
                    editingPost = draft.editingPost,
                )
            },
        )
    }

    // Full-screen image viewer
    if (fullscreenImageRef != null) {
        FullScreenImageDialog(
            imageRef = fullscreenImageRef!!,
            mediaBytesMap = mediaBytesMap,
            onDismiss = { fullscreenImageRef = null },
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg),
    ) {
        val isExpanded = maxWidth >= 840.dp

        Row(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            // Adaptive Navigation Rail on tablets/expanded windows
            if (isExpanded) {
                Column(
                    modifier = Modifier
                        .width(104.dp)
                        .fillMaxHeight()
                        .background(colors.surface)
                        .border(1.dp, colors.border)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = ">_",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.primary,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    TuiTab.entries.forEach { tab ->
                        val selected = activeTab == tab && activeThreadPost == null
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .background(if (selected) colors.surfaceAlt else colors.surface)
                                .border(1.dp, if (selected) colors.primary else colors.border)
                                .clickable {
                                    activeThreadPost = null
                                    activeTab = tab
                                }
                                .testTag("nav_${tab.tag}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = stringResource(tab.titleRes),
                                tint = if (selected) colors.primary else colors.muted,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(tab.titleRes),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                ),
                                color = if (selected) colors.primary else colors.muted,
                            )
                        }
                    }
                }
            }

            // Main content area
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                TuiStatusBar(
                    handle = handle,
                    activeScreenTag = if (activeThreadPost != null) "thread" else activeTab.tag,
                    themeShortTag = prefs.themeId.shortTag,
                    isOnline = postsState !is UiState.Error,
                    isSyncing = isBusy || isRelaySyncing || postsState is UiState.Loading,
                    onCycleTheme = cycleTheme,
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val contentModifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxSize()

                    if (activeThreadPost != null) {
                        ThreadDetailScreen(
                            focusPost = activeThreadPost!!,
                            allPosts = allPosts,
                            mediaBytesMap = mediaBytesMap,
                            onRequestMedia = viewModel::loadMediaIfNeeded,
                            onImageClick = { fullscreenImageRef = it },
                            onBack = { activeThreadPost = null },
                            onOpenThread = { activeThreadPost = it },
                            onReply = { target -> viewModel.openComposer(ComposerDraft(parentPost = target)) },
                            onToggleStar = viewModel::toggleStar,
                            onTogglePin = viewModel::togglePin,
                            onEdit = { target -> viewModel.openComposer(ComposerDraft(editingPost = target)) },
                            onDelete = { pendingDeletePost = it },
                            onTagClick = onTagClick,
                            onCopyText = copyText,
                            modifier = contentModifier,
                        )
                    } else {
                        when (activeTab) {
                            TuiTab.FEED -> TimelineScreen(
                                postsState = postsState,
                                mediaBytesMap = mediaBytesMap,
                                onRequestMedia = viewModel::loadMediaIfNeeded,
                                onImageClick = { fullscreenImageRef = it },
                                onOpenThread = { activeThreadPost = it },
                                onReply = { target -> viewModel.openComposer(ComposerDraft(parentPost = target)) },
                                onToggleStar = viewModel::toggleStar,
                                onTogglePin = viewModel::togglePin,
                                onEdit = { target -> viewModel.openComposer(ComposerDraft(editingPost = target)) },
                                onDelete = { pendingDeletePost = it },
                                onTagClick = onTagClick,
                                onCopyText = copyText,
                                onNewPost = { viewModel.openComposer() },
                                modifier = contentModifier,
                            )
                            TuiTab.FIND -> SearchTagsScreen(
                                postsState = postsState,
                                initialTag = pendingSearchTag,
                                onClearInitialTag = { pendingSearchTag = null },
                                mediaBytesMap = mediaBytesMap,
                                onRequestMedia = viewModel::loadMediaIfNeeded,
                                onImageClick = { fullscreenImageRef = it },
                                onOpenThread = { activeThreadPost = it },
                                onReply = { target -> viewModel.openComposer(ComposerDraft(parentPost = target)) },
                                onToggleStar = viewModel::toggleStar,
                                onTogglePin = viewModel::togglePin,
                                onEdit = { target -> viewModel.openComposer(ComposerDraft(editingPost = target)) },
                                onDelete = { pendingDeletePost = it },
                                onCopyText = copyText,
                                modifier = contentModifier,
                            )
                            TuiTab.MUSE -> MuseConnectScreen(
                                userId = viewModel.userId,
                                tokensState = tokensState,
                                savedRelayUrl = prefs.museRelayUrl,
                                savedRelayTokenLocal = prefs.museRelayTokenLocal,
                                isBusy = isBusy,
                                isRelaySyncing = isRelaySyncing,
                                lastSyncMessage = lastSyncMessage,
                                revealedToken = revealedToken,
                                onDismissRevealedToken = viewModel::dismissRevealedToken,
                                onCreateToken = viewModel::createMuseToken,
                                onToggleTokenActive = viewModel::toggleMuseToken,
                                onDeleteToken = viewModel::deleteMuseToken,
                                onSaveRelayConfig = viewModel::saveMuseRelayConfig,
                                onSyncRelayNow = viewModel::syncFromMuseRelay,
                                onImportJson = viewModel::importMuseJson,
                                onNotify = viewModel::showToast,
                                modifier = contentModifier,
                            )
                            TuiTab.CONF -> SettingsExportScreen(
                                userEmail = userEmail,
                                postCount = allPosts.size,
                                onSelectTheme = viewModel::updateTheme,
                                onSelectFrameStyle = viewModel::updateFrameStyle,
                                onSelectFontSize = viewModel::updateFontSize,
                                onBuildExportJson = viewModel::buildExportJson,
                                onBuildExportMarkdown = viewModel::buildExportMarkdown,
                                onNotify = viewModel::showToast,
                                onSignOut = {
                                    signOutGoogle(credentialManager, scope)
                                },
                                modifier = contentModifier,
                            )
                        }
                    }

                    // Toast banner above bottom bar / FAB
                    TuiToastBanner(
                        toast = toast,
                        onDismiss = viewModel::dismissToast,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = 600.dp)
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    )

                    // Keycap FAB for quick new post (shown on Feed & Find)
                    if (activeThreadPost == null && (activeTab == TuiTab.FEED || activeTab == TuiTab.FIND)) {
                        FloatingActionButton(
                            onClick = { viewModel.openComposer() },
                            shape = MaterialTheme.shapes.small,
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(16.dp)
                                .border(1.5.dp, colors.accent)
                                .testTag("fab_new_post"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.action_new_post),
                            )
                        }
                    }
                }

                // Bottom TUI Command Bar (Compact/Medium) respecting WindowInsets.navigationBars
                if (!isExpanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surface)
                            .border(1.dp, colors.border)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TuiTab.entries.forEach { tab ->
                            val selected = activeTab == tab && activeThreadPost == null
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .background(if (selected) colors.surfaceAlt else colors.surface)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) colors.primary else colors.border.copy(alpha = 0.5f),
                                    )
                                    .clickable {
                                        activeThreadPost = null
                                        activeTab = tab
                                    }
                                    .testTag("nav_${tab.tag}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = "[${tab.indexLabel}]",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                    color = if (selected) colors.primary else colors.muted,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
