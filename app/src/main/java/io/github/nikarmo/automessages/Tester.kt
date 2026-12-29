package io.github.nikarmo.automessages

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationCompat.Action
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput

/**
 * A messenger of our own for trying everything out: its message takes the same way to the car as any other,
 * and a reply to it is answered by repeating its text.
 */
class Tester : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(TEXT) ?: return
        post(context, context.getString(R.string.test_answer, text))
    }

    companion object {
        const val TAG = "test"
        private const val CHANNEL = "test"
        private const val ID = 2
        private const val TEXT = "text"

        fun send(context: Context) = post(context, context.getString(R.string.test_message))

        @SuppressLint("MissingPermission") // posting is a no-op without the permission
        private fun post(context: Context, text: String) {
            val manager = NotificationManagerCompat.from(context)
            // Quiet: only its copy should be noticed.
            manager.createNotificationChannel(
                NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                    .setName(context.getString(R.string.channel_test)).build(),
            )
            val reply = Action.Builder(
                R.drawable.ic_message, context.getString(R.string.reply),
                PendingIntent.getBroadcast(
                    context, 0, Intent(context, Tester::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                ),
            ).setSemanticAction(Action.SEMANTIC_ACTION_REPLY).setShowsUserInterface(false).addRemoteInput(RemoteInput.Builder(TEXT).build())
            val sender = Person.Builder().setName(context.getString(R.string.test_sender)).build()
            val style = NotificationCompat.MessagingStyle(Person.Builder().setName(context.getString(R.string.me)).build())
                .addMessage(text, System.currentTimeMillis(), sender)
            manager.notify(
                TAG, ID,
                NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_message).setStyle(style)
                    .addAction(reply.build()).setAutoCancel(true).build(),
            )
        }
    }
}
