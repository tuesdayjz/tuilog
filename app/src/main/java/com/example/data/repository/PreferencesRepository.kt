package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.UserPreferences
import com.example.ui.theme.TuiFontSizePreset
import com.example.ui.theme.TuiFrameStyle
import com.example.ui.theme.TuiThemeId
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private val Context.tuiDataStore: DataStore<Preferences> by preferencesDataStore(name = "tuilog_prefs")

data class LocalTuiPrefs(
    val themeId: TuiThemeId = TuiThemeId.TOKYO_NIGHT,
    val frameStyle: TuiFrameStyle = TuiFrameStyle.SINGLE,
    val fontSizePreset: TuiFontSizePreset = TuiFontSizePreset.STANDARD,
    val museRelayUrl: String = "",
    val museRelayTokenLocal: String = "",
)

class PreferencesRepository(
    context: Context,
    private val db: FirebaseFirestore,
) {
    private val dataStore = context.applicationContext.tuiDataStore
    private val auth = Firebase.auth

    private object Keys {
        val THEME_ID = stringPreferencesKey("theme_id")
        val FRAME_STYLE = stringPreferencesKey("frame_style")
        val FONT_SIZE = stringPreferencesKey("font_size_preset")
        val MUSE_RELAY_URL = stringPreferencesKey("muse_relay_url")
        val MUSE_RELAY_TOKEN_LOCAL = stringPreferencesKey("muse_relay_token_local")
    }

    val localPrefsFlow: Flow<LocalTuiPrefs> = dataStore.data.map { prefs ->
        LocalTuiPrefs(
            themeId = TuiThemeId.fromKey(prefs[Keys.THEME_ID]),
            frameStyle = TuiFrameStyle.fromKey(prefs[Keys.FRAME_STYLE]),
            fontSizePreset = TuiFontSizePreset.fromKey(prefs[Keys.FONT_SIZE]),
            museRelayUrl = prefs[Keys.MUSE_RELAY_URL] ?: "",
            museRelayTokenLocal = prefs[Keys.MUSE_RELAY_TOKEN_LOCAL] ?: "",
        )
    }

    suspend fun saveLocalTheme(themeId: TuiThemeId) {
        dataStore.edit { it[Keys.THEME_ID] = themeId.storageKey }
    }

    suspend fun saveLocalFrameStyle(frameStyle: TuiFrameStyle) {
        dataStore.edit { it[Keys.FRAME_STYLE] = frameStyle.storageKey }
    }

    suspend fun saveLocalFontSize(fontSizePreset: TuiFontSizePreset) {
        dataStore.edit { it[Keys.FONT_SIZE] = fontSizePreset.storageKey }
    }

    suspend fun saveLocalMuseRelay(url: String, localBearerToken: String) {
        dataStore.edit {
            it[Keys.MUSE_RELAY_URL] = url.trim().take(500)
            it[Keys.MUSE_RELAY_TOKEN_LOCAL] = localBearerToken.trim()
        }
    }

    fun observeCloudPreferences(userId: String): Flow<UserPreferences?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/settings/preferences"
        emitAll(
            db.document(path).snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserPreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncCloudPreferences(
        userId: String,
        themeId: TuiThemeId,
        frameStyle: TuiFrameStyle,
        fontSizePreset: TuiFontSizePreset,
        museRelayUrl: String?,
    ): Result<Unit> {
        val path = "users/$userId/settings/preferences"
        return try {
            val uid = auth.currentUser?.uid
                ?: return Result.failure(IllegalStateException("Not signed in"))
            if (uid != userId) {
                return Result.failure(IllegalStateException("Account mismatch"))
            }
            val docRef = db.document(path)
            val existing = docRef.get().await()
            val cleanUrl = museRelayUrl?.trim()?.take(500)?.ifBlank { null }
            if (existing.exists()) {
                val updateMap = mutableMapOf<String, Any?>(
                    "themeId" to themeId.storageKey,
                    "frameStyle" to frameStyle.storageKey,
                    "fontSizePreset" to fontSizePreset.storageKey,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (cleanUrl != null) {
                    updateMap["museRelayUrl"] = cleanUrl
                } else {
                    updateMap["museRelayUrl"] = FieldValue.delete()
                }
                docRef.update(updateMap).await()
            } else {
                val createMap = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "themeId" to themeId.storageKey,
                    "frameStyle" to frameStyle.storageKey,
                    "fontSizePreset" to fontSizePreset.storageKey,
                    "museRelayUrl" to cleanUrl,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun applyCloudToLocal(cloud: UserPreferences) {
        dataStore.edit {
            it[Keys.THEME_ID] = TuiThemeId.fromKey(cloud.themeId).storageKey
            it[Keys.FRAME_STYLE] = TuiFrameStyle.fromKey(cloud.frameStyle).storageKey
            it[Keys.FONT_SIZE] = TuiFontSizePreset.fromKey(cloud.fontSizePreset).storageKey
            if (!cloud.museRelayUrl.isNullOrBlank()) {
                it[Keys.MUSE_RELAY_URL] = cloud.museRelayUrl
            }
        }
    }
}
