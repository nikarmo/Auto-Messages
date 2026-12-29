package io.github.nikarmo.automessages.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SettingsState(
    /** Packages whose messages go to the car. */
    val chosen: Set<String> = emptySet(),
    /** Packages that turned out to be messengers by their notifications. */
    val messengers: Set<String> = emptySet(),
    /** Pass messages on all the time, to try it out without a car. */
    val withoutCar: Boolean = false,
    /** The user has been through the switch in Android Auto, which cannot be checked from here. */
    val androidAutoReady: Boolean = false,
    val icon: LauncherIcon = LauncherIcon.CAR,
)

object Settings {
    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        _state.value = SettingsState(
            chosen = prefs.getStringSet(CHOSEN, null).orEmpty().toSet(),
            messengers = prefs.getStringSet(MESSENGERS, null).orEmpty().toSet(),
            withoutCar = prefs.getBoolean(WITHOUT_CAR, false),
            androidAutoReady = prefs.getBoolean(ANDROID_AUTO_READY, false),
            icon = LauncherIcon.entries.firstOrNull { it.name == prefs.getString(ICON, null) } ?: LauncherIcon.CAR,
        )
    }

    fun choose(pkg: String, on: Boolean) = save { it.copy(chosen = if (on) it.chosen + pkg else it.chosen - pkg) }

    fun foundMessenger(pkg: String) = save { it.copy(messengers = it.messengers + pkg) }

    fun withoutCar(on: Boolean) = save { it.copy(withoutCar = on) }

    fun androidAutoReady() = save { it.copy(androidAutoReady = true) }

    fun icon(icon: LauncherIcon) = save { it.copy(icon = icon) }

    @Synchronized
    private fun save(change: (SettingsState) -> SettingsState) {
        val new = change(_state.value)
        if (new == _state.value) return
        _state.value = new
        prefs.edit {
            putStringSet(CHOSEN, new.chosen)
            putStringSet(MESSENGERS, new.messengers)
            putBoolean(WITHOUT_CAR, new.withoutCar)
            putBoolean(ANDROID_AUTO_READY, new.androidAutoReady)
            putString(ICON, new.icon.name)
        }
    }

    private const val CHOSEN = "chosen"
    private const val MESSENGERS = "messengers"
    private const val WITHOUT_CAR = "without_car"
    private const val ANDROID_AUTO_READY = "android_auto_ready"
    private const val ICON = "icon"
}
