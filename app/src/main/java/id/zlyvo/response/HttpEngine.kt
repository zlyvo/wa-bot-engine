package id.zlyvo.response

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class Fetch(
    val code: Int, val ms: Long, val mime: String, val size: Long,
    val headers: String, val raw: String, val tree: JsonElement?, val binary: File? = null
) {
    val ok get() = code in 200..299
}

fun pairs(lines: String): List<Pair<String, String>> = lines.lineSequence()
    .filter { it.isNotBlank() }.map {
        val key = it.substringBefore('=').trim()
        require('=' in it && key.matches(Regex("[A-Za-z0-9_.-]+")) && !key.equals("apikey", true))
        key to it.substringAfter('=').trim()
    }.toList()

object RequestFactory {
    fun create(d: Draft, vars: Variables): Request {
        val p = d.profile
        require(p.catalogBound && p.base == SERVICE && validPath(p.endpoint) && p.timeout in 1..120)
        require(d.secret.isNotBlank())
        val url = SERVICE.toHttpUrl().newBuilder().encodedPath(p.endpoint)
        pairs(p.query).forEach { (key, value) -> url.addQueryParameter(key, vars.render(value)) }
        url.addQueryParameter("apikey", d.secret)
        return Request.Builder().url(url.build()).build()
    }
}

internal suspend fun <T> Call.awaitBody(read: (Response) -> T): T = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { cont.resumeWithException(e) }
        override fun onResponse(call: Call, response: Response) {
            try { cont.resume(response.use(read)) }
            catch (e: Exception) { cont.resumeWithException(e) }
        }
    })
}

class MissingKey : Exception()
class InvalidEndpoint : Exception()

@Singleton
class HttpEngine @Inject constructor(private val vault: Vault, private val catalog: Catalog,
                                     private val media: MediaQueue) {
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).build()

    suspend fun fetch(draft: Draft, vars: Variables): Fetch = withContext(Dispatchers.IO) {
        val p = draft.profile
        if (!p.catalogBound || catalog.ensureLoaded().none { it.path == p.endpoint }) throw InvalidEndpoint()
        val key = vault.apiKey().ifBlank { throw MissingKey() }
        val request = RequestFactory.create(Draft(p, key), vars)
        val start = System.nanoTime()
        val call = client.newCall(request)
        call.timeout().timeout(p.timeout.toLong(), TimeUnit.SECONDS)
        call.awaitBody { response ->
            val body = requireNotNull(response.body)
            val mime = body.contentType()?.toString().orEmpty()
            val safe = response.headers.names().joinToString("\n") { name ->
                val value = if (name.lowercase() in setOf("content-type","content-length","date","cache-control"))
                    response.header(name) else "••••"
                "$name: $value"
            }
            val binary = response.isSuccessful && (mime.substringBefore('/') in setOf("video","audio","image") ||
                mime.startsWith("application/") && !mime.contains("json") && !mime.contains("xml"))
            val file = if (binary) {
                val max = p.actions.filter { it.source == Source.RAW_BINARY }.maxOfOrNull { it.maxMb } ?: 20
                media.buffer(body, max)
            } else null
            val bytes = if (file == null) {
                if (body.contentLength() > 1048576 || body.source().request(1048577)) throw IOException("limit")
                body.bytes()
            } else byteArrayOf()
            val raw = bytes.toString(body.contentType()?.charset() ?: Charsets.UTF_8).replace(key, "••••")
            val tree = runCatching { Json.parseToJsonElement(raw) }.getOrNull()
            Fetch(response.code, (System.nanoTime() - start) / 1000000, mime,
                file?.length() ?: bytes.size.toLong(), safe.replace(key, "••••"), raw, tree, file)
        }
    }
}
