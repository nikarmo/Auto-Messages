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
    /** Turned off for now, but still on the main page. */
    val paused: Set<String> = emptySet(),
    /** Packages that turned out to be messengers by their notifications. */
    val messengers: Set<String> = emptySet(),
    /** Pass messages on all the time, to try it out without a car. */
    val withoutCar: Boolean = false,
    /** The user has been through the switch in Android Auto, which cannot be checked from here. */
    val androidAutoReady: Boolean = false,
    val icon: LauncherIcon = LauncherIcon.CAR,
    /** When the drive begins, also show unread messages from shortly before it. */
    val beforeDrive: Boolean = true,
    private val rules: Map<String, Rules> = emptyMap(),
) {
    fun rules(pkg: String) = rules[pkg] ?: Rules()

    internal fun withRules(pkg: String, new: Rules) = copy(rules = rules + (pkg to new))

    internal fun writeRules() = Rules.write(rules)
}

object Settings {
    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        _state.value = SettingsState(
            chosen = prefs.getStringSet(CHOSEN, null).orEmpty().toSet(),
            paused = prefs.getStringSet(PAUSED, null).orEmpty().toSet(),
            messengers = prefs.getStringSet(MESSENGERS, null).orEmpty().toSet(),
            withoutCar = prefs.getBoolean(WITHOUT_CAR, false),
            androidAutoReady = prefs.getBoolean(ANDROID_AUTO_READY, false),
            icon = LauncherIcon.entries.firstOrNull { it.name == prefs.getString(ICON, null) } ?: LauncherIcon.CAR,
            beforeDrive = prefs.getBoolean(BEFORE_DRIVE, true),
            rules = Rules.read(prefs.getString(RULES, null)),
        )
    }

    /** Puts an app on the main page or takes it off. */
    fun choose(pkg: String, on: Boolean) = save { it.copy(chosen = if (on) it.chosen + pkg else it.chosen - pkg, paused = it.paused - pkg) }

    /** Turns an app off without taking it off the main page. */
    fun pause(pkg: String) = save { it.copy(chosen = it.chosen - pkg, paused = it.paused + pkg) }

    fun foundMessenger(pkg: String) = save { it.copy(messengers = it.messengers + pkg) }

    fun withoutCar(on: Boolean) = save { it.copy(withoutCar = on) }

    fun androidAutoReady() = save { it.copy(androidAutoReady = true) }

    fun icon(icon: LauncherIcon) = save { it.copy(icon = icon) }

    fun beforeDrive(on: Boolean) = save { it.copy(beforeDrive = on) }

    fun rules(pkg: String, change: (Rules) -> Rules) = save { it.withRules(pkg, change(it.rules(pkg))) }

    @Synchronized
    private fun save(change: (SettingsState) -> SettingsState) {
        val new = change(_state.value)
        if (new == _state.value) return
        _state.value = new
        prefs.edit {
            putStringSet(CHOSEN, new.chosen)
            putStringSet(PAUSED, new.paused)
            putStringSet(MESSENGERS, new.messengers)
            putBoolean(WITHOUT_CAR, new.withoutCar)
            putBoolean(ANDROID_AUTO_READY, new.androidAutoReady)
            putString(ICON, new.icon.name)
            putBoolean(BEFORE_DRIVE, new.beforeDrive)
            putString(RULES, new.writeRules())
        }
    }

    private const val CHOSEN = "chosen"
    private const val PAUSED = "paused"
    private const val MESSENGERS = "messengers"
    private const val WITHOUT_CAR = "without_car"
    private const val ANDROID_AUTO_READY = "android_auto_ready"
    private const val ICON = "icon"
    private const val BEFORE_DRIVE = "before_drive"
    private const val RULES = "rules"
}
