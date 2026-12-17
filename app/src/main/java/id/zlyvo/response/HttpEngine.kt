package id.zlyvo.response

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.serialization.Serializable
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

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

val efforts = listOf("auto", "none", "minimal", "low", "medium", "high", "xhigh")

@Serializable
data class ChatConfig(
    val endpoint: String = "https://api.openai.com/v1/chat/completions",
    val apiKey: String = "",
    val model: String = "",
    val effort: String = "auto",
    val systemInstruction: String = ""
) {
    fun url(): HttpUrl {
        require(endpoint.startsWith("https://") && endpoint.none { it.isWhitespace() || it == '\\' })
        val parsed = endpoint.trimEnd('/').toHttpUrl()
        require(parsed.username.isEmpty() && parsed.password.isEmpty() && parsed.query == null && parsed.fragment == null)
        return when {
            parsed.encodedPath == "/" -> parsed.newBuilder().addPathSegments("v1/chat/completions").build()
            parsed.encodedPath.endsWith("/v1") -> parsed.newBuilder().addPathSegments("chat/completions").build()
            else -> parsed
        }
    }

    val id get() = "chat:" + digest(url().toString())
    val valid get() = runCatching { url() }.isSuccess && model.isNotBlank() &&
        apiKey.isNotBlank() && apiKey.all { it.code in 33..126 } && effort in efforts

    override fun toString() = "ChatConfig(redacted)"
}

fun chatRequest(chat: ChatConfig, prompt: String, history: List<Turn> = emptyList()): Request {
    require(chat.valid && prompt.isNotBlank())
    val url = chat.url()
    val body = buildJsonObject {
        put("model", chat.model)
        val responses = url.encodedPath.endsWith("/responses")
        val instruction = chat.systemInstruction.takeIf { it.isNotBlank() }
        val messages = buildJsonArray {
            if (!responses && instruction != null) {
                addJsonObject { put("role", "system"); put("content", instruction) }
            }
            history.forEach { turn ->
                addJsonObject { put("role", "user"); put("content", turn.prompt) }
                addJsonObject { put("role", "assistant"); put("content", turn.answer) }
            }
            addJsonObject { put("role", "user"); put("content", prompt) }
        }
        if (responses) {
            if (instruction != null) put("instructions", instruction)
            if (history.isEmpty()) put("input", prompt) else put("input", messages)
            if (chat.effort != "auto") putJsonObject("reasoning") { put("effort", chat.effort) }
        } else {
            put("messages", messages)
            if (chat.effort != "auto") put("reasoning_effort", chat.effort)
        }
    }
    return Request.Builder().url(url).header("Authorization", "Bearer " + chat.apiKey)
        .post(body.toString().toRequestBody("application/json".toMediaType())).build()
}

private fun JsonElement?.stringValue() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonElement?.parts(type: String) = (this as? JsonArray).orEmpty().mapNotNull {
    val part = it as? JsonObject ?: return@mapNotNull null
    if (part["type"].stringValue() == type) part["text"].stringValue() else null
}

fun assistantText(raw: String): String {
    val root = Json.parseToJsonElement(raw).jsonObject
    val choice = (root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
    val content = (choice?.get("message") as? JsonObject)?.get("content")
    val output = (root["output"] as? JsonArray).orEmpty().flatMap {
        val item = it as? JsonObject
        if (item?.get("type").stringValue() == "message" && item?.get("role").stringValue() in listOf(null,"assistant"))
            item?.get("content").parts("output_text") else emptyList()
    }
    return listOf(content.stringValue(), content.parts("text").joinToString("\n"),
        root["output_text"].stringValue(), output.joinToString("\n"))
        .firstNotNullOfOrNull { it?.trim()?.takeIf(String::isNotEmpty) } ?: throw IOException("No text")
}

class ApiFailure(val status: Int) : IOException()

@Singleton
class HttpEngine @Inject constructor() {
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(90, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS).build()

    suspend fun fetch(chat: ChatConfig, prompt: String, history: List<Turn> = emptyList()): String =
        client.newCall(chatRequest(chat, prompt, history)).awaitBody { response ->
            if (!response.isSuccessful) throw ApiFailure(response.code)
            val source = requireNotNull(response.body).source()
            require(!source.request(1_048_577L))
            assistantText(source.readUtf8()).replace(chat.apiKey, "[redacted]")
        }
}
