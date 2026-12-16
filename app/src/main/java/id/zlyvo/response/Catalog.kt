package id.zlyvo.response

import android.app.Application
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

internal const val SERVICE = "https://api.neoxr.eu"
internal val endpointPattern = Regex("/api/[A-Za-z0-9_./-]+")
internal fun validPath(path: String) = endpointPattern.matches(path) &&
    path.split('/').none { it == "." || it == ".." } && "//" !in path

data class Endpoint(val title: String, val category: String, val path: String,
                    val params: Map<String, String>, val premium: Boolean) {
    fun configure(old: Profile): Profile {
        val query = params.entries.mapIndexed { index, (key, value) ->
            val arg = if (params.size == 1) "{{args}}" else if (index == 0) "{{args.0}}" else value
            "$key=$arg"
        }.joinToString("\n")
        return old.copy(catalogBound = true, name = title, base = SERVICE, endpoint = path, query = query)
    }
}

fun parseCatalog(raw: String): List<Endpoint> {
    val rows = Json.parseToJsonElement(raw).jsonObject.getValue("data").jsonObject.getValue("routers").jsonArray
    return rows.mapNotNull { element ->
        val row = element.jsonObject
        fun field(k: String) = (row[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val path = field("path").substringBefore('?')
        if (!validPath(path) || field("method") != "GET" || field("error") != "false") return@mapNotNull null
        val examples = row["example"] as? JsonObject ?: JsonObject(emptyMap())
        val keys = (row["parameter"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty() + examples.keys
        val params = keys.distinct().filter { it.matches(Regex("[A-Za-z0-9_.-]+")) && !it.equals("apikey", true) }
            .associateWith { key ->
                val v = examples[key]
                val value = when (v) {
                    is JsonArray -> v.filterIsInstance<JsonObject>().firstOrNull { it["selected"] == JsonPrimitive(true) }
                        ?.get("name")?.jsonPrimitive?.content
                    is JsonPrimitive -> v.contentOrNull
                    else -> null
                }
                if (key in setOf("session","email","pwd","password","sitekey","userid") ||
                    value?.contains("token=") == true || value?.contains("apikey=") == true) ""
                else value.orEmpty().lineSequence().first().take(500)
            }
        Endpoint(field("name"), field("category"), path, params, field("premium") == "true")
    }.also { require(it.isNotEmpty()) }
}

@Singleton
class Catalog @Inject constructor(private val app: Application) {
    val entries = MutableStateFlow<List<Endpoint>>(emptyList())
    private val cache get() = File(app.filesDir, "collection.json")

    @Synchronized private fun load(): List<Endpoint> {
        if (entries.value.isEmpty()) entries.value = runCatching { parseCatalog(cache.readText()) }
            .getOrElse { app.assets.open("collections.json").bufferedReader().use { parseCatalog(it.readText()) } }
        return entries.value
    }

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) { load() }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val client = OkHttpClient.Builder().followRedirects(false).callTimeout(20, TimeUnit.SECONDS).build()
        client.newCall(Request.Builder().url("$SERVICE/data/collections").build()).execute().use {
            val body = requireNotNull(it.body)
            require(it.isSuccessful && !body.source().request(4_194_305))
            val raw = body.string()
            val parsed = parseCatalog(raw)
            val tmp = File(app.filesDir, "collection.tmp")
            tmp.writeText(raw)
            check(tmp.renameTo(cache))
            entries.value = parsed
        }
    }
}
