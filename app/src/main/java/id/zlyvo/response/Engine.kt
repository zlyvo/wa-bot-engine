package id.zlyvo.response

const val PERSONAL = "com.whatsapp"
const val BUSINESS = "com.whatsapp.w4b"

fun matchRule(text: String, rules: List<Rule>): Rule? {
    val message = text.trim()
    return rules.firstOrNull {
        it.enabled && it.keyword.isNotBlank() && it.reply.isNotBlank() &&
            if (it.exact) message.equals(it.keyword.trim(), ignoreCase = true)
            else message.contains(it.keyword.trim(), ignoreCase = true)
    }
}

fun mayReply(options: Options, seen: Boolean, last: Long?, now: Long): Boolean =
    options.active && !seen && (last == null || now - last >= options.seconds * 1000L)

fun digest(vararg fields: String): String {
    val bytes = fields.joinToString("") { "${it.length}:$it" }.toByteArray()
    return java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it) }
}
