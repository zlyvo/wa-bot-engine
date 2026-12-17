package id.zlyvo.response

// New selections use one row per phone number. Old rules contain comma-separated
// names or numbers. Keep those values usable until the user removes them.
fun contactEntries(raw: String): List<String> = raw.lineSequence()
    .flatMap { if ('\t' in it) sequenceOf(it) else it.splitToSequence(',') }
    .map { it.trim() }.filter { it.isNotEmpty() }.distinct().toList()

fun contactRow(name: String, number: String, normalized: String?): String {
    val display = name.replace(Regex("[\\r\\n\\t]+"), " ").trim()
    val digits = requireNotNull(number.phoneDigits())
    val canonical = normalized?.phoneDigits() ?: digits
    return listOf(display.ifBlank { number.trim() }, number.trim(), canonical).joinToString("\t")
}

fun matchesContact(entry: String, input: Incoming): Boolean {
    val fields = entry.split('\t')
    val number = (input.phone.ifBlank { input.sender }).phoneDigits()
    if (fields.size == 3) {
        if (number != null) return number == fields[1].phoneDigits() || number == fields[2]
        return input.sender.trim().equals(fields.first(), ignoreCase = true)
    }
    return input.sender.trim().equals(entry, true) || input.phone == entry ||
        number != null && number == entry.phoneDigits()
}
