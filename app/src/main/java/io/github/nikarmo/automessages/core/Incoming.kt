package io.github.nikarmo.automessages.core

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.drawable.Icon
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationCompat.MessagingStyle
import androidx.core.app.Person
import io.github.nikarmo.automessages.R

/** One message, as it is shown and read aloud in the car. */
data class Message(val sender: String, val text: String, val time: Long)

/** What a messenger's notification says, whichever way the messenger wrote it. */
class Incoming(
    val key: String,
    val pkg: String,
    /** The person or the group. */
    val name: String,
    val group: Boolean,
    /** Oldest first, only those after the user's own last message. */
    val messages: List<Message>,
    /** Written with [MessagingStyle], so messages carry their own time and the user's replies are marked. */
    val styled: Boolean,
    /** Sends the text of a reply through the messenger; null when it can only be done on its own screen. */
    val reply: NotificationCompat.Action?,
    val read: PendingIntent?,
    val open: PendingIntent?,
    /** Who wrote last. A group's own picture is here only when the messenger does not say what that person looks like. */
    val avatar: Icon?,
    /** Pictures of the people in the conversation by their names, as far as the messenger gives them. */
    val faces: Map<String, Icon>,
    val smallIcon: Icon?,
    val color: Int,
) {
    fun with(messages: List<Message>) =
        Incoming(key, pkg, name, group, messages, styled, reply, read, open, avatar, faces, smallIcon, color)

    companion object {
        /** Null when there is nothing to read out. */
        fun of(context: Context, sbn: StatusBarNotification): Incoming? {
            val n = sbn.notification
            val extras = n.extras
            val title = extras.text(Notification.EXTRA_TITLE)
            val style = runCatching { MessagingStyle.extractMessagingStyleFromNotification(n) }.getOrNull()
                ?.takeIf { it.messages.isNotEmpty() }

            val messages: List<Message>
            val name: String
            val group: Boolean
            val faces = mutableMapOf<String, Icon>()
            if (style != null) {
                val attachment = context.getString(R.string.attachment)
                val unanswered = style.messages.drop(style.messages.indexOfLast { it.isFrom(style.user) } + 1)
                messages = unanswered.map {
                    Message(it.person?.name?.toString().orEmpty(), it.text?.toString()?.trim().orEmpty().ifEmpty { attachment }, it.timestamp)
                }
                group = style.isGroupConversation || messages.distinctBy { it.sender }.size > 1
                val called = style.conversationTitle?.toString().orEmpty()
                name = (if (group) called else messages.lastOrNull()?.sender.orEmpty().ifEmpty { called }).ifEmpty { title }
                unanswered.mapNotNull { it.person }.forEach { person ->
                    val icon = runCatching { person.icon?.toIcon(context) }.getOrNull()
                    if (icon != null) faces[person.name?.toString().orEmpty()] = icon
                }
            } else {
                val text = extras.text(Notification.EXTRA_BIG_TEXT).ifEmpty { extras.text(Notification.EXTRA_TEXT) }
                if (title.isEmpty() && text.isEmpty()) return null
                messages = listOf(Message(title, text.ifEmpty { title }, n.`when`.takeIf { it > 0 } ?: sbn.postTime))
                group = false
                name = title
            }

            val actions = (0 until NotificationCompat.getActionCount(n)).mapNotNull { NotificationCompat.getAction(n, it) } +
                NotificationCompat.getInvisibleActions(n) + NotificationCompat.WearableExtender(n).actions
            val replies = actions.filter { it.takesText() }
            return Incoming(
                key = sbn.key,
                pkg = sbn.packageName,
                name = name,
                group = group,
                messages = messages,
                styled = style != null,
                reply = replies.firstOrNull { it.semanticAction == NotificationCompat.Action.SEMANTIC_ACTION_REPLY } ?: replies.firstOrNull(),
                read = actions.firstOrNull { it.semanticAction == NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ }
                    ?.actionIntent?.takeUnless { it.isActivity },
                open = n.contentIntent,
                avatar = messages.lastOrNull()?.let { faces[it.sender] } ?: n.getLargeIcon(),
                faces = faces,
                smallIcon = n.smallIcon,
                color = n.color,
            )
        }

        private fun android.os.Bundle.text(key: String) = getCharSequence(key)?.toString()?.trim().orEmpty()

        /** The user's own messages have no sender, or the same one as the whole conversation. */
        private fun MessagingStyle.Message.isFrom(user: Person): Boolean {
            val from = person ?: return true
            if (from.key != null && user.key != null) return from.key == user.key
            return from.name != null && from.name?.toString() == user.name?.toString()
        }

        /** False also when the text would be lost: on an immutable intent, or one that opens a screen. */
        private fun NotificationCompat.Action.takesText(): Boolean {
            val intent = actionIntent ?: return false
            return remoteInputs.orEmpty().any { it.allowFreeFormInput } && !intent.isActivity && !intent.isImmutable
        }
    }
}
