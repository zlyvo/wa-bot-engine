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
                                if (!dao.acceptIncoming(Event(item.key, now, "INCOMING"))) continue
                                if (!queue.submit(item.memoryId ?: item.chat, item)) log("QUEUE_FULL")
                            }
                            val time = System.currentTimeMillis()
                            dao.expireGuards(time - 86_400_000L, time - 150_000L)
                            val before = time - config.days * 86_400_000L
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
        val saved by lazy { isSavedContact(item.input) }
        val matches = rules.filter { it.accepts(item.input) { saved } }
        val chat = if (matches.any { it.api.isNotEmpty() }) vault.settings.first() else null
        val rule = matches.firstOrNull { it.api.isEmpty() || it.api in chat?.names().orEmpty() } ?: return
        val draft = chat.takeIf { rule.api.isNotEmpty() }
        val now = System.currentTimeMillis()
        if (!isFresh(item.input.timestamp, now)) return log("EXPIRED", rule)
        val sender = item.sender ?: return log("NO_REPLY",rule)
        val settings = if (rule.cooldown == 0) config else config.copy(seconds = rule.cooldown)
        if (!mayReply(settings, dao.seen(item.key), dao.lastSent(item.chat), now) || !permit(now))
            return log("LIMIT", rule)
        log("MATCH", rule)
        dao.record(History(item.key, item.chat, item.input.pkg == BUSINESS, rule.keyword, now, false))
        suspend fun dispatch(text: String): Boolean {
            currentCoroutineContext().ensureActive()
            if (!Live.connected.value || options.first() != config ||
                (draft != null && vault.settings.first() != draft) || dao.rules().first().none { it == rule }) {
                log("CANCELLED", rule)
                return false
            }
            currentCoroutineContext().ensureActive()
            val message = formatReply(text, watermark.first(), ai = draft != null)
            currentCoroutineContext().ensureActive()
            val result = sender.send(message)
            log(result.name, rule, System.currentTimeMillis() - now)
            if (result == Dispatch.DISPATCHED) dao.markSent(item.key)
            return result == Dispatch.DISPATCHED
        }
        if (draft == null) {
            dispatch(rule.reply)
            return
        }
        if (options.first() != config || !Live.connected.value || vault.settings.first() != draft ||
            dao.rules().first().none { it == rule }) return log("CANCELLED", rule)
        val prompt = rule.prompt(item.input.text)
        val memoryId = item.memoryId?.takeIf { config.memory }?.let { digest("AI", it) }
        if (config.memory && memoryId == null) log("MEMORY_NO_ID", rule)
        val previous = memoryId?.let { vault.recall(it) }.orEmpty()
        currentCoroutineContext().ensureActive()
        val text = draft.firstReply({ index, error ->
            val reason = if (error is ApiFailure) "HTTP " + error.status else "FAILED"
            log("API #${index + 1} $reason", rule)
        }) { profile ->
            currentCoroutineContext().ensureActive()
            if (!isFresh(item.input.timestamp, System.currentTimeMillis()) ||
                !Live.connected.value || options.first() != config || vault.settings.first() != draft ||
                dao.rules().first().none { it == rule }) return log("CANCELLED", rule)
            log("FETCHING_API", rule)
            if (draft.available.size == 1) http.fetch(profile, prompt, previous)
            else withTimeoutOrNull(30_000L) { http.fetch(profile, prompt, previous) }
                ?: throw java.io.IOException("Timeout")
        } ?: return log("API_ERROR", rule, System.currentTimeMillis() - now)
        if (!isFresh(item.input.timestamp, System.currentTimeMillis())) return log("EXPIRED", rule)
        log("API_OK", rule, System.currentTimeMillis() - now)
        if (dispatch(text) && memoryId != null && options.first().memory) {
            vault.remember(memoryId, Turn(limitedText(prompt, 2048), limitedText(text, 2048), System.currentTimeMillis()), draft)
        }
    }

    override fun onDestroy() {
        Live.connected.value = false
        incoming = null
        scope.cancel()
        super.onDestroy()
    }
}
