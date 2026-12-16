package id.zlyvo.response

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

val methods = listOf("GET", "POST", "PUT", "PATCH", "DELETE")
private const val MAX_BYTES = 1_048_576L

data class Fetch(
    val code: Int, val ms: Long, val mime: String, val size: Long,
    val headers: String, val raw: String, val tree: JsonElement?
) {
    val ok get() = code in 200..299
}

fun pairs(lines: String): List<Pair<String, String>> = lines.lineSequence()
    .filter { it.isNotBlank() }.map {
        val key = it.substringBefore('=').trim()
        require('=' in it && key.isNotBlank() && "{{" !in key)
        key to it.substringAfter('=').trim()
    }.toList()

class RequestFactory(private val localTest: Boolean = false) {
    fun create(d: Draft, vars: Variables): Request {
        val p = d.profile
        require(p.method in methods && p.timeout in 1..120)
        // Resolve path segments separately. A message can never choose the authority.
        val authority = p.base.substringAfter("://").substringBefore('/')
        require("{{" !in authority && '@' !in authority && '?' !in p.base && '#' !in p.base)
        val origin = (p.base.substringBefore("://") + "://" + authority).toHttpUrl()
        require(origin.isHttps || localTest && origin.host == "localhost")
        require(origin.username.isEmpty() && origin.password.isEmpty())
        val url = origin.newBuilder()
        val pathVars = pairs(p.paths).toMap()
        val basePath = p.base.substringAfter("://").substringAfter('/', "")
        require('?' !in p.endpoint && '#' !in p.endpoint)
        for (segment in (basePath.trim('/') + "/" + p.endpoint.trim('/')).split('/').filter(String::isNotBlank)) {
            val mapped = if (segment.startsWith("{") && !segment.startsWith("{{") && segment.endsWith("}"))
                pathVars.getValue(segment.drop(1).dropLast(1)) else segment
            val part = vars.render(mapped)
            require(part != "." && part != "..")
            url.addPathSegment(part)
        }
        if (p.endpoint.endsWith('/')) url.addPathSegment("")
        pairs(p.query).forEach { (key, value) -> url.addQueryParameter(key, vars.render(value)) }

        val req = Request.Builder()
        require(p.keyName.isBlank() || "{{" !in p.keyName)
        fun header(name: String, value: String) {
            require(name.lowercase() !in setOf("host","content-length","transfer-encoding","connection","proxy-authorization"))
            req.header(name, value)
        }
        pairs(p.headers).forEach { (key, value) -> header(key, vars.render(value)) }
        val secret = d.secret
        if (p.auth != Auth.NONE) require(secret.isNotBlank())
        when (p.auth) {
            Auth.NONE -> Unit
            Auth.BEARER -> header("Authorization", "Bearer $secret")
            Auth.BASIC -> {
                require(':' in secret)
                header("Authorization", Credentials.basic(secret.substringBefore(':'), secret.substringAfter(':')))
            }
            Auth.HEADER -> header(p.keyName, secret)
            Auth.QUERY -> {
                require(p.keyName.isNotBlank())
                url.setQueryParameter(p.keyName, secret)
            }
            Auth.CUSTOM -> pairs(secret).forEach { (k, v) -> header(k, v) }
        }
        val body = if (!p.hasBody) null else when (p.format) {
            Body.JSON -> vars.json(Json.parseToJsonElement(p.body)).toString()
                .toRequestBody("application/json".toMediaType())
            Body.TEXT -> vars.render(p.body).toRequestBody("text/plain".toMediaType())
            Body.FORM -> FormBody.Builder().apply {
                pairs(p.body).forEach { (k,v) -> add(k, vars.render(v)) }
            }.build()
            Body.MULTIPART -> MultipartBody.Builder().setType(MultipartBody.FORM).apply {
                pairs(p.body).forEach { (k,v) -> addFormDataPart(k, vars.render(v)) }
            }.build()
        }
        return req.url(url.build()).method(p.method, body).build()
    }
}

fun failure(e: Exception): String = when (e) {
    is java.io.InterruptedIOException -> "Waktu permintaan habis"
    is javax.net.ssl.SSLException -> "Sertifikat atau koneksi TLS tidak valid"
    is java.net.UnknownHostException -> "Host tidak ditemukan"
    is IOException -> "Koneksi gagal atau respons terlalu besar"
    else -> "Periksa URL HTTPS, parameter, autentikasi, isi dan template"
}

@Singleton
class HttpEngine @Inject constructor() {
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).build()

    suspend fun fetch(draft: Draft, vars: Variables, factory: RequestFactory = RequestFactory()): Fetch =
        withContext(Dispatchers.IO) {
            val request = factory.create(draft, vars)
            val start = System.nanoTime()
            val call = client.newCall(request)
            call.timeout().timeout(draft.profile.timeout.toLong(), TimeUnit.SECONDS)
            suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) { cont.resumeWithException(e) }
                    override fun onResponse(call: Call, response: Response) {
                        try {
                            val result = response.use {
                                val body = requireNotNull(it.body)
                                if (body.contentLength() > MAX_BYTES || body.source().request(MAX_BYTES + 1))
                                    throw IOException("limit")
                                val bytes = body.bytes()
                                val raw = draft.redact(bytes.toString(body.contentType()?.charset() ?: Charsets.UTF_8))
                                val tree = runCatching { Json.parseToJsonElement(raw) }.getOrNull()
                                val safe = it.headers.names().joinToString("\n") { key ->
                                    val value = if (key.lowercase() in setOf("content-type","content-length","date","cache-control","server"))
                                        it.header(key) else "••••"
                                    "$key: $value"
                                }
                                Fetch(it.code, (System.nanoTime() - start) / 1_000_000,
                                    body.contentType()?.toString() ?: "–", bytes.size.toLong(), draft.redact(safe), raw, tree)
                            }
                            cont.resume(result)
                        } catch (e: Exception) { cont.resumeWithException(e) }
                    }
                })
            }
        }
}

// Keep reflected authentication material out of previews and outgoing text.
internal fun Draft.redact(text: String): String {
    val values = when (profile.auth) {
        Auth.NONE -> emptyList()
        Auth.CUSTOM -> pairs(secret).map { it.second }
        Auth.BASIC -> listOf(secret, secret.substringAfter(':'),
            Credentials.basic(secret.substringBefore(':'), secret.substringAfter(':')).removePrefix("Basic "))
        else -> listOf(secret)
    }
    return values.filter { it.isNotBlank() }.fold(text) { output, token -> output.replace(token, "••••") }
}
