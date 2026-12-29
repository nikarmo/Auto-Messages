package io.github.nikarmo.automessages

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.graphics.drawable.Icon
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationCompat.Action
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.IconCompat
import io.github.nikarmo.automessages.core.Incoming
import io.github.nikarmo.automessages.core.Message
import io.github.nikarmo.automessages.data.Apps

/**
 * Posts copies of messages that Android Auto shows and reads aloud. It takes them only as a [NotificationCompat.MessagingStyle]
 * with a reply and a "mark as read" action: https://developer.android.com/training/cars/communication/notification-messaging
 */
class CarNotifier(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    init {
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(context.getString(R.string.channel_messages)).build(),
        )
    }

    fun post(incoming: Incoming, unread: List<Message>) {
        val app = if (incoming.pkg == context.packageName) context.getString(R.string.app_name) else Apps.name(context, incoming.pkg)
        // Android Auto signs every message with our icon, so the messenger is named next to the sender.
        val name = if (incoming.name.isEmpty() || incoming.name == app) app else "${incoming.name} · $app"
        show(incoming.key, name, incoming.group, unread, incoming)
    }

    /** Says that somebody wrote, without what. */
    fun hidden(unread: List<Message>): List<Message> {
        val text = if (unread.size == 1) context.getString(R.string.hidden_one) else context.getString(R.string.hidden_more, unread.size)
        return listOf(unread.last().copy(text = text))
    }

    /** Announced like a message, so that nobody drives on thinking that the reply went out. */
    fun replyFailed(key: String, incoming: Incoming?, noReplies: Boolean) {
        val app = incoming?.let { Apps.name(context, it.pkg) }
        val text = when {
            app == null -> context.getString(R.string.reply_failed_unknown)
            noReplies -> context.getString(R.string.reply_impossible, app)
            else -> context.getString(R.string.reply_failed, app)
        }
        val name = context.getString(R.string.app_name)
        show(key, name, false, listOf(Message(name, text, System.currentTimeMillis())), null)
    }

    @SuppressLint("MissingPermission") // posting is a no-op without the permission
    private fun show(key: String, name: String, group: Boolean, messages: List<Message>, from: Incoming?) {
        fun picture(avatar: Icon?) = from?.let { IconCompat.createWithBitmap(Pictures.of(context, it.pkg, avatar)) }
        val picture = picture(from?.avatar)
        // Only of those who are read out: a busy group may list many more.
        val faces = if (group) messages.map { it.sender }.distinct().associateWith { name -> from?.faces?.get(name)?.let(::picture) } else emptyMap()
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName(context.getString(R.string.me)).build())
            .setGroupConversation(group)
        if (group) style.conversationTitle = name
        messages.forEach { message ->
            val sender = Person.Builder().setKey(message.sender).setName(if (group) message.sender.ifEmpty { name } else name)
            sender.setIcon(if (group) faces[message.sender] else picture)
            style.addMessage(message.text, message.time, sender.build())
        }

        val code = key.hashCode()
        val update = PendingIntent.FLAG_UPDATE_CURRENT
        val reply = Action.Builder(
            R.drawable.ic_message, context.getString(R.string.reply),
            // Mutable, because Android Auto puts the text of the reply in it.
            PendingIntent.getBroadcast(context, code, CarActions.reply(context, key), update or PendingIntent.FLAG_MUTABLE),
        ).setSemanticAction(Action.SEMANTIC_ACTION_REPLY).setShowsUserInterface(false)
            .addRemoteInput(RemoteInput.Builder(CarActions.TEXT).setLabel(context.getString(R.string.reply)).build())
        val read = Action.Builder(
            R.drawable.ic_message, context.getString(R.string.mark_read),
            PendingIntent.getBroadcast(context, code, CarActions.read(context, key), update or PendingIntent.FLAG_IMMUTABLE),
        ).setSemanticAction(Action.SEMANTIC_ACTION_MARK_AS_READ).setShowsUserInterface(false)

        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(reply.build())
            .addInvisibleAction(read.build())
        val small = from?.let { Pictures.small(context, it) }
        if (small != null) builder.setSmallIcon(IconCompat.createWithBitmap(small)) else builder.setSmallIcon(R.drawable.ic_message)
        if (from != null) builder.setLargeIcon(picture?.toIcon(context)).setColor(from.color).setContentIntent(from.open)
        manager.notify(key, ID, builder.build())
    }

    fun isShown(key: String) = manager.activeNotifications.any { it.id == ID && it.tag == key }

    fun cancel(key: String) = manager.cancel(key, ID)

    fun cancelAll() = manager.activeNotifications.filter { it.id == ID }.forEach { manager.cancel(it.tag, ID) }

    companion object {
        const val CHANNEL = "messages"
        const val ID = 1
    }
}
