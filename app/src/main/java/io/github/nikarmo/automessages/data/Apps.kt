package io.github.nikarmo.automessages.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import java.text.Collator
import org.xmlpull.v1.XmlPullParser

data class AppInfo(
    val pkg: String,
    val name: String,
    val messenger: Boolean,
    /** Shows its messages in Android Auto without help, so passing them on would double them. */
    val inAndroidAuto: Boolean,
)

object Apps {
    /** Messengers recognized by name. Others get here by their notifications, see [Settings.foundMessenger]. */
    private val MESSENGERS = setOf(
        "com.discord", "com.facebook.orca", "com.facebook.mlite", "com.instagram.android", "com.whatsapp", "com.whatsapp.w4b",
        "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.messenger.beta", "org.telegram.plus", "org.thunderdog.challegram",
        "org.thoughtcrime.securesms", "im.molly.app", "com.viber.voip", "com.skype.raider", "com.microsoft.teams", "com.Slack",
        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.google.android.apps.dynamite", "com.google.android.apps.googlevoice",
        "com.snapchat.android", "com.tencent.mm", "jp.naver.line.android", "com.kakao.talk", "com.zing.zalo", "kik.android", "com.wire",
        "ch.threema.app", "im.vector.app", "io.element.android.x", "com.beeper.android", "com.imo.android.imoim", "chat.simplex.app",
        "network.loki.messenger", "com.nextcloud.talk2", "com.mattermost.rn", "chat.rocket.android", "com.zulipmobile", "com.groupme.android",
        "pl.gadugadu",
    )

    fun name(context: Context, pkg: String): String =
        runCatching { context.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault(pkg)

    fun icon(context: Context, pkg: String): Drawable =
        runCatching { context.packageManager.getApplicationIcon(pkg) }.getOrElse { context.packageManager.defaultActivityIcon }

    /** Every app with an icon in the launcher, messengers first and then by name. Takes a while, so not for the main thread. */
    fun list(context: Context, alsoMessengers: Set<String>): List<AppInfo> {
        val pm = context.packageManager
        fun packages(category: String) =
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0).map { it.activityInfo.packageName }.toSet()

        val messengers = MESSENGERS + alsoMessengers + packages(Intent.CATEGORY_APP_MESSAGING)
        val byName = Collator.getInstance()
        return (packages(Intent.CATEGORY_LAUNCHER) - context.packageName).mapNotNull { pkg ->
            val info = runCatching { pm.getApplicationInfo(pkg, PackageManager.GET_META_DATA) }.getOrNull() ?: return@mapNotNull null
            AppInfo(pkg, pm.getApplicationLabel(info).toString(), pkg in messengers, pm.declaresCarMessages(info))
        }.sortedWith(compareByDescending<AppInfo> { it.messenger }.thenComparing({ it.name }, byName))
    }

    /** Reads the declaration that Android Auto itself looks for before it shows an app's messages. */
    internal fun PackageManager.declaresCarMessages(app: ApplicationInfo): Boolean = runCatching {
        val id = app.metaData?.getInt("com.google.android.gms.car.application") ?: 0
        if (id == 0) return false
        getResourcesForApplication(app).getXml(id).use { xml ->
            while (true) {
                when (xml.next()) {
                    XmlPullParser.START_TAG -> if (xml.name == "uses" && xml.getAttributeValue(null, "name") in CAR_MESSAGES) return true
                    XmlPullParser.END_DOCUMENT -> return false
                }
            }
            @Suppress("UNREACHABLE_CODE") false
        }
    }.getOrDefault(false)

    private val CAR_MESSAGES = setOf("notification", "sms")
}
