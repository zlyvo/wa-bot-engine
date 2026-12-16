package id.zlyvo.response

import kotlinx.coroutines.*

fun validate(p: Profile, sample: Incoming, command: String): Boolean = runCatching {
    require(p.name.isNotBlank() && p.actions.any { !it.before })
    val vars = Variables(sample, command)
    RequestFactory.create(Draft(p, "validation"), vars)
    p.actions.forEach {
        require(it.value.isNotBlank() && it.delayMs in 0..60000 && it.maxMb in 1..64)
        if (it.before) require(it.kind == Kind.TEXT && it.source in listOf(Source.STATIC_TEXT, Source.TEMPLATE))
        if (it.kind == Kind.TEXT) require(it.source !in listOf(Source.BASE64, Source.RAW_BINARY))
        else require(it.source in listOf(Source.JSON_PATH, Source.PLAIN_TEXT, Source.BASE64, Source.RAW_BINARY))
        if (it.source == Source.JSON_PATH || it.source == Source.BASE64) Paths.read(null, it.value)
        if (it.source == Source.TEMPLATE && it.before) vars.render(it.value)
    }
}.isSuccess

suspend fun runActions(
    actions: List<Action>, input: Incoming, command: String, result: Fetch?,
    dispatch: suspend (String) -> Boolean, onError: suspend () -> Unit,
    stage: suspend (Action, String, Fetch, Variables) -> Unit
): Boolean {
    val vars = Variables(input, command, result?.tree)
    for (a in actions.filter { it.before == (result == null) }) {
        delay(a.delayMs)
        val ok = try {
            val content = when (a.source) {
                Source.STATIC_TEXT -> a.value
                Source.PLAIN_TEXT -> requireNotNull(result).raw
                Source.BASE64, Source.JSON_PATH -> Paths.value(result?.tree, a.value)
                Source.TEMPLATE -> vars.render(a.value)
                Source.RAW_BINARY -> ""
            }
            if (a.kind == Kind.TEXT) {
                require(content.isNotBlank() && content.length <= 4096)
                dispatch(content)
            } else {
                stage(a, content, requireNotNull(result), vars)
                true
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { onError(); false }
        if (!ok && !a.continueOnError) return false
    }
    return true
}
