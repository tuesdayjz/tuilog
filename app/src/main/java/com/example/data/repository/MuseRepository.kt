package com.example.data.repository

import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.GeneratedToken
import com.example.data.model.MAX_POST_CHARS
import com.example.data.model.MAX_POST_IMAGES
import com.example.data.model.MAX_POST_LINKS
import com.example.data.model.MuseToken
import com.example.data.model.PostLink
import com.example.data.model.generateMuseToken
import com.example.data.model.isValidHttpUrl
import com.example.data.model.isValidHttpsUrl
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class MuseIncomingPost(
    val externalId: String? = null,
    val text: String,
    val links: List<PostLink> = emptyList(),
    val imageUrls: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
)

class MuseRepository(
    private val db: FirebaseFirestore,
) {
    private val auth = Firebase.auth

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("AUTH REQUIRED")

    private fun tokensCollection(uid: String) =
        db.collection("users").document(uid).collection("muse_tokens")

    fun observeTokens(userId: String): Flow<List<MuseToken>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/muse_tokens"
        emitAll(
            tokensCollection(userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        try {
                            doc.toObject(MuseToken::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createToken(label: String, scopes: List<String> = listOf("posts:write", "posts:read")): Result<GeneratedToken> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/muse_tokens"
        return try {
            val uid = requireUserId()
            val generated = generateMuseToken(label)
            val docRef = tokensCollection(uid).document()
            path = docRef.path
            val safeScopes = scopes.filter { it.isNotBlank() && it.length <= 40 }.distinct().take(5)
                .ifEmpty { listOf("posts:write") }

            docRef.set(
                mapOf(
                    "userId" to uid,
                    "label" to generated.label,
                    "tokenPrefix" to generated.prefix,
                    "tokenHash" to generated.hash,
                    "scopes" to safeScopes,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(generated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun setTokenActive(tokenId: String, active: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/muse_tokens/$tokenId"
        return try {
            val uid = requireUserId()
            val docRef = tokensCollection(uid).document(tokenId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteToken(tokenId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/muse_tokens/$tokenId"
        return try {
            val uid = requireUserId()
            val docRef = tokensCollection(uid).document(tokenId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun pullFromRelay(relayUrl: String, bearerToken: String): Result<List<MuseIncomingPost>> {
        val cleanUrl = relayUrl.trim()
        if (!isValidHttpsUrl(cleanUrl)) {
            return Result.failure(IllegalArgumentException("HTTPS REQUIRED"))
        }
        return withContext(Dispatchers.IO) {
            try {
                val requestBuilder = Request.Builder()
                    .url(cleanUrl)
                    .get()
                    .header("Accept", "application/json")
                if (bearerToken.isNotBlank()) {
                    requestBuilder.header("Authorization", "Bearer ${bearerToken.trim()}")
                }
                httpClient.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("HTTP ${response.code}")
                        )
                    }
                    val body = response.body
                        ?: return@withContext Result.failure(IllegalStateException("EMPTY BODY"))
                    val raw = body.string()
                    if (raw.length > 1_000_000) {
                        return@withContext Result.failure(IllegalStateException("MAX 1MB"))
                    }
                    parseMusePayload(raw)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    fun parseMusePayload(rawJson: String): Result<List<MuseIncomingPost>> {
        return try {
            val trimmed = rawJson.trim()
            if (trimmed.isEmpty()) {
                return Result.failure(IllegalArgumentException("EMPTY JSON"))
            }
            val objects = mutableListOf<JSONObject>()
            when {
                trimmed.startsWith("[") -> {
                    val arr = JSONArray(trimmed)
                    for (i in 0 until arr.length().coerceAtMost(50)) {
                        arr.optJSONObject(i)?.let(objects::add)
                    }
                }
                trimmed.startsWith("{") -> {
                    val root = JSONObject(trimmed)
                    val postsArr = root.optJSONArray("posts") ?: root.optJSONArray("items")
                    if (postsArr != null) {
                        for (i in 0 until postsArr.length().coerceAtMost(50)) {
                            postsArr.optJSONObject(i)?.let(objects::add)
                        }
                    } else {
                        objects.add(root)
                    }
                }
                else -> {
                    return Result.failure(IllegalArgumentException("INVALID JSON"))
                }
            }

            if (objects.isEmpty()) {
                return Result.failure(IllegalArgumentException("NO POSTS"))
            }

            val parsed = objects.mapIndexed { idx, obj ->
                val text = obj.optString("text", "").trim()
                if (text.length > MAX_POST_CHARS) {
                    throw IllegalArgumentException("#${idx + 1}: >$MAX_POST_CHARS CHARS (${text.length})")
                }

                val links = mutableListOf<PostLink>()
                obj.optJSONArray("links")?.let { arr ->
                    for (i in 0 until arr.length().coerceAtMost(MAX_POST_LINKS)) {
                        val elem = arr.opt(i)
                        when (elem) {
                            is String -> if (isValidHttpUrl(elem)) links.add(PostLink(url = elem.trim(), label = ""))
                            is JSONObject -> {
                                val u = elem.optString("url", "").trim()
                                val l = elem.optString("label", "").trim().take(80)
                                if (isValidHttpUrl(u)) links.add(PostLink(url = u, label = l))
                            }
                        }
                    }
                }

                val imageUrls = mutableListOf<String>()
                obj.optJSONArray("images")?.let { arr ->
                    for (i in 0 until arr.length().coerceAtMost(MAX_POST_IMAGES)) {
                        val u = arr.optString(i, "").trim()
                        if (isValidHttpsUrl(u)) imageUrls.add(u)
                    }
                }
                obj.optJSONArray("imageUrls")?.let { arr ->
                    for (i in 0 until arr.length().coerceAtMost(MAX_POST_IMAGES)) {
                        if (imageUrls.size >= MAX_POST_IMAGES) break
                        val u = arr.optString(i, "").trim()
                        if (isValidHttpsUrl(u) && u !in imageUrls) imageUrls.add(u)
                    }
                }

                val tags = mutableListOf<String>()
                obj.optJSONArray("tags")?.let { arr ->
                    for (i in 0 until arr.length().coerceAtMost(10)) {
                        val t = arr.optString(i, "").trim().trimStart('#').lowercase()
                        if (t.isNotEmpty() && t.length <= 40) tags.add(t)
                    }
                }

                if (text.isEmpty() && links.isEmpty() && imageUrls.isEmpty()) {
                    throw IllegalArgumentException("#${idx + 1}: EMPTY POST")
                }

                val externalId = obj.optString("externalId", obj.optString("id", ""))
                    .trim()
                    .take(128)
                    .ifBlank { null }

                MuseIncomingPost(
                    externalId = externalId,
                    text = text,
                    links = links,
                    imageUrls = imageUrls,
                    tags = tags,
                )
            }
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
