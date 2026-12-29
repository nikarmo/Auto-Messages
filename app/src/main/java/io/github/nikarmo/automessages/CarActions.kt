package io.github.nikarmo.automessages

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.RemoteInput
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Receives replies and "read" from the copies of messages shown in the car. */
class CarActions : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.data?.schemeSpecificPart ?: return
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(TEXT)?.toString().orEmpty()
        val reply = intent.action == REPLY
        val done = goAsync()
        Forwarder.wake(context)
        MainScope().launch {
            try {
                // The app may have just been started for this, before Android connects the service.
                val forwarder = withTimeoutOrNull(WAIT_MS) { Forwarder.running.filterNotNull().first() }
                when {
                    !reply -> forwarder?.read(key) ?: CarNotifier(context).cancel(key)
                    forwarder != null -> forwarder.reply(key, text)
                    else -> CarNotifier(context).replyFailed(key, null, noReplies = false)
                }
            } finally {
                done.finish()
            }
        }
    }

    companion object {
        const val TEXT = "text"
        private const val REPLY = "reply"
        private const val READ = "read"
        private const val WAIT_MS = 6000L

        fun reply(context: Context, key: String) = intent(context, REPLY, key)

        fun read(context: Context, key: String) = intent(context, READ, key)

        // The key is in the data and not in the extras, so that every conversation has its own PendingIntent.
        private fun intent(context: Context, action: String, key: String) =
            Intent(context, CarActions::class.java).setAction(action).setData(Uri.fromParts("message", key, null))
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
    }
}
