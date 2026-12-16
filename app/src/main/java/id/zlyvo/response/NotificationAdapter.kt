package id.zlyvo.response

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat

enum class Dispatch { DISPATCHED, EXPIRED, FAILED, NO_REPLY }
fun interface MessageSender { fun send(text: String): Dispatch }

class RemoteInputTextSender(
    private val context: Context,
    private val pending: PendingIntent,
    private val input: RemoteInput
) : MessageSender {
    override fun send(text: String): Dispatch = try {
        val data = Intent()
        RemoteInput.addResultsToIntent(arrayOf(input), data, Bundle().apply {
            putCharSequence(input.resultKey, text)
        })
        pending.send(context, 0, data)
        Dispatch.DISPATCHED
    } catch (_: PendingIntent.CanceledException) {
        Dispatch.EXPIRED
    } catch (_: SecurityException) {
        Dispatch.FAILED
    }
}

data class Envelope(val chat: String, val input: Incoming, val sender: MessageSender?, val attachment: AttachmentReply? = null) {
    val key get() = digest(chat, input.timestamp.toString(), input.sender, input.text)
}

class NotificationAdapter(private val context: Context) {
    fun parse(sbn: StatusBarNotification): List<Envelope> {
        val n = sbn.notification
        val pkg = sbn.packageName
        if (pkg != PERSONAL && pkg != BUSINESS || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return emptyList()
        val action = n.actions.orEmpty().firstOrNull {
            it.actionIntent?.creatorPackage == pkg &&
                it.remoteInputs?.any { field -> field.allowFreeFormInput } == true &&
                (Build.VERSION.SDK_INT < 28 || it.semanticAction == Notification.Action.SEMANTIC_ACTION_NONE ||
                    it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY)
        }
        val target = action?.let {
            RemoteInputTextSender(context, it.actionIntent, it.remoteInputs.first { field -> field.allowFreeFormInput })
        }
        val reply = action ?: n.actions.orEmpty().firstOrNull {
            Build.VERSION.SDK_INT >= 28 && it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY &&
                it.actionIntent?.creatorPackage == pkg && !it.dataOnlyRemoteInputs.isNullOrEmpty()
        }
        val attachment = reply?.let { AttachmentReply(context,it) }
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val group = style?.conversationTitle?.toString()
            ?: n.extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString().orEmpty()
        val grouped = style?.isGroupConversation == true || group.isNotBlank()
        val id = n.shortcutId ?: group.ifBlank { sbn.tag ?: title.ifBlank { sbn.key } }
        val chat = digest(pkg, sbn.user.toString(), id)
        if (style != null && style.messages.isNotEmpty()) {
            return style.messages.mapNotNull { m ->
                val who = m.person ?: return@mapNotNull null
                if (who == style.user || who.key != null && who.key == style.user.key) return@mapNotNull null
                val body = m.text?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val phone = who.uri?.takeIf { it.startsWith("tel:") }?.removePrefix("tel:").orEmpty()
                Envelope(chat, Incoming(body, who.name?.toString().orEmpty(), group, m.timestamp, pkg, phone, grouped), target, attachment)
            }
        }
        // Legacy notifications lack structured authors. Skip summaries and reply echoes.
        if (title.isBlank() || n.category != Notification.CATEGORY_MESSAGE ||
            n.extras.containsKey(Notification.EXTRA_REMOTE_INPUT_HISTORY) ||
            n.extras.containsKey(Notification.EXTRA_TEXT_LINES)) return emptyList()
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() }
            ?: return emptyList()
        return listOf(Envelope(chat, Incoming(text, title, group, n.`when`, pkg, isGroup = grouped), target, attachment))
    }
}

internal fun acceptsMime(types: Set<String>, mime: String) =
    types.any { it == "*/*" || it.equals(mime,true) || it.equals(mime.substringBefore('/') + "/*",true) }

internal fun attachmentIntent(input: RemoteInput, text: RemoteInput?, item: Attachment, uri: android.net.Uri): Intent {
    val data = Intent()
    if (text != null && text.resultKey != input.resultKey && item.caption.isNotBlank()) {
        RemoteInput.addResultsToIntent(arrayOf(text), data, Bundle().apply {
            putCharSequence(text.resultKey, item.caption)
        })
    }
    RemoteInput.addDataResultToIntent(input, data, mapOf(item.mime to uri))
    return data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

/** Only the reply capability of the originating notification may receive this attachment. */
class AttachmentReply(private val context: Context, private val action: Notification.Action) {
    fun send(item: Attachment): Dispatch {
        val pending = action.actionIntent ?: return Dispatch.NO_REPLY
        if (pending.creatorPackage != item.pkg || pending.creatorUserHandle != android.os.Process.myUserHandle())
            return Dispatch.NO_REPLY
        if (Build.VERSION.SDK_INT >= 31 && pending.isImmutable) return Dispatch.NO_REPLY
        val fields = action.dataOnlyRemoteInputs.orEmpty().toList() + action.remoteInputs.orEmpty().toList()
        val field = fields.firstOrNull { acceptsMime(it.allowedDataTypes.orEmpty(),item.mime) }
            ?: return Dispatch.NO_REPLY
        val app = context.applicationContext
        val uri = androidx.core.content.FileProvider.getUriForFile(app, app.packageName+".files", item.file)
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        val data = attachmentIntent(field,fields.firstOrNull { it.allowFreeFormInput },item,uri)
        return try {
            app.grantUriPermission(item.pkg,uri,flags)
            try {
                pending.send(app,0,data)
                Dispatch.DISPATCHED
            } finally {
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    app.revokeUriPermission(item.pkg,uri,flags)
                },120000L)
            }
        } catch (_: PendingIntent.CanceledException) { Dispatch.EXPIRED }
        catch (_: SecurityException) { Dispatch.FAILED }
    }
}
