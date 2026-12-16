package id.zlyvo.response

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.util.UUID

enum class Auth { NONE, BEARER, HEADER, QUERY, BASIC, CUSTOM }
enum class Body { JSON, TEXT, FORM, MULTIPART }
enum class Source { JSON_PATH, PLAIN_TEXT, STATIC_TEXT, TEMPLATE }

@Serializable
data class Action(
    val source: Source = Source.JSON_PATH,
    val value: String = "$",
    val before: Boolean = false,
    val delayMs: Long = 0,
    val continueOnError: Boolean = false
)

@Serializable
data class Profile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val description: String = "",
    val enabled: Boolean = true,
    val base: String = "",
    val endpoint: String = "",
    val method: String = "GET",
    val headers: String = "",
    val query: String = "",
    val paths: String = "",
    val auth: Auth = Auth.NONE,
    val keyName: String = "",
    val format: Body = Body.JSON,
    val body: String = "",
    val timeout: Int = 30,
    val error: String = "",
    val actions: List<Action> = listOf(Action())
) {
    val hasBody get() = method != "GET" && (method != "DELETE" || body.isNotEmpty())
    val prettyHost get() = base.substringBefore('?').substringBefore('#').substringBefore("{{")
}

data class Draft(val profile: Profile = Profile(), val secret: String = "")

object Paths {
    private val simple = Regex("[A-Za-z_][A-Za-z0-9_]*")
    private val step = Regex("""\.([A-Za-z_][A-Za-z0-9_]*)|\[(\d+)]|\[("(?:[^"\\]|\\.)*")]""")
    fun child(path: String, key: String) =
        if (simple.matches(key)) "$path.$key" else "$path[${JsonPrimitive(key)}]"

    fun read(root: JsonElement?, path: String): JsonElement? {
        require(path.startsWith("$")) { "Path harus dimulai dengan $" }
        var node = root
        var offset = 1
        while (offset < path.length) {
            val match = step.matchAt(path, offset) ?: error("Path JSON tidak valid")
            val (_, key, index, quoted) = match.groupValues
            node = when {
                index.isNotEmpty() -> (node as? JsonArray)?.getOrNull(index.toInt())
                quoted.isNotEmpty() -> (node as? JsonObject)?.get(Json.parseToJsonElement(quoted).jsonPrimitive.content)
                else -> (node as? JsonObject)?.get(key)
            }
            offset = match.range.last + 1
        }
        return node
    }

    fun value(root: JsonElement?, path: String): String = when (val node = read(root, path)) {
        null, JsonNull -> error("Field JSON tidak tersedia")
        is JsonPrimitive -> node.content
        else -> node.toString()
    }
}

class Variables(private val input: Incoming, private val command: String, private val response: JsonElement? = null) {
    private val args = input.text.trim().let {
        if (it.startsWith(command, true)) it.drop(command.length).trim() else it
    }
    private val tokens = Regex("""\{\{(.*?)\}\}""")
    fun render(template: String): String = tokens.replace(template) { token ->
        val key = token.groupValues[1].trim()
        when (key) {
            "message" -> input.text
            "args" -> args
            "command" -> command
            "sender" -> input.sender
            "phone" -> input.phone
            "timestamp" -> input.timestamp.toString()
            "package" -> input.pkg
            "group" -> input.group
            "response" -> Paths.value(response, "$")
            else -> when {
                key.startsWith("args.") -> args.split(Regex("\\s+")).getOrNull(key.drop(5).toInt()) ?: ""
                key.startsWith("response.") || key.startsWith("response[") -> Paths.value(response, "$" + key.drop(8))
                else -> error("Variabel tidak dikenal")
            }
        }
    }
    fun json(node: JsonElement): JsonElement = when (node) {
        is JsonObject -> JsonObject(node.mapValues { json(it.value) })
        is JsonArray -> JsonArray(node.map { json(it) })
        is JsonPrimitive -> if (node.isString) JsonPrimitive(render(node.content)) else node
    }
}
