package id.zlyvo.response

import android.app.Application
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import java.util.Base64
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

private val android.content.Context.vault by preferencesDataStore("profiles")

@Singleton
class Vault @Inject constructor(app: Application) {
    private val config = stringPreferencesKey("chat.config.v1")
    private val store = app.vault
    private val alias = "wabot-profiles-v1"
    private val key by lazy {
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        keys.getKey(alias, null) as? SecretKey ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
    private fun encrypt(id: String, text: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(id.toByteArray())
        return Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()))
    }
    private fun decrypt(id: String, text: String): String {
        val bytes = Base64.getDecoder().decode(text)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
        cipher.updateAAD(id.toByteArray())
        return cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
    }

    val settings = store.data.map { prefs ->
        prefs[config]?.let { decodeSettings(decrypt(config.name, it)) } ?: AiSettings()
    }.flowOn(Dispatchers.IO)

    suspend fun save(value: AiSettings?) = withContext(Dispatchers.IO) {
        store.edit {
            val old = it[config]?.let { raw -> decodeSettings(decrypt(config.name, raw)) }
            if (old == null || value == null || old.profiles.map { p -> p.copy(enabled = true) }.toSet() !=
                value.profiles.map { p -> p.copy(enabled = true) }.toSet()) it.clear()
            if (value != null) it[config] = encrypt(config.name, Json.encodeToString(value))
        }
        Unit
    }

    private val history = stringPreferencesKey("chat.memory.v1")

    private fun decode(prefs: Preferences): Conversations = prefs[history]?.let {
        Json.decodeFromString<Conversations>(decrypt(history.name, it))
    }.orEmpty()

    suspend fun recall(id: String): List<Turn> = withContext(Dispatchers.IO) {
        decode(store.data.first()).recent(System.currentTimeMillis())[id].orEmpty()
    }

    suspend fun remember(id: String, turn: Turn, expected: AiSettings) = withContext(Dispatchers.IO) {
        store.edit { prefs ->
            val current = prefs[config]?.let { decodeSettings(decrypt(config.name, it)) } ?: AiSettings()
            if (current == expected) {
                val next = decode(prefs).append(id, turn)
                prefs[history] = encrypt(history.name, Json.encodeToString(next))
            }
        }
        Unit
    }

    suspend fun clearMemory() {
        store.edit { it.remove(history) }
    }

    suspend fun purgeLegacy() {
        store.edit { prefs ->
            val saved = prefs[config]
            val turns = decode(prefs).recent(System.currentTimeMillis())
            prefs.clear()
            if (turns.isNotEmpty()) prefs[history] = encrypt(history.name, Json.encodeToString(turns))
            if (saved != null) prefs[config] = saved
        }
    }
}
