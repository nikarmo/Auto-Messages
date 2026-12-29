package io.github.nikarmo.automessages

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationManagerCompat
import io.github.nikarmo.automessages.core.Conversations
import io.github.nikarmo.automessages.core.Conversations.Change
import io.github.nikarmo.automessages.core.Incoming
import io.github.nikarmo.automessages.core.Replies
import io.github.nikarmo.automessages.data.Car
import io.github.nikarmo.automessages.data.Journal
import io.github.nikarmo.automessages.data.Outcome
import io.github.nikarmo.automessages.data.Rules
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

    /** From when messages count: the start of the drive or a little earlier. Null outside of a drive. */
    private var since: Long? = null

    /** The last drive, in case it goes on after a break in the connection. */
    private var last: Drive? = null

    private class Drive(val since: Long, val end: Long)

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
        if (since != null) catchUp()
    }

    override fun onListenerDisconnected() {
        _running.value = null
    }

    private fun start() {
        val now = clock()
        val same = last?.takeIf { now - it.end < BREAK_MS }
        if (same == null) conversations.clear()
        since = same?.since ?: if (Settings.state.value.beforeDrive) now - BEFORE_MS else now
        last = null
        catchUp()
    }

    /** What the driver has not heard stays in [conversations], as Android Auto may only have lost the connection. */
    private fun stop() {
        since?.let { last = Drive(it, clock()) }
        since = null
        car.cancelAll()
    }

    /** Goes through what is already on the phone: from before the drive, or from a break in the connection. */
    private fun catchUp() {
        val rankings = runCatching { currentRanking }.getOrNull()
        current().filter { it.packageName in Settings.state.value.chosen }.forEach { take(it, rankings, arrived = false) }
    }

    private fun current(): List<StatusBarNotification> =
        if (running.value !== this) emptyList() else runCatching { activeNotifications }.getOrNull().orEmpty().filterNotNull()

    override fun onNotificationPosted(sbn: StatusBarNotification, rankings: RankingMap) {
        if (sbn.packageName == packageName) {
            if (sbn.tag == Tester.TAG) Incoming.of(this, sbn)?.let { announce(it, since ?: 0, Rules(), arrived = true) }
        } else take(sbn, rankings, arrived = true)
    }

    private fun take(sbn: StatusBarNotification, rankings: RankingMap?, arrived: Boolean) {
        val pkg = sbn.packageName
        val settings = Settings.state.value
        val rules = settings.rules(pkg)
        val unfit = unfit(sbn, rankings, rules)
        val incoming = Incoming.of(this, sbn)
        val fromMessenger = unfit == null && incoming != null && incoming.styled && incoming.reply != null
        if (fromMessenger) Settings.foundMessenger(pkg)
        val start = since
        val outcome = when {
            pkg !in settings.chosen -> if (fromMessenger) Outcome.NOT_CHOSEN else null
            start == null -> Outcome.NO_CAR
            unfit != null -> unfit
            incoming == null -> null
            incoming.group && rules.noGroups -> Outcome.GROUP
            else -> {
                val wanted = incoming.messages.filterNot { rules.skips(it, incoming.name) }
                if (wanted.isEmpty() && incoming.messages.isNotEmpty()) Outcome.WORDS
                else announce(incoming.with(wanted), start, rules, arrived)
            }
        }
        // Those found on the phone were noted when they came.
        if (outcome != null && (arrived || outcome == Outcome.SHOWN || outcome == Outcome.BEFORE_DRIVE)) Journal.add(pkg, outcome, clock())
    }

    private fun announce(incoming: Incoming, since: Long, rules: Rules, arrived: Boolean): Outcome? {
        val change = conversations.add(incoming, since, arrived)
        val unread = conversations[incoming.key]!!.unread
        // After a break in the connection the car has to be told again.
        val lost = change == Change.SAME && !arrived && unread.isNotEmpty() && !car.isShown(incoming.key)
        return when {
            change == Change.NEW || lost -> {
                car.post(incoming, if (rules.hideText) car.hidden(unread) else unread)
                Outcome.SHOWN
            }
            change == Change.ANSWERED -> {
                car.cancel(incoming.key)
                null
            }
            change == Change.OLD -> Outcome.BEFORE_DRIVE
            // A messenger with proper messages repeats only what has been shown. For others it may have been a new one.
            else -> if (incoming.styled) null else Outcome.REPEATED
        }
    }

    /** Why this is nothing to tell the driver about, or null. */
    private fun unfit(sbn: StatusBarNotification, rankings: RankingMap?, rules: Rules): Outcome? {
        val n = sbn.notification
        val ranking = Ranking()
        val quietest = if (rules.muted) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_DEFAULT
        return when {
            n.flags and Notification.FLAG_GROUP_SUMMARY != 0 -> Outcome.SUMMARY
            n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0 -> Outcome.NOT_MESSAGE
            n.category in NOT_MESSAGES -> Outcome.NOT_MESSAGE
            rankings != null && rankings.getRanking(sbn.key, ranking) && ranking.importance < quietest -> Outcome.MUTED
            else -> null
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

    /** Hands a reply from the car to the messenger, or tells the driver that it did not go out. */
    fun reply(key: String, text: String) {
        val latest = conversations[key]?.latest ?: current().firstOrNull { it.key == key }?.let { Incoming.of(this, it) }
        val action = latest?.reply
        val sent = action != null && text.isNotBlank() && Replies.send(this, action, text)
        if (sent) {
            conversations.read(key)
            car.cancel(key)
        } else {
            car.replyFailed(key, latest, noReplies = latest != null && action == null)
        }
        if (latest != null && latest.pkg != packageName) Journal.add(latest.pkg, if (sent) Outcome.REPLY_SENT else Outcome.REPLY_FAILED, clock())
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

        /** A drive goes on if Android Auto is back within this time. */
        private const val BREAK_MS = 10 * 60_000L

        /** How far back unread messages from before the drive go. */
        private const val BEFORE_MS = 15 * 60_000L

        @VisibleForTesting
        internal var clock: () -> Long = System::currentTimeMillis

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
