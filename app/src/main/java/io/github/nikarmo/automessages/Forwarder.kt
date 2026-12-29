package io.github.nikarmo.automessages

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import io.github.nikarmo.automessages.core.Conversations
import io.github.nikarmo.automessages.core.Conversations.Change
import io.github.nikarmo.automessages.core.Incoming
import io.github.nikarmo.automessages.core.Replies
import io.github.nikarmo.automessages.data.Car
import io.github.nikarmo.automessages.data.Settings
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Listens to the notifications of the chosen apps and passes their messages on to Android Auto during a drive. */
class Forwarder : NotificationListenerService() {
    private val scope = MainScope()
    private val conversations = Conversations()
    private val car by lazy { CarNotifier(this) }

    /** When the drive began; null outside of one. */
    private var since: Long? = null

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            combine(Car.connected, Settings.state) { connected, settings -> connected || settings.withoutCar }
                .distinctUntilChanged().collect { if (it) start() else stop() }
        }
    }

    override fun onDestroy() {
        _running.value = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onListenerConnected() {
        _running.value = this
        if (since != null) skipCurrent()
    }

    override fun onListenerDisconnected() {
        _running.value = null
    }

    private fun start() {
        since = System.currentTimeMillis()
        skipCurrent()
    }

    private fun stop() {
        since = null
        conversations.clear()
        car.cancelAll()
    }

    /** What was on the phone before the drive is not news. */
    private fun skipCurrent() {
        current().filter { it.packageName in Settings.state.value.chosen }.forEach { sbn ->
            if (conversations[sbn.key] == null) Incoming.of(this, sbn)?.let(conversations::skip)
        }
    }

    private fun current(): List<StatusBarNotification> =
        if (running.value !== this) emptyList() else runCatching { activeNotifications }.getOrNull().orEmpty().filterNotNull()

    override fun onNotificationPosted(sbn: StatusBarNotification, rankings: RankingMap) {
        val test = sbn.packageName == packageName && sbn.tag == Tester.TAG
        if (!test) {
            if (sbn.packageName == packageName || !isMessage(sbn.notification) || !isAloud(sbn, rankings)) return
        }
        val incoming = Incoming.of(this, sbn) ?: return
        if (!test) {
            if (incoming.styled && incoming.reply != null) Settings.foundMessenger(sbn.packageName)
            if (sbn.packageName !in Settings.state.value.chosen) return
        }
        val start = since ?: if (test) 0 else return
        when (conversations.add(incoming, start)) {
            Change.NEW -> car.post(incoming, conversations[incoming.key]!!.unread)
            Change.SAME -> {}
            Change.ANSWERED -> car.cancel(incoming.key)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankings: RankingMap?, reason: Int) {
        // The user dismissed the copy: what it said is not to be repeated with the next message.
        if (sbn.packageName == packageName && sbn.id == CarNotifier.ID && reason != REASON_APP_CANCEL) sbn.tag?.let(conversations::read)
        // Read, answered or swiped away on the phone.
        if (conversations[sbn.key] == null) return
        conversations.removed(sbn.key)
        car.cancel(sbn.key)
    }

    private fun isMessage(n: Notification) =
        n.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) == 0 &&
            n.category !in NOT_MESSAGES

    /** Muted conversations stay muted in the car. */
    private fun isAloud(sbn: StatusBarNotification, rankings: RankingMap): Boolean {
        val ranking = Ranking()
        return !rankings.getRanking(sbn.key, ranking) || ranking.importance >= NotificationManager.IMPORTANCE_DEFAULT
    }

    /** Hands a reply from the car to the messenger, or tells the driver that it did not go out. */
    fun reply(key: String, text: String) {
        val latest = conversations[key]?.latest ?: current().firstOrNull { it.key == key }?.let { Incoming.of(this, it) }
        val action = latest?.reply
        if (action != null && text.isNotBlank() && Replies.send(this, action, text)) {
            conversations.read(key)
            car.cancel(key)
        } else {
            car.replyFailed(key, latest, noReplies = latest != null && action == null)
        }
    }

    fun read(key: String) {
        conversations.read(key)
        car.cancel(key)
        try {
            conversations[key]?.latest?.read?.send()
        } catch (_: PendingIntent.CanceledException) {
            // Read or removed on the phone in the meantime
        }
    }

    companion object {
        private val NOT_MESSAGES = setOf(
            Notification.CATEGORY_CALL, Notification.CATEGORY_TRANSPORT, Notification.CATEGORY_PROGRESS, Notification.CATEGORY_SERVICE,
        )

        private val _running = MutableStateFlow<Forwarder?>(null)

        /** The service while Android lets it read notifications. */
        val running: StateFlow<Forwarder?> = _running.asStateFlow()

        fun component(context: Context) = ComponentName(context, Forwarder::class.java)

        fun isAllowed(context: Context) = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

        /** Android sometimes does not come back to the service by itself, e.g. after an update. */
        fun wake(context: Context) {
            if (isAllowed(context) && running.value == null) requestRebind(component(context))
        }
    }
}
