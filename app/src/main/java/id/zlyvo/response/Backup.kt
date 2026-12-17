package id.zlyvo.response

import android.app.Application
import android.net.Uri
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

import javax.inject.Inject

@Serializable
data class ChatBackup(val endpoint: String, val model: String, val effort: String)

@Serializable
data class Configuration(val format: String, val rules: List<Rule>, val chat: ChatBackup? = null, val excludedGroups: String = "")

private const val FORMAT = "wa-bot/config-2"
private const val MAX_SIZE = 4 * 1024 * 1024
private val codec = Json { prettyPrint = true; encodeDefaults = true; ignoreUnknownKeys = true }

internal fun encodeConfig(chat: ChatConfig?, rules: List<Rule>, excludedGroups: String = ""): String {
    val data = Configuration(FORMAT, rules.map { it.copy(approvedFor = "") },
        chat?.let { ChatBackup(it.endpoint, it.model, it.effort) }, excludedGroups)
    val json = codec.encodeToString(data)
    val key = chat?.apiKey.orEmpty()
    if (key.isNotBlank()) require(!json.contains(codec.encodeToString(key).drop(1).dropLast(1)))
    require(json.toByteArray().size <= MAX_SIZE)
    return json
}

internal fun restoreConfig(json: String): Configuration {
    val data = codec.decodeFromString<Configuration>(json)
    require(data.format in setOf(FORMAT, "wa-bot/config-1") && data.rules.size <= 2000)
    val chat = data.chat?.takeIf { data.format == FORMAT }
    chat?.let { require(ChatConfig(it.endpoint, "check", it.model, it.effort).valid) }
    val rules = data.rules.map {
        require((it.keyword.isNotBlank() || it.mode == Trigger.ALL_MESSAGES) && it.cooldown in 0..86400)
        if (it.mode == Trigger.REGEX) com.google.re2j.Pattern.compile(it.keyword)
        it.copy(id = 0, approvedFor = "", enabled = false,
            api = if (it.api.isNotEmpty() && data.format != FORMAT) "unlinked" else it.api)
    }
    return Configuration(FORMAT, rules, chat, data.excludedGroups)
}

class Backup @Inject constructor(
    private val app: Application, private val vault: Vault, private val db: ReplyDao
) {
    suspend fun write(uri: Uri) = withContext(Dispatchers.IO) {
        val json = encodeConfig(vault.chat.first(), db.rules().first(), app.options.first().excludedGroups)
        requireNotNull(app.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(json) }
    }

    suspend fun read(uri: Uri) = withContext(Dispatchers.IO) {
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
        val data = restoreConfig(bytes.decodeToString())
        data.chat?.let {
            if (vault.chat.first() == null) vault.save(ChatConfig(it.endpoint, "", it.model, it.effort))
        }
        if (data.excludedGroups.isNotBlank()) {
            app.excludeGroups(app.options.first().excludedGroups + "\n" + data.excludedGroups)
        }
        db.insertAll(data.rules)
    }
}
