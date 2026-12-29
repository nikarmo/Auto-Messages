package io.github.nikarmo.automessages.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nikarmo.automessages.HomeActivity
import io.github.nikarmo.automessages.R
import io.github.nikarmo.automessages.Tester
import io.github.nikarmo.automessages.data.Apps
import io.github.nikarmo.automessages.data.Journal
import io.github.nikarmo.automessages.data.LauncherIcon
import io.github.nikarmo.automessages.data.Settings
import io.github.nikarmo.automessages.data.SettingsState

/** What Android has let the app do: read notifications and post its own. */
data class Access(val read: Boolean, val post: Boolean) {
    val all get() = read && post
}

@Composable
fun Root(settings: SettingsState, access: Access, connected: Boolean, journal: List<Journal.Entry> = emptyList(), start: String = MAIN) {
    /** One of the constants below, or the package of an app whose settings are open. */
    var page by rememberSaveable { mutableStateOf(start) }
    val back = { page = MAIN }
    AppTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            BackHandler(page != MAIN, back)
            key(page) { // each page starts at its own top
                when (page) {
                    MAIN -> MainPage(settings, access, connected) { page = it }
                    APPS -> AppsPage(settings, back)
                    JOURNAL -> JournalPage(journal, back)
                    else -> AppPage(page, settings, back)
                }
            }
        }
    }
}

const val MAIN = "main"
const val APPS = "apps"
const val JOURNAL = "journal"

/** A scrolling page with a tall heading. */
@Composable
fun Page(title: String, onBack: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().nightPage().verticalScroll(rememberScrollState()).safeDrawingPadding(),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title(title, onBack)
        content()
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MainPage(settings: SettingsState, access: Access, connected: Boolean, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val activity = context as? HomeActivity
    Page(stringResource(R.string.app_name), null) {
        UpdateNotice()

        if (!access.read) Card(stringResource(R.string.step_read), stringResource(R.string.step_read_hint)) {
            SoftButton(stringResource(R.string.allow), Modifier.fillMaxWidth(), accent = true) { activity?.askToRead() }
            Hint(stringResource(R.string.step_read_blocked))
            SoftButton(stringResource(R.string.open_app_info), Modifier.fillMaxWidth()) { activity?.openAppInfo() }
        }
        if (!access.post) Card(stringResource(R.string.step_post), stringResource(R.string.step_post_hint)) {
            SoftButton(stringResource(R.string.allow), Modifier.fillMaxWidth(), accent = true) { activity?.askToPost() }
        }
        if (!settings.androidAutoReady) Card(stringResource(R.string.step_auto), stringResource(R.string.step_auto_hint)) {
            Hint(stringResource(R.string.step_auto_how), color = MaterialTheme.colorScheme.onSurface)
            SoftButton(stringResource(R.string.open_android_auto), Modifier.fillMaxWidth(), accent = true) { activity?.openAndroidAuto() }
            SoftButton(stringResource(R.string.done), Modifier.fillMaxWidth()) { Settings.androidAutoReady() }
        }
        if (access.all) Box(Modifier.padding(horizontal = 12.dp)) {
            if (settings.chosen.isEmpty()) StatusLine(false, stringResource(if (settings.paused.isEmpty()) R.string.status_no_apps else R.string.status_all_off))
            else StatusLine(true, stringResource(if (connected) R.string.status_connected else R.string.status_waiting))
        }

        val listed = settings.chosen + settings.paused
        Section(stringResource(R.string.apps), if (listed.isEmpty()) stringResource(R.string.apps_empty) else null) {
            val apps = remember(listed) { listed.map { it to Apps.name(context, it) }.sortedBy { it.second.lowercase() } }
            Column {
                apps.forEach { (pkg, name) ->
                    AppRow(
                        pkg, name, summary(settings.rules(pkg)) ?: stringResource(R.string.rules_default), pkg in settings.chosen,
                        onChange = { if (it) Settings.choose(pkg, true) else Settings.pause(pkg) }, onOpen = { onOpen(pkg) },
                    )
                }
            }
            SoftButton(stringResource(R.string.choose_apps), Modifier.fillMaxWidth(), accent = true) { onOpen(APPS) }
            SwitchRow(stringResource(R.string.before_drive), settings.beforeDrive, stringResource(R.string.before_drive_hint), onChange = Settings::beforeDrive)
        }

        Section(stringResource(R.string.test), stringResource(if (access.all) R.string.test_hint else R.string.test_not_yet)) {
            SoftButton(stringResource(R.string.test_send), Modifier.fillMaxWidth(), enabled = access.all) { Tester.send(context) }
            SwitchRow(stringResource(R.string.without_car), settings.withoutCar, stringResource(R.string.without_car_hint), onChange = Settings::withoutCar)
        }

        Section(stringResource(R.string.journal), stringResource(R.string.journal_about)) {
            SoftButton(stringResource(R.string.journal_open), Modifier.fillMaxWidth()) { onOpen(JOURNAL) }
        }

        Section(stringResource(R.string.icon), stringResource(R.string.icon_hint)) {
            Row(Modifier.selectableGroup(), Arrangement.spacedBy(10.dp)) {
                LauncherIcon.entries.forEach { IconChoice(it, it == settings.icon, Modifier.weight(1f)) { Settings.icon(it) } }
            }
        }

        if (settings.androidAutoReady) Section(stringResource(R.string.help), stringResource(R.string.help_hint)) {
            Hint(stringResource(R.string.step_auto_how))
            SoftButton(stringResource(R.string.open_android_auto), Modifier.fillMaxWidth()) { activity?.openAndroidAuto() }
            Hint(stringResource(R.string.help_battery))
            SoftButton(stringResource(R.string.open_app_info), Modifier.fillMaxWidth()) { activity?.openAppInfo() }
        }
        UpdateSettings()
    }
}

@Composable
fun Title(text: String, onBack: (() -> Unit)?) = Row(verticalAlignment = Alignment.CenterVertically) {
    if (onBack != null) IconButton(onBack, Modifier.padding(top = 12.dp)) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
    Text(
        text, Modifier.weight(1f).padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineLarge,
        maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(18.sp, 32.sp, 1.sp),
    )
}
