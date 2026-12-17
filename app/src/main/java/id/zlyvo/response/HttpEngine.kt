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

enum class Provider(val label: String) {
    OPENAI("OpenAI-compatible"), GEMINI("Google Gemini"), CLOUDFLARE("Cloudflare Workers AI")
}

@Serializable
data class AiSettings(val profiles: List<ChatConfig> = emptyList(), val systemInstruction: String = "") {
    val available get() = profiles.filter { it.enabled && it.valid }
    fun names() = available.takeIf { it.isNotEmpty() }?.let { list ->
        list.associate { it.id to "AI" } + ("AI" to "AI")
    }.orEmpty()

    suspend inline fun firstReply(onFailure: (Int, Exception) -> Unit,
                           fetch: (ChatConfig) -> String): String? {
        for ((index, profile) in available.withIndex()) {
            try {
                return fetch(profile.copy(systemInstruction = systemInstruction)).ifBlank { throw IOException() }
            } catch (e: CancellationException) { throw e }
            catch (e: IOException) { onFailure(index, e) }
            catch (e: IllegalArgumentException) { onFailure(index, e) }
        }
        return null
    }
}

fun decodeSettings(raw: String): AiSettings {
    val obj = Json.parseToJsonElement(raw).jsonObject
    if ("profiles" in obj || "endpoint" !in obj && "model" !in obj && "apiKey" !in obj)
        return Json.decodeFromJsonElement<AiSettings>(obj)
    val old = Json.decodeFromJsonElement<ChatConfig>(obj)
    return AiSettings(listOf(old.copy(systemInstruction = "")), old.systemInstruction)
}

@Serializable
data class ChatConfig(
    val endpoint: String = "https://api.openai.com/v1/chat/completions",
    val apiKey: String = "",
    val model: String = "",
    val effort: String = "auto",
    val systemInstruction: String = "",
    val provider: Provider = Provider.OPENAI,
    val account: String = "",
    val enabled: Boolean = true
) {
    fun url(): HttpUrl {
        if (provider == Provider.GEMINI) {
            val name = model.removePrefix("models/")
            require(name.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]*")))
            return "https://generativelanguage.googleapis.com/v1beta/models/$name:generateContent".toHttpUrl()
        }
        if (provider == Provider.CLOUDFLARE) {
            require(account.matches(Regex("[a-fA-F0-9]{32}")))
            require(model.split('/').all { it.matches(Regex("[@A-Za-z0-9_-][A-Za-z0-9._@:-]*")) })
            return "https://api.cloudflare.com/client/v4/accounts/$account/ai/run/$model".toHttpUrl()
        }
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
    val gemini = chat.provider == Provider.GEMINI
    val body = if (gemini) buildJsonObject {
        fun part(text: String) = buildJsonArray { addJsonObject { put("text", text) } }
        if (chat.systemInstruction.isNotBlank()) putJsonObject("systemInstruction") {
            put("parts", part(chat.systemInstruction))
        }
        putJsonArray("contents") {
            fun message(role: String, text: String) = addJsonObject { put("role", role); put("parts", part(text)) }
            history.forEach { message("user", it.prompt); message("model", it.answer) }
            message("user", prompt)
        }
    } else buildJsonObject {
        if (chat.provider == Provider.OPENAI) put("model", chat.model)
        val responses = chat.provider == Provider.OPENAI && url.encodedPath.endsWith("/responses")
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
            if (chat.provider == Provider.OPENAI && chat.effort != "auto") put("reasoning_effort", chat.effort)
        }
    }
    return Request.Builder().url(url).apply {
        if (gemini) header("x-goog-api-key", chat.apiKey) else header("Authorization", "Bearer " + chat.apiKey)
    }
        .post(body.toString().toRequestBody("application/json".toMediaType())).build()
}

private fun JsonElement?.stringValue() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonElement?.parts(type: String) = (this as? JsonArray).orEmpty().mapNotNull {
    val part = it as? JsonObject ?: return@mapNotNull null
    if (part["type"].stringValue() == type) part["text"].stringValue() else null
}

fun assistantText(raw: String): String {
    val envelope = Json.parseToJsonElement(raw).jsonObject
    if (envelope["success"] == JsonPrimitive(false)) throw IOException()
    val root = envelope["result"] as? JsonObject ?: envelope
    val candidate = (root["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject
    val parts = (candidate?.get("content") as? JsonObject)?.get("parts") as? JsonArray
    val gemini = parts.orEmpty().mapNotNull {
        val part = it as? JsonObject
        if (part?.get("thought") == JsonPrimitive(true)) null else part?.get("text").stringValue()
    }.joinToString("")
    val choice = (root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
    val content = (choice?.get("message") as? JsonObject)?.get("content")
    val output = (root["output"] as? JsonArray).orEmpty().flatMap {
        val item = it as? JsonObject
        if (item?.get("type").stringValue() == "message" && item?.get("role").stringValue() in listOf(null,"assistant"))
            item?.get("content").parts("output_text") else emptyList()
    }
    return listOf(gemini, root["response"].stringValue(), content.stringValue(), content.parts("text").joinToString("\n"),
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
