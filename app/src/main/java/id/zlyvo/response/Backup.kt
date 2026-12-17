package id.zlyvo.response

import android.app.Application
import android.net.Uri
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

import javax.inject.Inject
import java.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class ChatBackup(val endpoint: String, val model: String, val effort: String)

@Serializable
data class Configuration(val format: String, val rules: List<Rule>, val chat: ChatBackup? = null, val ai: AiSettings? = null)

private const val FORMAT = "wa-bot/config-2"
private const val MAX_SIZE = 4 * 1024 * 1024
private val codec = Json { prettyPrint = true; encodeDefaults = true; ignoreUnknownKeys = true }

@Serializable
private data class EnvelopeV3(val format: String, val payload: String)

private const val SEALED = "wa-bot/encrypted-3"

private fun cipher(mode: Int, password: String, salt: ByteArray, nonce: ByteArray): Cipher {
    require(password.length >= 8)
    val spec = PBEKeySpec(password.toCharArray(), salt, 600_000, 256)
    val bytes = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    return Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(bytes, "AES"), GCMParameterSpec(128, nonce))
        bytes.fill(0)
        updateAAD(SEALED.toByteArray())
    }
}

internal fun encodeConfig(ai: AiSettings, rules: List<Rule>, password: String): String {
    val data = Configuration(SEALED, rules.map { it.copy(approvedFor = "") }, ai = ai)
    val random = SecureRandom()
    val salt = ByteArray(16).also(random::nextBytes)
    val nonce = ByteArray(12).also(random::nextBytes)
    val encrypted = cipher(Cipher.ENCRYPT_MODE, password, salt, nonce)
        .doFinal(Json.encodeToString(data).toByteArray())
    val json = Json.encodeToString(EnvelopeV3(SEALED, Base64.getEncoder().encodeToString(salt + nonce + encrypted)))
    require(rules.size <= 2000 && json.length <= MAX_SIZE)
    return json
}

internal fun restoreConfig(json: String, password: String = ""): Configuration {
    val encrypted = password.isNotEmpty()
    val data = if (encrypted) {
        val envelope = Json.decodeFromString<EnvelopeV3>(json)
        require(envelope.format == SEALED)
        val bytes = Base64.getDecoder().decode(envelope.payload)
        require(bytes.size >= 44)
        val plain = cipher(Cipher.DECRYPT_MODE, password, bytes.copyOfRange(0,16), bytes.copyOfRange(16,28))
            .doFinal(bytes, 28, bytes.size - 28)
        Json.decodeFromString<Configuration>(plain.decodeToString()).also {
            require(it.format == SEALED && it.ai != null)
            require(it.ai.profiles.all { p -> p.copy(apiKey = "check").valid && p.systemInstruction.isEmpty() })
        }
    } else codec.decodeFromString<Configuration>(json).also {
        require(it.format in setOf(FORMAT, "wa-bot/config-1") && it.ai == null)
    }
    require(data.rules.size <= 2000)
    val chat = data.chat?.takeIf { data.format == FORMAT }
    chat?.let { require(ChatConfig(it.endpoint, "check", it.model, it.effort).valid) }
    val rules = data.rules.map {
        require((it.keyword.isNotBlank() || it.mode == Trigger.ALL_MESSAGES) && it.cooldown in 0..86400)
        if (it.mode == Trigger.REGEX) com.google.re2j.Pattern.compile(it.keyword)
        it.copy(id = 0, approvedFor = "", enabled = false,
            api = if (it.api.isEmpty()) "" else if (encrypted) "AI" else "unlinked")
    }
    return Configuration(data.format, rules, chat, data.ai)
}

class Backup @Inject constructor(
    private val app: Application, private val vault: Vault, private val db: ReplyDao
) {
    suspend fun write(uri: Uri, password: String) = withContext(Dispatchers.IO) {
        val json = encodeConfig(vault.settings.first(), db.rules().first(), password)
        requireNotNull(app.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(json) }
    }

    suspend fun read(uri: Uri, password: String) = withContext(Dispatchers.IO) {
        val bytes = requireNotNull(app.contentResolver.openInputStream(uri)).use { stream ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
                val count = stream.read(buf)
                if (count < 0) break
                require(out.size() + count <= MAX_SIZE)
                out.write(buf, 0, count)
            }
            out.toByteArray()
        }
        val data = restoreConfig(bytes.decodeToString().removePrefix("\uFEFF").trim(), password)
        data.ai?.let {
            db.unlinkAi()
            vault.save(it)
        }
        data.chat?.let {
            val old = vault.settings.first()
            if (old.profiles.isEmpty()) vault.save(old.copy(profiles = listOf(ChatConfig(it.endpoint, "", it.model, it.effort))))
        }
        db.insertAll(data.rules)
    }
}
