package id.zlyvo.response

import kotlinx.coroutines.*

fun validate(d: Draft, sample: Incoming, command: String): String? {
    val p = d.profile
    if (p.name.isBlank()) return "Isi nama profil"
    if (p.actions.none { !it.before }) return "Tambahkan balasan setelah API"
    val vars = Variables(sample, command)
    return try {
        RequestFactory().create(d, vars)
        p.actions.forEach {
            require(it.value.isNotBlank() && it.delayMs in 0..60000)
            if (it.before) require(it.source == Source.STATIC_TEXT || it.source == Source.TEMPLATE)
            if (it.source == Source.JSON_PATH) Paths.read(null, it.value)
            if (it.source == Source.TEMPLATE && it.before) vars.render(it.value)
        }
        null
    } catch (_: Exception) { "Periksa HTTPS, parameter, format body, autentikasi dan tindakan" }
}

suspend fun runActions(
    actions: List<Action>, input: Incoming, command: String, result: Fetch?,
    dispatch: suspend (String) -> Boolean, onError: suspend () -> Unit
): Boolean {
    for (a in actions.filter { it.before == (result == null) }) {
        delay(a.delayMs)
        val text = try {
            when (a.source) {
                Source.STATIC_TEXT -> a.value
                Source.PLAIN_TEXT -> requireNotNull(result).raw
                Source.JSON_PATH -> Paths.value(result?.tree, a.value)
                Source.TEMPLATE -> Variables(input, command, result?.tree).render(a.value)
            }.also { require(it.isNotBlank() && it.length <= 4096) }
        } catch (_: Exception) {
            onError()
            if (a.continueOnError) continue else return false
        }
        if (!dispatch(text) && !a.continueOnError) return false
    }
    return true
}
