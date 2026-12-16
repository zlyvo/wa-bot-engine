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
    private val decoder = Json { ignoreUnknownKeys = true }
    private val global = stringPreferencesKey("settings.apiKey")
    val configured = app.vault.data.map { it[global] != null }
    suspend fun setKey(value: String) = withContext(Dispatchers.IO) {
        store.edit {
            if (value.isBlank()) it.remove(global)
            else it[global] = encrypt(global.name, value.trim())
        }
        Unit
    }

    suspend fun apiKey() = withContext(Dispatchers.IO) {
        store.data.first()[global]?.let { decrypt(global.name, it) }.orEmpty()
    }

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

    val profiles = store.data.map { prefs ->
        prefs.asMap().filterKeys { it.name.startsWith("profile.") }.map { (k, value) ->
            decoder.decodeFromString<Profile>(decrypt(k.name, value as String))
        }.sortedBy { it.name }
    }.flowOn(Dispatchers.IO)

    suspend fun read(id: String): Draft? = withContext(Dispatchers.IO) {
        val prefs = store.data.first()
        val profile = prefs[stringPreferencesKey("profile.$id")] ?: return@withContext null
        val parsed = decoder.decodeFromString<Profile>(decrypt("profile.$id", profile))
        Draft(parsed)
    }

    suspend fun save(draft: Draft) = withContext(Dispatchers.IO) {
        val p = draft.profile
        val id = p.id
        store.edit {
            it[stringPreferencesKey("profile.$id")] = encrypt("profile.$id", Json.encodeToString(p))
            it.remove(stringPreferencesKey("auth.$id"))
        }
        Unit
    }

    suspend fun delete(id: String) {
        store.edit {
            it.remove(stringPreferencesKey("profile.$id"))
            it.remove(stringPreferencesKey("auth.$id"))
        }
    }
}
