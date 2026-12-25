package com.example.data.repository

import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.MAX_POST_CHARS
import com.example.data.model.MAX_POST_IMAGES
import com.example.data.model.Post
import com.example.data.model.PostLink
import com.example.data.model.PostSource
import com.example.data.model.extractHashtags
import com.example.data.model.normalizeLinks
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class PostRepository(
    private val db: FirebaseFirestore,
) {
    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("AUTH REQUIRED")

    private fun postsCollection(uid: String) =
        db.collection("users").document(uid).collection("posts")

    fun observePosts(userId: String): Flow<List<Post>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/posts"
        emitAll(
            postsCollection(userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        try {
                            doc.toObject(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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
                    val exceptionToLog = fsErr ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMusePosts(userId: String): Flow<List<Post>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "muse_posts"
        emitAll(
            db.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc -> mapMuseDocument(doc) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val exceptionToLog = fsErr ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    // Keep the user's own timeline working if muse_posts is denied for a non-owner account or temporarily unavailable.
                    emit(emptyList())
                }
        )
    }

    private fun mapMuseDocument(doc: DocumentSnapshot): Post? {
        return try {
            val rawLinks = doc.get("links") as? List<*> ?: emptyList<Any>()
            val links = rawLinks.mapNotNull { entry ->
                when (entry) {
                    is Map<*, *> -> {
                        val url = (entry["url"] as? String)?.trim().orEmpty()
                        val label = (entry["label"] as? String)?.trim().orEmpty()
                        if (url.isNotEmpty()) PostLink(url = url, label = label) else null
                    }
                    is String -> {
                        val url = entry.trim()
                        if (url.isNotEmpty()) PostLink(url = url, label = "") else null
                    }
                    else -> null
                }
            }

            val rawImageUrls = (doc.get("imageUrls") as? List<*>)
                ?: (doc.get("imageRefs") as? List<*>)
                ?: emptyList<Any>()
            val imageRefs = rawImageUrls.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }

            val rawTags = (doc.get("tags") as? List<*>)
                ?: (doc.get("hashtags") as? List<*>)
                ?: emptyList<Any>()
            val hashtags = rawTags.mapNotNull {
                (it as? String)?.trim()?.trimStart('#')?.lowercase()?.takeIf { t -> t.isNotEmpty() && t.length <= 40 }
            }.distinct().take(10)

            val extId = doc.getString("externalId")?.trim()?.takeIf { it.isNotEmpty() } ?: doc.id
            val author = doc.getString("author")?.trim().orEmpty().ifBlank { "pama" }
            val createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            Post(
                id = "muse_${doc.id}",
                userId = "",
                text = doc.getString("text").orEmpty(),
                links = links,
                imageRefs = imageRefs,
                hashtags = hashtags,
                externalId = extId,
                replyCount = 0L,
                source = PostSource.MUSE.wire,
                starred = false,
                pinned = false,
                author = author,
                createdAt = createdAt,
                updatedAt = createdAt,
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun createPost(
        text: String,
        links: List<PostLink>,
        imageRefs: List<String>,
        source: PostSource = PostSource.APP,
        parentPost: Post? = null,
        externalId: String? = null,
        extraTags: List<String> = emptyList(),
    ): Result<Post> {
        val uidOrPlaceholder = auth.currentUser?.uid ?: "unauthenticated"
        var path = "users/$uidOrPlaceholder/posts"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim()
            val cleanLinks = normalizeLinks(links)
            val cleanImages = imageRefs.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_POST_IMAGES)

            require(cleanText.length <= MAX_POST_CHARS) { "MAX $MAX_POST_CHARS CHARS" }
            require(cleanText.isNotEmpty() || cleanLinks.isNotEmpty() || cleanImages.isNotEmpty()) {
                "EMPTY POST"
            }

            val hashtags = (extractHashtags(cleanText) + extraTags.map { it.trim().trimStart('#').lowercase() })
                .filter { it.isNotEmpty() && it.length <= 40 }
                .distinct()
                .take(10)

            val linkMaps = cleanLinks.map { mapOf("url" to it.url, "label" to it.label) }
            val docRef = postsCollection(uid).document()
            path = docRef.path

            val parentId = parentPost?.id?.takeIf { it.isNotBlank() }
            val rootId = if (parentId != null) {
                parentPost.rootId?.takeIf { it.isNotBlank() } ?: parentId
            } else {
                null
            }
            val cleanExternalId = externalId?.trim()?.take(128)?.takeIf { it.isNotEmpty() }

            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "text" to cleanText,
                "links" to linkMaps,
                "imageRefs" to cleanImages,
                "hashtags" to hashtags,
                "parentId" to parentId,
                "rootId" to rootId,
                "externalId" to cleanExternalId,
                "replyCount" to 0L,
                "source" to source.wire,
                "starred" to false,
                "pinned" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            if (parentId != null) {
                val parentRef = postsCollection(uid).document(parentId)
                db.runBatch { batch ->
                    batch.set(docRef, payload)
                    batch.update(
                        parentRef,
                        mapOf(
                            "replyCount" to FieldValue.increment(1L),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }.await()
            } else {
                docRef.set(payload).await()
            }

            Result.success(
                Post(
                    id = docRef.id,
                    userId = uid,
                    text = cleanText,
                    links = cleanLinks,
                    imageRefs = cleanImages,
                    hashtags = hashtags,
                    parentId = parentId,
                    rootId = rootId,
                    externalId = cleanExternalId,
                    replyCount = 0L,
                    source = source.wire,
                    starred = false,
                    pinned = false,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePost(
        postId: String,
        text: String,
        links: List<PostLink>,
        imageRefs: List<String>,
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/posts/$postId"
        return try {
            val uid = requireUserId()
            require(postId.isNotBlank()) { "postId must not be blank" }
            val cleanText = text.trim()
            val cleanLinks = normalizeLinks(links)
            val cleanImages = imageRefs.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_POST_IMAGES)

            require(cleanText.length <= MAX_POST_CHARS) { "MAX $MAX_POST_CHARS CHARS" }
            require(cleanText.isNotEmpty() || cleanLinks.isNotEmpty() || cleanImages.isNotEmpty()) {
                "EMPTY POST"
            }

            val hashtags = extractHashtags(cleanText)
            val linkMaps = cleanLinks.map { mapOf("url" to it.url, "label" to it.label) }
            val docRef = postsCollection(uid).document(postId)
            path = docRef.path

            docRef.update(
                mapOf(
                    "text" to cleanText,
                    "links" to linkMaps,
                    "imageRefs" to cleanImages,
                    "hashtags" to hashtags,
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

    suspend fun setStarred(postId: String, starred: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/posts/$postId"
        return try {
            val uid = requireUserId()
            val docRef = postsCollection(uid).document(postId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "starred" to starred,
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

    suspend fun setPinned(postId: String, pinned: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/posts/$postId"
        return try {
            val uid = requireUserId()
            val docRef = postsCollection(uid).document(postId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "pinned" to pinned,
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

    suspend fun deletePost(post: Post): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/posts/${post.id}"
        return try {
            val uid = requireUserId()
            val docRef = postsCollection(uid).document(post.id)
            path = docRef.path
            val parentId = post.parentId?.takeIf { it.isNotBlank() }

            if (parentId != null) {
                val parentRef = postsCollection(uid).document(parentId)
                val parentSnap = parentRef.get().await()
                val currentCount = parentSnap.getLong("replyCount") ?: 0L
                val nextCount = (currentCount - 1L).coerceAtLeast(0L)
                db.runBatch { batch ->
                    batch.delete(docRef)
                    if (parentSnap.exists()) {
                        batch.update(
                            parentRef,
                            mapOf(
                                "replyCount" to nextCount,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                }.await()
            } else {
                docRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
