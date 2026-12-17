package id.zlyvo.response

const val PERSONAL = "com.whatsapp"
const val BUSINESS = "com.whatsapp.w4b"


fun mayReply(options: Options, seen: Boolean, last: Long?, now: Long): Boolean =
    options.active && !seen && (last == null || now - last >= options.seconds * 1000L)

fun digest(vararg fields: String): String {
    val bytes = fields.joinToString("") { "${it.length}:$it" }.toByteArray()
    return java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it) }
}
enum class Trigger(val label: String) {
    EXACT_MATCH("Persis"), STARTS_WITH("Awalan"), ENDS_WITH("Akhiran"),
    CONTAINS("Mengandung"), REGEX("Regex"), ALL_MESSAGES("Semua pesan")
}

val Rule.mode get() = if (trigger.isEmpty()) {
    if (exact) Trigger.EXACT_MATCH else Trigger.CONTAINS
} else Trigger.valueOf(trigger)

data class Incoming(
    val text: String,
    val sender: String = "",
    val group: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val pkg: String = PERSONAL,
    val phone: String = "",
    val isGroup: Boolean = group.isNotEmpty()
)

enum class Audience { EVERYONE, CONTACTS, EXCEPT, ONLY }

val Rule.audience get() = when {
    savedContacts -> Audience.CONTACTS
    allow.isNotBlank() -> Audience.ONLY
    deny.isNotBlank() -> Audience.EXCEPT
    else -> Audience.EVERYONE
}

fun String.phoneDigits(): String? {
    val raw = trim()
    return raw.filter(Char::isDigit).takeIf { it.length >= 5 && raw.all { c -> c.isDigit() || c in "+ ()-." } }
}

fun Rule.accepts(input: Incoming, inContacts: () -> Boolean = { false }): Boolean {
    if (!enabled || api != approvedFor || (api.isEmpty() && reply.isBlank())) return false
    if (input.isGroup && !groups || !input.isGroup && !personal) return false
    fun listed(list: String) = list.split(',', '\n').any {
        val value = it.trim()
        value.isNotEmpty() && (input.sender.trim().equals(value, true) || input.phone == value ||
            value.phoneDigits()?.let { it == (input.phone.ifBlank { input.sender }).phoneDigits() } == true)
    }
    if ((deny.isNotBlank() || allow.isNotBlank() || savedContacts) &&
        input.sender.isBlank() && input.phone.isBlank()) return false
    if (listed(deny) || allow.isNotBlank() && !listed(allow)) return false
    val text = input.text.trim()
    val key = keyword.trim()
    if (text.isEmpty() || key.isEmpty() && mode != Trigger.ALL_MESSAGES) return false
    val matches = when (mode) {
        Trigger.EXACT_MATCH -> text.equals(key, !sensitive)
        Trigger.STARTS_WITH -> text.startsWith(key, !sensitive)
        Trigger.ENDS_WITH -> text.endsWith(key, !sensitive)
        Trigger.CONTAINS -> text.contains(key, !sensitive)
        Trigger.REGEX -> com.google.re2j.Pattern.compile(if (sensitive) key else "(?i)$key").matcher(text).find()
        Trigger.ALL_MESSAGES -> true
    }
    return matches && (!savedContacts || inContacts())
}

fun selectRule(input: Incoming, rules: List<Rule>): Rule? =
    rules.sortedByDescending { it.priority }.firstOrNull { it.accepts(input) }

fun matchRule(text: String, rules: List<Rule>) = selectRule(Incoming(text), rules)

fun isFresh(stamp: Long, now: Long) = stamp in (now - 120_000)..(now + 30_000)

fun Rule.prompt(text: String): String {
    val message = text.trim()
    return if (mode == Trigger.STARTS_WITH) message.drop(keyword.trim().length).trim().ifEmpty { message }
    else message
}

fun limitedText(value: String, limit: Int = 4096): String =
    if (value.length <= limit) value else value.take(limit - 1).trimEnd { it.isHighSurrogate() } + "…"

@kotlinx.serialization.Serializable
data class Turn(val prompt: String, val answer: String, val time: Long)

typealias Conversations = Map<String, List<Turn>>

fun Conversations.recent(now: Long): Conversations =
    mapValues { (_, turns) -> turns.filter { it.time in (now - 86_400_000L)..now }.takeLast(6) }
        .filterValues { it.isNotEmpty() }

fun Conversations.append(id: String, turn: Turn): Conversations =
    (recent(turn.time) - id).entries.toList().takeLast(39).associate { it.toPair() } +
        (id to (get(id).orEmpty().filter { it.time in (turn.time - 86_400_000L)..turn.time } + turn).takeLast(6))
