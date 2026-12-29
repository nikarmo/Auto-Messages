package io.github.nikarmo.automessages.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nikarmo.automessages.R
import io.github.nikarmo.automessages.data.AppInfo
import io.github.nikarmo.automessages.data.Apps
import io.github.nikarmo.automessages.data.Settings
import io.github.nikarmo.automessages.data.SettingsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Every app on the phone, messengers at the top. */
@Composable
fun AppsPage(settings: SettingsState, onBack: () -> Unit) {
    val context = LocalContext.current
    val now = LocalInspectionMode.current
    val apps by produceState(if (now) Apps.list(context, settings.messengers) else null) {
        if (value == null) value = withContext(Dispatchers.IO) { Apps.list(context, settings.messengers) }
    }
    var query by rememberSaveable { mutableStateOf("") }
    val found = apps?.filter { it.name.contains(query.trim(), ignoreCase = true) }

    Box(Modifier.fillMaxSize().nightPage(), Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 640.dp).fillMaxSize(),
            contentPadding = WindowInsets.safeDrawing.asPaddingValues(),
        ) {
            item {
                Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onBack, Modifier.padding(top = 12.dp)) {
                        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                    }
                    Title(stringResource(R.string.apps))
                }
            }
            item {
                TextField(
                    query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 8.dp), singleLine = true, shape = CircleShape,
                    placeholder = { Text(stringResource(R.string.search)) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = softFill, unfocusedContainerColor = softFill,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
            }
            if (found == null) {
                item { Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { CircularProgressIndicator() } }
            } else {
                val (messengers, others) = found.partition { it.messenger }
                group(R.string.messengers, messengers, settings)
                group(R.string.other_apps, others, settings)
                if (found.isEmpty()) item { Hint(stringResource(R.string.nothing_found), Modifier.padding(26.dp)) }
            }
        }
    }
}

private fun LazyListScope.group(title: Int, apps: List<AppInfo>, settings: SettingsState) {
    if (apps.isEmpty()) return
    item(title) {
        Text(
            stringResource(title), Modifier.padding(start = 26.dp, end = 26.dp, top = 18.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium,
        )
    }
    items(apps, { it.pkg }) { app ->
        val on = app.pkg in settings.chosen
        Box(Modifier.padding(horizontal = 26.dp)) {
            SwitchRow(
                app.name, on, if (app.inAndroidAuto) stringResource(if (on) R.string.doubled else R.string.in_android_auto) else null,
                hintColor = if (on) warningColor else MaterialTheme.colorScheme.onSurfaceVariant,
                icon = { AppIcon(app.pkg) },
            ) { Settings.choose(app.pkg, it) }
        }
    }
}
