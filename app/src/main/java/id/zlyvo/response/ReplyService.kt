package id.zlyvo.response

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import java.util.UUID

object Live {
    val connected = MutableStateFlow(false)
    val queued = MutableStateFlow(0)
}

// FIFO lanes keep the same chat on one worker without retaining a map of contacts.
class ChatQueue<T>(scope: CoroutineScope, limit: Int, process: suspend (T) -> Unit) {
    private val lanes = List(limit) {
        Channel<T>(64).also { lane ->
            scope.launch {
                for (item in lane) {
                    try { process(item) } finally { Live.queued.update { (it - 1).coerceAtLeast(0) } }
                }
            }
        }
    }

    fun submit(chat: String, item: T): Boolean {
        Live.queued.update { it + 1 }
        val ok = lanes[Math.floorMod(chat.hashCode(), lanes.size)].trySend(item).isSuccess
        if (!ok) Live.queued.update { (it - 1).coerceAtLeast(0) }
        return ok
    }
}

@AndroidEntryPoint
class ReplyService : NotificationListenerService() {
    @Inject lateinit var dao: ReplyDao
    @Inject lateinit var vault: Vault
    @Inject lateinit var media: MediaQueue
    @Inject lateinit var http: HttpEngine
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val parser by lazy { NotificationAdapter(this) }
    @Volatile private var incoming: Channel<StatusBarNotification>? = null

    override fun onListenerConnected() { Live.connected.value = true }
    override fun onListenerDisconnected() {
        Live.connected.value = false
        runCatching { requestRebind(ComponentName(this, ReplyService::class.java)) }
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            combine(options, Live.connected) { settings, connected ->
                settings.takeIf { it.active && connected }
            }.distinctUntilChanged().collectLatest { config ->
                Live.queued.value = 0
                if (config == null) return@collectLatest
                coroutineScope {
                    val queue = ChatQueue<Envelope>(this, config.parallel) { item ->
                        try { handle(item, config) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { runCatching { log("FAILED") } }
                    }
                    val channel = Channel<StatusBarNotification>(64)
                    incoming = channel
                    try {
                        for (sbn in channel) {
                            if (sbn.packageName == PERSONAL && !config.regular ||
                                sbn.packageName == BUSINESS && !config.business) continue
                            val batch = runCatching { parser.parse(sbn) }.getOrDefault(emptyList())
                            for (item in batch) {
                                val now = System.currentTimeMillis()
                                if (!isFresh(item.input.timestamp, now)) continue
                                if (dao.add(Event(item.key, now, "INCOMING")) == -1L) continue
                                if (!queue.submit(item.chat, item)) log("QUEUE_FULL")
                            }
                            val before = System.currentTimeMillis() - config.days * 86_400_000L
                            dao.clean(before)
                            dao.prune(before)
                        }
                    } finally {
                        incoming = null
                        channel.cancel()
                    }
                }
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == PERSONAL || sbn.packageName == BUSINESS) incoming?.trySend(sbn)
    }

    private suspend fun log(status: String, rule: Rule? = null, duration: Long = 0) {
        dao.add(Event(UUID.randomUUID().toString(), System.currentTimeMillis(), status,
            rule?.let { it.name.ifBlank { it.keyword } }.orEmpty(), rule?.api.orEmpty(), duration))
    }

    private val calls = ArrayDeque<Long>()
    @Synchronized private fun permit(now: Long): Boolean {
        while (calls.isNotEmpty() && now - calls.first() >= 60_000) calls.removeFirst()
        if (calls.size >= 30) return false
        calls.addLast(now)
        return true
    }

    private suspend fun handle(item: Envelope, config: Options) {
        val rules = dao.rules().first()
        val rule = rules.firstOrNull { it.accepts(item.input) &&
            (it.api.isBlank() || vault.read(it.api)?.profile?.let { p -> p.enabled && p.catalogBound } == true) } ?: return
        val draft = if (rule.api.isBlank()) null else vault.read(rule.api)?.takeIf { it.profile.enabled } ?: return
        val now = System.currentTimeMillis()
        if (!isFresh(item.input.timestamp, now)) return log("EXPIRED", rule)
        val sender = item.sender
        if (sender == null && draft?.profile?.actions?.any { it.kind != Kind.TEXT } != true) return log("NO_REPLY",rule)
        val settings = if (rule.cooldown == 0) config else config.copy(seconds = rule.cooldown)
        if (!mayReply(settings, dao.seen(item.key), dao.lastSent(item.chat), now) || !permit(now))
            return log("LIMIT", rule)
        log("MATCH", rule)
        dao.record(History(item.key, item.chat, item.input.pkg == BUSINESS, rule.keyword, now, false))
        suspend fun dispatch(text: String): Boolean {
            currentCoroutineContext().ensureActive()
            if (!Live.connected.value || !options.first().active ||
                (draft != null && vault.read(rule.api) != draft) || dao.rules().first().none { it == rule }) {
                log("CANCELLED", rule)
                return false
            }
            currentCoroutineContext().ensureActive()
            val result = sender?.send(text) ?: Dispatch.NO_REPLY
            log(result.name, rule, System.currentTimeMillis() - now)
            if (result == Dispatch.DISPATCHED) dao.markSent(item.key)
            return result == Dispatch.DISPATCHED
        }
        if (draft == null) {
            dispatch(rule.reply)
            return
        }
        val p = draft.profile
        val command = rule.keyword
        suspend fun errorReply() {
            if (p.error.isNotBlank()) dispatch(p.error)
        }
        suspend fun actions(result: Fetch?) =
            runActions(p.actions, item.input, command, result, ::dispatch, {
                log("MAPPING_ERROR", rule)
                errorReply()
            }) { action, value, fetch, vars ->
                log("DOWNLOADING_MEDIA", rule)
                media.stage(action, value, fetch, item.input, vars, p.timeout) { file ->
                    currentCoroutineContext().ensureActive()
                    val settingsNow = options.first()
                    if (!settingsNow.active || !Live.connected.value || vault.read(p.id) != draft ||
                        dao.rules().first().none { it == rule }) {
                        file.file.delete()
                        log("CANCELLED",rule)
                        return@stage true
                    }
                    currentCoroutineContext().ensureActive()
                    val state = if (settingsNow.directMedia)
                        item.attachment?.send(file) ?: Dispatch.NO_REPLY else Dispatch.NO_REPLY
                    when {
                        state == Dispatch.DISPATCHED -> {
                            dao.markSent(item.key)
                            log("DISPATCHED",rule,System.currentTimeMillis()-now)
                            true
                        }
                        state == Dispatch.NO_REPLY && settingsNow.directMedia && settingsNow.linkFallback &&
                            sender != null && action.source in listOf(Source.JSON_PATH,Source.PLAIN_TEXT) &&
                            value.startsWith("https://") && value.length <= 3072 -> {
                            val sent = dispatch(listOf(file.caption,value).filter { it.isNotBlank() }.joinToString("\n"))
                            if (sent) {
                                file.file.delete()
                                log("LINK_DISPATCHED",rule)
                            } else log("READY_TO_SHARE",rule)
                            sent
                        }
                        else -> {
                            if (settingsNow.directMedia) log(if (state == Dispatch.NO_REPLY) "MEDIA_UNSUPPORTED" else state.name,rule)
                            log("READY_TO_SHARE",rule)
                            false
                        }
                    }
                }
            }
        if (!actions(null)) return
        if (!options.first().active || vault.read(p.id) != draft ||
            dao.rules().first().none { it == rule }) return log("CANCELLED", rule)
        log("FETCHING_API", rule)
        val result = try {
            http.fetch(draft, Variables(item.input, command))
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
        if (result != null) log("HTTP " + result.code, rule, result.ms)
        if (result?.ok == true) try { actions(result) } finally { result.binary?.delete() }
        else {
            log("API_ERROR", rule, System.currentTimeMillis() - now)
            errorReply()
        }
    }

    override fun onDestroy() {
        Live.connected.value = false
        incoming = null
        scope.cancel()
        super.onDestroy()
    }
}
