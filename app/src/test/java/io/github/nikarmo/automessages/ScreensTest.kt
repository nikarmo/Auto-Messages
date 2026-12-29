package io.github.nikarmo.automessages

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.nikarmo.automessages.data.AppUpdateInfo
import io.github.nikarmo.automessages.data.AppUpdateState
import io.github.nikarmo.automessages.data.AppUpdater
import io.github.nikarmo.automessages.data.Apps
import io.github.nikarmo.automessages.data.Journal
import io.github.nikarmo.automessages.data.LauncherIcon
import io.github.nikarmo.automessages.data.Outcome
import io.github.nikarmo.automessages.data.Rules
import io.github.nikarmo.automessages.data.SettingsState
import io.github.nikarmo.automessages.ui.APPS
import io.github.nikarmo.automessages.ui.Access
import io.github.nikarmo.automessages.ui.JOURNAL
import io.github.nikarmo.automessages.ui.MAIN
import io.github.nikarmo.automessages.ui.Root
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Screenshots: ./gradlew recordRoborazziDebug, results in build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pl-w411dp-h914dp-night-420dpi")
class ScreensTest {
    private val ready = SettingsState(chosen = setOf("com.discord", "com.Slack"), androidAutoReady = true)
    private val allowed = Access(read = true, post = true)

    @Before fun apps() {
        Phone.install("com.whatsapp", "WhatsApp", Color.rgb(37, 211, 102))
        Phone.install("com.bank", "Bank", Color.rgb(10, 80, 160))
        Phone.install("com.Slack", "Slack", Color.rgb(74, 21, 75))
        Phone.install("com.weather", "Pogoda", Color.rgb(80, 160, 220))
        Phone.install("com.discord", "Discord", Color.rgb(88, 101, 242))
        Phone.install("com.zebra", "Zebra Czat", Color.rgb(40, 40, 40))
        Phone.install("com.sms", "SMS", Color.rgb(230, 120, 30), "S", Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_APP_MESSAGING)
        Phone.install("com.album", "Album", Color.rgb(200, 60, 60))
    }

    @After fun reset() { AppUpdater._state.value = AppUpdateState() }

    private fun shot(name: String, settings: SettingsState = ready, access: Access = allowed, connected: Boolean = false, page: String = MAIN, journal: List<Journal.Entry> = emptyList()) =
        captureRoboImage("build/outputs/roborazzi/$name.png") {
            CompositionLocalProvider(LocalInspectionMode provides true) { Root(settings, access, connected, journal, page) }
        }

    @Test fun messengersComeFirst() {
        val list = Apps.list(Phone.context, alsoMessengers = setOf("com.zebra"))
        assertEquals(listOf("Discord", "Slack", "SMS", "WhatsApp", "Zebra Czat"), list.filter { it.messenger }.map { it.name })
        assertEquals(list.sortedByDescending { it.messenger }, list)
        assertEquals(listOf("Album", "Bank", "Pogoda"), list.filter { !it.messenger }.map { it.name })
    }

    @Test fun appsThatAndroidAutoShowsByItselfAreRecognized() {
        val pm = Phone.context.packageManager
        val own = pm.getApplicationInfo(Phone.context.packageName, PackageManager.GET_META_DATA) // declares messages for the car itself
        with(Apps) {
            assertTrue(pm.declaresCarMessages(own))
            assertFalse(pm.declaresCarMessages(pm.getApplicationInfo("com.bank", PackageManager.GET_META_DATA)))
        }
    }

    @Test fun theChosenIconIsTheOnlyOne() {
        val pm = Phone.context.packageManager
        fun icons() = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(Phone.context.packageName), 0)
            .map { it.activityInfo.name.substringAfterLast('.') to it.iconResource }
        val car = listOf("MainActivity" to R.mipmap.ic_launcher)
        assertEquals(car, icons())
        LauncherIcon.ANDROID_AUTO.apply(Phone.context)
        assertEquals(listOf("AndroidAutoIcon" to R.mipmap.ic_launcher_auto), icons())
        LauncherIcon.CAR.apply(Phone.context)
        assertEquals(car, icons())
    }

    @Test @Config(qualifiers = "+h1800dp") fun icon() = shot("icon", ready.copy(icon = LauncherIcon.ANDROID_AUTO))

    private val ruled = ready.withRules("com.discord", Rules(noGroups = true, hideText = true, words = listOf("promocja", "bot")))

    @Test fun mainWithRules() = shot("main-rules", ruled.copy(chosen = setOf("com.discord"), paused = setOf("com.Slack")))

    @Test fun app() = shot("app", ruled, page = "com.discord")

    @Test @Config(fontScale = 1.5f) fun appLargeFont() = shot("app-large-font", ruled, page = "com.discord")

    @Test fun journal() {
        val apps = listOf("com.discord", "com.Slack", "com.whatsapp")
        val today = System.currentTimeMillis()
        shot("journal", page = JOURNAL, journal = Outcome.entries.mapIndexed { i, o -> Journal.Entry(today - i * 1000L * if (i > 8) 100_000 else 1, apps[i % 3], o) })
    }

    @Test fun journalEmpty() = shot("journal-empty", page = JOURNAL)

    @Test fun start() = shot("start", SettingsState(), Access(read = false, post = false))

    @Test fun main() = shot("main", connected = true)

    @Test @Config(qualifiers = "+notnight") fun mainLight() = shot("main-light")

    @Test fun choose() = shot("apps", page = APPS)

    @Test @Config(fontScale = 1.5f) fun largeFont() = shot("large-font", page = APPS)

    @Test @Config(qualifiers = "pl-w914dp-h411dp-land-night-420dpi") fun landscape() = shot("landscape", page = APPS)

    @Test fun updateWithAAEnabler() {
        val new = AppUpdateInfo(120, "0.2.1+b20", "https://nikarmo.github.io/Auto-Messages/AutoMessages-120.apk")
        AppUpdater._state.value = AppUpdateState(new, mayLeaveAndroidAuto = true)
        shot("update-aaenabler")
    }

    @Test fun update() {
        AppUpdater._state.value = AppUpdateState(AppUpdateInfo(120, "0.1.0+b20", "https://nikarmo.github.io/Auto-Messages/AutoMessages-120.apk"))
        shot("update")
    }
}
