package io.github.nikarmo.automessages

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as SystemSettings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nikarmo.automessages.data.AppUpdater
import io.github.nikarmo.automessages.data.Car
import io.github.nikarmo.automessages.data.Journal
import io.github.nikarmo.automessages.data.Settings
import io.github.nikarmo.automessages.ui.Access
import io.github.nikarmo.automessages.ui.Root

class HomeActivity : ComponentActivity() {
    private var access by mutableStateOf(Access(read = false, post = false))

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // The system no longer shows the question; settings are the only way left.
        if (!granted && Build.VERSION.SDK_INT >= 33 && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            open(Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SystemSettings.EXTRA_APP_PACKAGE, packageName))
        }
        refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by Settings.state.collectAsStateWithLifecycle()
            val connected by Car.connected.collectAsStateWithLifecycle()
            val journal by Journal.entries.collectAsStateWithLifecycle()
            Root(settings, access, connected, journal)
        }
    }

    override fun onStart() {
        super.onStart()
        refresh()
        Forwarder.wake(this)
        AppUpdater.onAppVisible(this)
    }

    override fun onStop() {
        AppUpdater.onAppHidden()
        if (!isChangingConfigurations) Settings.state.value.icon.apply(this)
        super.onStop()
    }

    private fun refresh() {
        access = Access(read = Forwarder.isAllowed(this), post = NotificationManagerCompat.from(this).areNotificationsEnabled())
    }

    fun askToRead() = open(
        Intent(SystemSettings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(SystemSettings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, Forwarder.component(this).flattenToString()),
        Intent(SystemSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
    )

    fun askToPost() {
        if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else open(Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SystemSettings.EXTRA_APP_PACKAGE, packageName))
    }

    fun openAppInfo(pkg: String = packageName) =
        open(Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null)))

    fun openAndroidAuto() = open(
        Intent(Intent.ACTION_APPLICATION_PREFERENCES).setPackage(ANDROID_AUTO),
        Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ANDROID_AUTO, null)),
    )

    /** Opens the first of the screens that this phone has. */
    private fun open(vararg screens: Intent) {
        screens.firstOrNull { runCatching { startActivity(it) }.isSuccess }
    }

    private companion object {
        const val ANDROID_AUTO = "com.google.android.projection.gearhead"
    }
}
