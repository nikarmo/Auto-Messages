package io.github.nikarmo.automessages.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nikarmo.automessages.R
import io.github.nikarmo.automessages.data.Apps
import io.github.nikarmo.automessages.data.Rules
import io.github.nikarmo.automessages.data.Settings
import io.github.nikarmo.automessages.data.SettingsState

/** What sets this app apart from the rest, for the list of apps; null when nothing does. */
@Composable
fun summary(rules: Rules): String? = listOfNotNull(
    stringResource(R.string.rule_no_groups_short).takeIf { rules.noGroups },
    stringResource(R.string.rule_muted_short).takeIf { rules.muted },
    stringResource(R.string.rule_hide_short).takeIf { rules.hideText },
    stringResource(R.string.rule_words_short, rules.words.size).takeIf { rules.words.isNotEmpty() },
).joinToString(" · ").ifEmpty { null }

/** Settings of one app. */
@Composable
fun AppPage(pkg: String, settings: SettingsState, onBack: () -> Unit) {
    val context = LocalContext.current
    val name = remember(pkg) { Apps.name(context, pkg) }
    val rules = settings.rules(pkg)
    Page(name, onBack) {
        Column(Modifier.group()) {
            SwitchRow(stringResource(R.string.rule_on), pkg in settings.chosen, icon = { AppIcon(pkg) }) {
                if (it) Settings.choose(pkg, true) else Settings.pause(pkg)
            }
            SwitchRow(stringResource(R.string.rule_no_groups), rules.noGroups, stringResource(R.string.rule_no_groups_hint)) { on ->
                Settings.rules(pkg) { it.copy(noGroups = on) }
            }
            SwitchRow(stringResource(R.string.rule_muted), rules.muted, stringResource(R.string.rule_muted_hint)) { on ->
                Settings.rules(pkg) { it.copy(muted = on) }
            }
            SwitchRow(stringResource(R.string.rule_hide), rules.hideText, stringResource(R.string.rule_hide_hint)) { on ->
                Settings.rules(pkg) { it.copy(hideText = on) }
            }
        }
        Section(stringResource(R.string.rule_words), stringResource(R.string.rule_words_hint)) {
            // As typed, with the empty line that the next word will go to.
            var text by rememberSaveable { mutableStateOf(rules.words.joinToString("\n")) }
            TextField(
                text,
                { typed ->
                    text = typed
                    Settings.rules(pkg) { rules -> rules.copy(words = typed.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()) }
                },
                Modifier.fillMaxWidth(), minLines = 3, shape = RoundedCornerShape(24.dp), colors = softField(),
                placeholder = { Text(stringResource(R.string.rule_words_example)) },
            )
        }
        if (pkg in settings.paused) SoftButton(stringResource(R.string.remove_app), Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Settings.choose(pkg, false)
            onBack()
        }
    }
}
