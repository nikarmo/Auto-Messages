package io.github.nikarmo.automessages

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.os.Process
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.NotificationListenerService.RankingMap
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationCompat.MessagingStyle
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.test.core.app.ApplicationProvider
import io.github.nikarmo.automessages.data.Journal
import io.github.nikarmo.automessages.data.Rules
import io.github.nikarmo.automessages.data.Settings
import org.robolectric.Shadows.shadowOf

/** A phone with messengers on it. */
object Phone {
    const val DISCORD = "com.discord"
    val context: Application get() = ApplicationProvider.getApplicationContext()
    val notifications: NotificationManager get() = context.getSystemService(NotificationManager::class.java)

    /** Copies for the car. */
    val copies: List<Notification>
        get() = notifications.activeNotifications.filter { it.id == CarNotifier.ID }.map { it.notification }

    fun install(pkg: String, name: String, color: Int, letter: String = name.take(1), vararg categories: String = arrayOf(Intent.CATEGORY_LAUNCHER)) {
        val app = ApplicationInfo().apply {
            packageName = pkg
            this.name = name
            nonLocalizedLabel = name
        }
        val pm = shadowOf(context.packageManager)
        pm.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = app })
        categories.forEach { category ->
            pm.addResolveInfoForIntent(
                Intent(Intent.ACTION_MAIN).addCategory(category),
                ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = pkg; this.name = "Main"; applicationInfo = app } },
            )
        }
        pm.setApplicationIcon(pkg, BitmapDrawable(context.resources, picture(color, letter)))
    }

    fun picture(color: Int, letter: String): Bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).also {
        val canvas = Canvas(it)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        canvas.drawRoundRect(0f, 0f, 192f, 192f, 48f, 48f, paint)
        paint.apply { this.color = Color.WHITE; textSize = 120f; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
        canvas.drawText(letter, 96f, 138f, paint)
    }

    fun me(): Person = Person.Builder().setName("Ja").build()
    fun person(name: String): Person = Person.Builder().setName(name).build()

    fun style(vararg messages: Triple<String?, String, Long>) = MessagingStyle(me()).also { style ->
        messages.forEach { (sender, text, time) -> style.addMessage(text, time, sender?.let(::person)) }
    }

    fun broadcast(action: String, flags: Int = PendingIntent.FLAG_MUTABLE): PendingIntent =
        PendingIntent.getBroadcast(context, 0, Intent(action).setPackage(context.packageName), flags or PendingIntent.FLAG_UPDATE_CURRENT)

    fun replyAction(intent: PendingIntent = broadcast("discord.reply")): NotificationCompat.Action =
        NotificationCompat.Action.Builder(0, "Odpowiedz", intent).addRemoteInput(RemoteInput.Builder("discord_text").build()).build()

    fun notification(style: MessagingStyle? = null, change: NotificationCompat.Builder.() -> Unit = {}): Notification =
        NotificationCompat.Builder(context, "chat").setSmallIcon(R.drawable.ic_message).setStyle(style).apply(change).build()

    fun sbn(n: Notification, pkg: String = DISCORD, id: Int = 7, tag: String? = null) =
        @Suppress("DEPRECATION") StatusBarNotification(pkg, pkg, id, tag, 10001, 1, 0, n, Process.myUserHandle(), System.currentTimeMillis())

    fun rankings(key: String = "none", importance: Int = NotificationManager.IMPORTANCE_HIGH): RankingMap {
        val ranking = Ranking()
        Ranking::class.java.getDeclaredField("mKey").apply { isAccessible = true }.set(ranking, key)
        Ranking::class.java.getDeclaredField("mImportance").apply { isAccessible = true }.setInt(ranking, importance)
        val create = RankingMap::class.java.getDeclaredConstructor(Array<Ranking>::class.java).apply { isAccessible = true }
        return create.newInstance(arrayOf(ranking)) as RankingMap
    }

    /** Remembers broadcasts of the messenger, such as replies typed into its notification. */
    fun listen(action: String): List<Intent> {
        val received = mutableListOf<Intent>()
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { received += intent }
        }
        context.registerReceiver(receiver, IntentFilter(action), Context.RECEIVER_NOT_EXPORTED)
        return received
    }

    /** Robolectric leaves out receivers that the manifest declares without a filter. Android itself finds them by their class. */
    fun registerReceivers() = listOf(CarActions(), Tester()).forEach { context.registerReceiver(it, IntentFilter(), Context.RECEIVER_NOT_EXPORTED) }

    fun idle() = shadowOf(Looper.getMainLooper()).idle()

    fun reset() {
        Settings.state.value.chosen.forEach { Settings.choose(it, false) }
        Settings.withoutCar(false)
        Settings.beforeDrive(true)
        Settings.rules(DISCORD) { Rules() }
        Journal.clear()
        Forwarder.clock = System::currentTimeMillis
    }
}
