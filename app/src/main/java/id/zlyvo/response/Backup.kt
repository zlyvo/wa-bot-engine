package id.zlyvo.response

import android.app.Application
import android.net.Uri
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject

@Serializable
data class Configuration(val format: String, val profiles: List<Profile>, val rules: List<Rule>)

private const val FORMAT = "wa-bot/config-1"
private const val MAX_SIZE = 4 * 1024 * 1024
private val codec = Json { prettyPrint = true; encodeDefaults = true }

internal fun encodeConfig(profiles: List<Profile>, rules: List<Rule>, key: String): String {
    val data = Configuration(FORMAT, profiles.map { it.copy(base = "") },
        rules.map { it.copy(approvedFor = "") })
    // Refuse exports containing a credential pasted into free-form configuration.
    val json = codec.encodeToString(data)
    if (key.isNotBlank()) require(!json.contains(codec.encodeToString(key).drop(1).dropLast(1)))
    require(json.toByteArray().size <= MAX_SIZE)
    return json
}

internal fun restoreConfig(json: String, endpoints: Set<String>): Configuration {
    val data = codec.decodeFromString<Configuration>(json)
    require(data.format == FORMAT && data.profiles.size <= 500 && data.rules.size <= 2000)
    val ids = data.profiles.associate { it.id to UUID.randomUUID().toString() }
    require(ids.size == data.profiles.size && "" !in ids)
    val profiles = data.profiles.map {
        val p = it.copy(id = ids.getValue(it.id), base = SERVICE, enabled = false)
        require(p.endpoint in endpoints && p.actions.size in 1..10 && validate(p, Incoming("sample"), ""))
        p
    }
    val rules = data.rules.map {
        require((it.keyword.isNotBlank() || it.mode == Trigger.ALL_MESSAGES) && it.cooldown in 0..86400)
        if (it.mode == Trigger.REGEX) com.google.re2j.Pattern.compile(it.keyword)
        it.copy(id = 0, approvedFor = "", enabled = false, api = if (it.api.isEmpty()) "" else ids.getValue(it.api))
    }
    return Configuration(FORMAT, profiles, rules)
}

class Backup @Inject constructor(
    private val app: Application, private val vault: Vault, private val db: ReplyDao, private val catalog: Catalog
) {
    suspend fun write(uri: Uri) = withContext(Dispatchers.IO) {
        val json = encodeConfig(vault.profiles.first(), db.rules().first(), vault.apiKey())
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
        val data = restoreConfig(bytes.decodeToString(), catalog.ensureLoaded().map { it.path }.toSet())
        try {
            data.profiles.forEach { vault.save(Draft(it)) }
            db.insertAll(data.rules)
        } catch (e: Exception) {
            withContext(NonCancellable) { data.profiles.forEach { vault.delete(it.id) } }
            throw e
        }
    }
}
