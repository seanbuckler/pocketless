package app.pocketless.phone.data

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.pocketless.phone.crypto.AesGcmCodec
import app.pocketless.phone.crypto.KeystoreKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** What the UI is allowed to know about the saved key. The key itself is never exposed as state. */
data class KeyStatus(val saved: Boolean, val hint: String?)

/** Read side used by the relay; an interface so the relay can be unit-tested without Android. */
interface RelaySettings {
    suspend fun apiKey(): String?
    suspend fun model(): ClaudeModel
}

class SettingsStore(context: Context) : RelaySettings {

    private val store = context.applicationContext.settingsDataStore
    private val codec = AesGcmCodec { KeystoreKeys.getOrCreate(KEYSTORE_ALIAS) }

    val keyStatus: Flow<KeyStatus> = store.data.map {
        KeyStatus(saved = it[ENCRYPTED_KEY] != null, hint = it[KEY_HINT])
    }

    val selectedModel: Flow<ClaudeModel> = store.data.map { ClaudeModel.fromApiId(it[MODEL]) }

    suspend fun saveApiKey(key: String) = withContext(Dispatchers.IO) {
        val blob = codec.encrypt(key.encodeToByteArray(), AAD)
        store.edit {
            it[ENCRYPTED_KEY] = Base64.encodeToString(blob, Base64.NO_WRAP)
            it[KEY_HINT] = ApiKeys.hint(key)
        }
    }

    suspend fun clearApiKey() = withContext(Dispatchers.IO) {
        store.edit {
            it.remove(ENCRYPTED_KEY)
            it.remove(KEY_HINT)
        }
        // Rotate the wrapping key too, so any copy of the old blob is permanently dead.
        KeystoreKeys.delete(KEYSTORE_ALIAS)
    }

    suspend fun setModel(model: ClaudeModel) {
        store.edit { it[MODEL] = model.apiId }
    }

    override suspend fun model(): ClaudeModel = selectedModel.first()

    /**
     * Decrypts the key for a single API call. If decryption fails (Keystore reset,
     * tampering, restored from another device) the stale blob is wiped and the
     * user is asked to enter the key again.
     */
    override suspend fun apiKey(): String? = withContext(Dispatchers.IO) {
        val encoded = store.data.first()[ENCRYPTED_KEY] ?: return@withContext null
        try {
            codec.decrypt(Base64.decode(encoded, Base64.NO_WRAP), AAD).decodeToString()
        } catch (e: GeneralSecurityException) {
            clearApiKey()
            null
        } catch (e: IllegalArgumentException) {
            clearApiKey()
            null
        }
    }

    private companion object {
        // A Keystore entry *name*, not a secret (the key material never leaves secure hardware).
        const val KEYSTORE_ALIAS = "pocketless_api_key_wrap_v1" // gitleaks:allow
        val AAD = "pocketless:anthropic_api_key:v1".encodeToByteArray()
        val ENCRYPTED_KEY = stringPreferencesKey("anthropic_api_key_enc")
        val KEY_HINT = stringPreferencesKey("anthropic_api_key_hint")
        val MODEL = stringPreferencesKey("model")
    }
}
