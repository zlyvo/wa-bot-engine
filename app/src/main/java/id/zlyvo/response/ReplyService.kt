package id.zlyvo.response

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first

class ReplyService : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val incoming = Channel<StatusBarNotification>(64)
    private val dao by lazy { ReplyDatabase.open(this) }

    override fun onCreate() {
        super.onCreate()
        // One consumer serializes the cooldown check and the reply.
        scope.launch {
            for (item in incoming) {
                try {
                    handle(item)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    // Ignore malformed or withdrawn notifications without logging chat data.
                }
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != PERSONAL && sbn.packageName != BUSINESS) return
        if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        incoming.trySend(sbn)
    }

    private suspend fun handle(sbn: StatusBarNotification) {
        val config = options.first()
        if (!config.active) return
        val n = sbn.notification
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) ?: return
        val message = style.messages.lastOrNull() ?: return
        // Android represents an outgoing message with a null sender.
        val sender = message.person ?: return
        if (sender == style.user || (sender.key != null && sender.key == style.user.key)) return
        val text = message.text?.toString()?.takeIf { it.isNotBlank() } ?: return
        val now = System.currentTimeMillis()
        if (message.timestamp !in (now - 120_000)..(now + 30_000)) return
        val action = n.actions.orEmpty().firstOrNull { action ->
            action.actionIntent?.creatorPackage == sbn.packageName &&
                action.remoteInputs?.any { it.allowFreeFormInput } == true &&
                (Build.VERSION.SDK_INT < 28 || action.semanticAction == Notification.Action.SEMANTIC_ACTION_NONE ||
                    action.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY)
        } ?: return
        val input = action.remoteInputs.first { it.allowFreeFormInput }
        val chatId = n.shortcutId?.takeIf { it.isNotBlank() }
            ?: style.conversationTitle?.toString()?.takeIf { it.isNotBlank() }
            ?: sbn.tag ?: n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: sbn.key
        val chat = digest(sbn.packageName, sbn.user.toString(), chatId)
        val key = digest(chat, message.timestamp.toString(), sender.name.toString(), text)
        val rule = matchRule(text, dao.rules().first()) ?: return
        if (!mayReply(config, dao.seen(key), dao.lastSent(chat), now)) return

        val data = Intent()
        val results = Bundle().apply { putCharSequence(input.resultKey, rule.reply) }
        RemoteInput.addResultsToIntent(arrayOf(input), data, results)
        val sent = try {
            action.actionIntent.send(this, 0, data)
            true
        } catch (_: android.app.PendingIntent.CanceledException) {
            false
        } catch (_: SecurityException) {
            false
        }
        dao.record(History(key, chat, sbn.packageName == BUSINESS, rule.keyword, now, sent))
        dao.prune(now - 7L * 86_400_000)
    }

    override fun onDestroy() {
        incoming.close()
        scope.cancel()
        super.onDestroy()
    }
}
