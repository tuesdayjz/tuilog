package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

const val MAX_POST_CHARS = 140
const val MAX_POST_LINKS = 4
const val MAX_POST_IMAGES = 2
const val MAX_POST_HASHTAGS = 10
const val MAX_LINK_URL_LEN = 500
const val MAX_LINK_LABEL_LEN = 80
const val MAX_MEDIA_BASE64_LEN = 700_000

enum class PostSource(val wire: String, val badge: String) {
    APP("app", "YOU"),
    MUSE("muse", "MUSE"),
    SHARE("share", "SHARE");

    companion object {
        fun fromWire(value: String?): PostSource =
            entries.firstOrNull { it.wire == value } ?: APP
    }
}

@Keep
@IgnoreExtraProperties
data class PostLink(
    val url: String = "",
    val label: String = "",
)

@Keep
@IgnoreExtraProperties
data class Post(
    @DocumentId val id: String = "",
    val userId: String = "",
    val text: String = "",
    val links: List<PostLink> = emptyList(),
    val imageRefs: List<String> = emptyList(),
    val hashtags: List<String> = emptyList(),
    val parentId: String? = null,
    val rootId: String? = null,
    val externalId: String? = null,
    val replyCount: Long = 0L,
    val source: String = PostSource.APP.wire,
    val starred: Boolean = false,
    val pinned: Boolean = false,
    val author: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedSource: PostSource get() = PostSource.fromWire(source)
    val isReply: Boolean get() = !parentId.isNullOrBlank()
    val isPama: Boolean get() = author.equals("pama", ignoreCase = true)
    val isRemoteMuse: Boolean get() = userId.isBlank() && source == PostSource.MUSE.wire
}

@Keep
@IgnoreExtraProperties
data class MediaItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mimeType: String = "image/jpeg",
    val dataBase64: String = "",
    val width: Long = 0L,
    val height: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MuseToken(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val tokenPrefix: String = "",
    val tokenHash: String = "",
    val scopes: List<String> = listOf("posts:write", "posts:read"),
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val lastUsedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val themeId: String = "tokyo_night",
    val frameStyle: String = "single",
    val fontSizePreset: String = "standard",
    val museRelayUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

sealed class UiState<out T> {
    data object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val message: String) : UiState<Nothing>()
}

data class ComposerDraft(
    val text: String = "",
    val links: List<PostLink> = emptyList(),
    val imageUrls: List<String> = emptyList(),
    val parentPost: Post? = null,
    val editingPost: Post? = null,
    val source: PostSource = PostSource.APP,
)

data class GeneratedToken(
    val rawToken: String,
    val label: String,
    val prefix: String,
    val hash: String,
)

data class TuiToast(
    val level: ToastLevel,
    val message: String,
    val id: Long = System.nanoTime(),
)

enum class ToastLevel(val prefix: String) {
    OK("OK"),
    INFO("INFO"),
    WARN("WARN"),
    ERR("ERR"),
}

private val HASHTAG_REGEX = Regex("""(?:^|[\s\p{Punct}])#([\p{L}\p{N}_\-]{1,40})""")

fun extractHashtags(text: String): List<String> =
    HASHTAG_REGEX.findAll(text)
        .map { it.groupValues[1].lowercase(Locale.ROOT).trim() }
        .filter { it.isNotEmpty() && it.length <= 40 }
        .distinct()
        .take(MAX_POST_HASHTAGS)
        .toList()

fun isValidHttpUrl(raw: String): Boolean {
    val trimmed = raw.trim()
    return (trimmed.startsWith("https://") || trimmed.startsWith("http://")) &&
        trimmed.length in 8..MAX_LINK_URL_LEN &&
        !trimmed.contains(' ')
}

fun isValidHttpsUrl(raw: String): Boolean {
    val trimmed = raw.trim()
    return trimmed.startsWith("https://") &&
        trimmed.length in 9..MAX_LINK_URL_LEN &&
        !trimmed.contains(' ')
}

fun generateMuseToken(label: String): GeneratedToken {
    val random = SecureRandom()
    val bytes = ByteArray(24)
    random.nextBytes(bytes)
    val hex = bytes.joinToString("") { "%02x".format(it) }
    val rawToken = "muse_$hex"
    val prefix = rawToken.take(11)
    val hash = sha256Hex(rawToken)
    return GeneratedToken(
        rawToken = rawToken,
        label = label.trim().ifBlank { "Muse Connector" }.take(60),
        prefix = prefix,
        hash = hash,
    )
}

fun sha256Hex(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

fun normalizeLinks(links: List<PostLink>): List<PostLink> =
    links
        .mapNotNull { link ->
            val url = link.url.trim()
            if (!isValidHttpUrl(url)) return@mapNotNull null
            PostLink(
                url = url,
                label = link.label.trim().take(MAX_LINK_LABEL_LEN),
            )
        }
        .distinctBy { it.url }
        .take(MAX_POST_LINKS)
