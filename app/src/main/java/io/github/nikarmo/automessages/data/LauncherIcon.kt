package io.github.nikarmo.automessages.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import io.github.nikarmo.automessages.R

/** Icons to choose from. Each is an activity-alias in the manifest, of which only one is on at a time. */
enum class LauncherIcon(private val alias: String, val foreground: Int, val label: Int) {
    CAR("MainActivity", R.drawable.ic_launcher_foreground, R.string.icon_car),
    ANDROID_AUTO("AndroidAutoIcon", R.drawable.ic_launcher_auto_foreground, R.string.icon_android_auto);

    private fun component(context: Context) = ComponentName(context.packageName, "io.github.nikarmo.automessages.$alias")

    private fun isOn(context: Context) = when (context.packageManager.getComponentEnabledSetting(component(context))) {
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> this == CAR
        else -> context.packageManager.getComponentEnabledSetting(component(context)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }

    private fun turn(context: Context, on: Boolean) {
        if (isOn(context) == on) return
        val state = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        context.packageManager.setComponentEnabledSetting(component(context), state, PackageManager.DONT_KILL_APP)
    }

    /** Best done when the app is off the screen, as Android may close it. */
    fun apply(context: Context) {
        turn(context, true) // first, so that the app is never without an icon
        entries.filter { it != this }.forEach { it.turn(context, false) }
    }
}
