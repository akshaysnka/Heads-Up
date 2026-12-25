package com.headsup.app.data

import android.content.Context
import com.headsup.app.core.QuietHours
import com.headsup.app.core.ReminderSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** SYSTEM follows the phone. */
enum class ThemeChoice(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val flow: StateFlow<ReminderSettings> = state
    val value get() = state.value

    private val themeState = MutableStateFlow(ThemeChoice.entries.find { it.name == prefs.getString("theme", null) } ?: ThemeChoice.SYSTEM)
    val theme: StateFlow<ThemeChoice> = themeState
    fun setTheme(new: ThemeChoice) {
        prefs.edit().putString("theme", new.name).apply()
        themeState.value = new
    }

    /** Whether Updates is grouped by course instead of newest first. */
    private val byCourseState = MutableStateFlow(prefs.getBoolean("updatesByCourse", false))
    val byCourse: StateFlow<Boolean> = byCourseState
    fun setByCourse(on: Boolean) {
        prefs.edit().putBoolean("updatesByCourse", on).apply()
        byCourseState.value = on
    }

    private fun read(): ReminderSettings {
        val d = ReminderSettings()
        return ReminderSettings(
            prefs.getStringSet("offsets", null)?.mapNotNull { it.toIntOrNull() }?.toSet() ?: d.offsetsMin,
            QuietHours(
                prefs.getBoolean("quietOn", d.quiet.on),
                prefs.getInt("quietStart", d.quiet.startMin).coerceIn(0, 1439),
                prefs.getInt("quietEnd", d.quiet.endMin).coerceIn(0, 1439),
            ),
        )
    }

    fun set(new: ReminderSettings) {
        prefs.edit()
            .putStringSet("offsets", new.offsetsMin.map { it.toString() }.toSet())
            .putBoolean("quietOn", new.quiet.on)
            .putInt("quietStart", new.quiet.startMin)
            .putInt("quietEnd", new.quiet.endMin)
            .apply()
        state.value = new
    }
}
