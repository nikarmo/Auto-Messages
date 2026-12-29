package io.github.nikarmo.automessages.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nikarmo.automessages.BuildConfig
import io.github.nikarmo.automessages.R
import io.github.nikarmo.automessages.data.AppUpdateInfo
import io.github.nikarmo.automessages.data.AppUpdateState
import io.github.nikarmo.automessages.data.AppUpdater
import io.github.nikarmo.automessages.data.UpdateStep

@Composable
private fun statusText(state: AppUpdateState): String? = when (state.step) {
    UpdateStep.IDLE -> null
    UpdateStep.CHECKING -> stringResource(R.string.update_checking)
    UpdateStep.UP_TO_DATE -> stringResource(R.string.update_latest)
    UpdateStep.OFFLINE -> stringResource(R.string.update_offline)
    UpdateStep.CHECK_FAILED -> stringResource(R.string.update_page_down)
    UpdateStep.DOWNLOADING -> stringResource(R.string.update_downloading, state.percent)
    UpdateStep.NEEDS_PERMISSION -> stringResource(R.string.update_allow)
    UpdateStep.CONFIRM -> stringResource(R.string.update_confirm)
    UpdateStep.FAILED -> stringResource(R.string.update_failed)
}

/** Shown at the top until the new version is installed or postponed. */
@Composable
fun UpdateNotice() {
    val state by AppUpdater.state.collectAsStateWithLifecycle()
    val available = state.available
    if (available == null || !state.showNotice) return
    val context = LocalContext.current
    Card(stringResource(R.string.update_new, available.versionName), statusText(state)) {
        if (state.mayLeaveAndroidAuto) AndroidAutoHelp(available)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(stringResource(R.string.update_now), accent = !state.mayLeaveAndroidAuto, enabled = !state.busy) { AppUpdater.install(context) }
            SoftButton(stringResource(R.string.update_later), enabled = !state.busy) { AppUpdater.dismiss(context) }
        }
    }
}

/** Installed version and a manual check, at the end of the page. */
@Composable
fun UpdateSettings() {
    val state by AppUpdater.state.collectAsStateWithLifecycle()
    val available = state.available
    val context = LocalContext.current
    val hint = listOfNotNull(
        stringResource(R.string.update_installed, BuildConfig.VERSION_NAME),
        available?.let { stringResource(R.string.update_available, it.versionName) },
        statusText(state),
    ).joinToString("\n")
    Section(stringResource(R.string.updates), hint) {
        if (available != null) {
            if (state.mayLeaveAndroidAuto) AndroidAutoHelp(available)
            SoftButton(
                stringResource(R.string.update_now), Modifier.fillMaxWidth(), accent = !state.mayLeaveAndroidAuto, enabled = !state.busy,
            ) { AppUpdater.install(context) }
        } else {
            SoftButton(stringResource(R.string.update_check), Modifier.fillMaxWidth(), enabled = !state.busy) { AppUpdater.check(context) }
        }
    }
}

/** How to install the new version so that Android Auto keeps showing the app. */
@Composable
private fun AndroidAutoHelp(update: AppUpdateInfo) {
    val context = LocalContext.current
    Hint(stringResource(R.string.update_aa_warning), color = MaterialTheme.colorScheme.onSurface)
    SoftButton(stringResource(R.string.update_aa_download), Modifier.fillMaxWidth(), accent = true) {
        // The browser saves it in Downloads, where AAEnabler can open it.
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.apkUrl))) }
    }
    Hint(stringResource(R.string.update_aa_regular))
}
