package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.MAX_MEDIA_BASE64_LEN
import com.example.data.model.MediaItem
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

const val MEDIA_REF_PREFIX = "media:"

class MediaRepository(
    private val context: Context,
    private val db: FirebaseFirestore,
) {
    private val auth = Firebase.auth

    // In-memory LRU cache of decoded compressed image bytes (up to 16 MB)
    private val bytesCache = object : LruCache<String, ByteArray>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("AUTH REQUIRED")

    private fun mediaCollection(uid: String) =
        db.collection("users").document(uid).collection("media")

    suspend fun uploadImageUri(uri: Uri): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/media"
        return try {
            val uid = requireUserId()
            val encoded = withContext(Dispatchers.IO) { compressAndEncodeUri(uri) }
            require(encoded.base64.length in 1..MAX_MEDIA_BASE64_LEN) {
                "IMAGE TOO LARGE"
            }

            val docRef = mediaCollection(uid).document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "mimeType" to "image/jpeg",
                "dataBase64" to encoded.base64,
                "width" to encoded.width.toLong(),
                "height" to encoded.height.toLong(),
                "createdAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            bytesCache.put(docRef.id, encoded.rawBytes)
            Result.success("$MEDIA_REF_PREFIX${docRef.id}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchMediaBytes(mediaId: String): Result<ByteArray> {
        bytesCache.get(mediaId)?.let { return Result.success(it) }
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/media/$mediaId"
        return try {
            val uid = requireUserId()
            val docRef = mediaCollection(uid).document(mediaId)
            path = docRef.path
            val snap = docRef.get().await()
            val item = snap.toObject(MediaItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Media not found"))
            val decoded = Base64.decode(item.dataBase64, Base64.DEFAULT)
            bytesCache.put(mediaId, decoded)
            Result.success(decoded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMediaRef(ref: String): Result<Unit> {
        if (!ref.startsWith(MEDIA_REF_PREFIX)) return Result.success(Unit)
        val mediaId = ref.removePrefix(MEDIA_REF_PREFIX)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/media/$mediaId"
        return try {
            val uid = requireUserId()
            val docRef = mediaCollection(uid).document(mediaId)
            path = docRef.path
            docRef.delete().await()
            bytesCache.remove(mediaId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private data class EncodedImage(
        val base64: String,
        val rawBytes: ByteArray,
        val width: Int,
        val height: Int,
    )

    private fun compressAndEncodeUri(uri: Uri): EncodedImage {
        val resolver = context.applicationContext.contentResolver
        val originalBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("READ FAILED")

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(originalBytes, 0, originalBytes.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "INVALID IMAGE" }

        val targetMaxDim = 960
        var sampleSize = 1
        while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > targetMaxDim * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decodedBitmap = BitmapFactory.decodeByteArray(originalBytes, 0, originalBytes.size, decodeOpts)
            ?: throw IllegalArgumentException("DECODE FAILED")

        val maxSide = max(decodedBitmap.width, decodedBitmap.height)
        val scaledBitmap = if (maxSide > targetMaxDim) {
            val ratio = targetMaxDim.toFloat() / maxSide.toFloat()
            val nw = (decodedBitmap.width * ratio).roundToInt().coerceAtLeast(1)
            val nh = (decodedBitmap.height * ratio).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decodedBitmap, nw, nh, true).also {
                if (it !== decodedBitmap) decodedBitmap.recycle()
            }
        } else {
            decodedBitmap
        }

        try {
            var quality = 78
            var compressed = ByteArray(0)
            var b64 = ""
            while (quality >= 35) {
                val out = ByteArrayOutputStream()
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                compressed = out.toByteArray()
                b64 = Base64.encodeToString(compressed, Base64.NO_WRAP)
                if (b64.length <= 560_000) break
                quality -= 10
            }
            require(b64.length <= MAX_MEDIA_BASE64_LEN) {
                "IMAGE TOO LARGE"
            }
            return EncodedImage(
                base64 = b64,
                rawBytes = compressed,
                width = scaledBitmap.width.coerceIn(1, 2048),
                height = scaledBitmap.height.coerceIn(1, 2048),
            )
        } finally {
            scaledBitmap.recycle()
        }
    }
}
