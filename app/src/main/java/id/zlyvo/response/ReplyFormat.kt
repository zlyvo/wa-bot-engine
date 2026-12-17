package id.zlyvo.response

const val DEFAULT_WATERMARK = "Response by WA Bot Engine"

data class Watermark(val enabled: Boolean = true, val text: String = DEFAULT_WATERMARK) {
    val line get() = "> " + text.trim().trimStart('>', ' ').ifBlank { DEFAULT_WATERMARK }
}

private val heading = Regex("""^#{1,6}\s+(.+)$""")
private val link = Regex("""\[([^\]\n]+)]\((https?://[^\s)]+)\)""")
private val boldItalic = Regex("""\*{3}([^*\n]+)\*{3}""")
private val italic = Regex("""(?<![\w*])\*(?!\s)([^*\n]+?)\*(?![\w*])""")
private val strong = Regex("""\*\*([^*\n]+)\*\*|__([^_\n]+)__""")
private val strike = Regex("""~~([^~\n]+)~~""")

private fun inlineText(value: String, ai: Boolean): String {
    // Preserve native single-star bold in user-written local replies.
    val plain = if (ai) italic.replace(value) { "_" + it.groupValues[1] + "_" } else value
    val combined = boldItalic.replace(plain) { "*_" + it.groupValues[1] + "_*" }
    val bold = strong.replace(combined) { "*" + it.groupValues[1].ifEmpty { it.groupValues[2] } + "*" }
    return strike.replace(bold) { "~" + it.groupValues[1] + "~" }
}

private fun markdown(value: String, ai: Boolean): String {
    val fragments = mutableListOf<String>()
    // Hold code and URLs outside the formatting pass.
    val clean = value.replace('\u0000', ' ')
    val token = Regex("""```[\s\S]*?(?:```|\z)|`[^`\n]*`|\[[^\[\]\n]+]\(https?://[^\s)]+\)|https?://[^\s]+""")
    val masked = token.replace(clean) { match ->
        val parts = link.matchEntire(match.value)
        val saved = if (parts == null) match.value else
            inlineText(parts.groupValues[1], ai) + " (" + parts.groupValues[2] + ")"
        fragments.add(saved)
        "\u0000"
    }
    val lines = masked.lineSequence().joinToString("\n") { line ->
        val title = heading.matchEntire(line)
        val content = inlineText(title?.groupValues?.get(1) ?: line, ai)
        if (title == null || (content.startsWith('*') && content.endsWith('*'))) content
        else "*$content*"
    }
    var index = 0
    return buildString {
        lines.forEach { if (it == '\u0000') append(fragments[index++]) else append(it) }
    }
}

fun formatReply(text: String, watermark: Watermark, ai: Boolean): String {
    val formatted = markdown(limitedText(text.trim(), 16_384), ai)
    val footer = if (watermark.enabled) "\n\n" + watermark.line else ""
    val body = if (footer.isEmpty()) formatted else formatted.removeSuffix(footer)
    return limitedText(body, 4096 - footer.length) + footer
}
