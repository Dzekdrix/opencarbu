package fr.opencarbu.data

import android.content.SharedPreferences
import fr.opencarbu.domain.alerts.AlertSettings

/** How [AlertSettings] are written to, and read back from, the app's saved settings. */
object AlertSettingsPreference {
    private const val KEY_DEDICATED_JOB = "alert_dedicated_job"
    private const val KEY_INTERVAL_HOURS = "alert_interval_hours"
    private const val KEY_WINDOW_START = "alert_window_start_hour"
    private const val KEY_WINDOW_END = "alert_window_end_hour"

    /** Missing or invalid values fall back to the defaults (the window as a whole, so it always stays valid). */
    fun read(prefs: SharedPreferences): AlertSettings {
        val defaults = AlertSettings()
        val interval = prefs.getInt(KEY_INTERVAL_HOURS, defaults.intervalHours)
            .takeIf { it in AlertSettings.MIN_INTERVAL_HOURS..AlertSettings.MAX_INTERVAL_HOURS } ?: defaults.intervalHours
        val start = prefs.getInt(KEY_WINDOW_START, defaults.windowStartHour)
        val end = prefs.getInt(KEY_WINDOW_END, defaults.windowEndHour)
        val windowValid = start in 0 until end && end <= AlertSettings.HOURS_PER_DAY
        return AlertSettings(
            dedicatedJob = prefs.getBoolean(KEY_DEDICATED_JOB, defaults.dedicatedJob),
            intervalHours = interval,
            windowStartHour = if (windowValid) start else defaults.windowStartHour,
            windowEndHour = if (windowValid) end else defaults.windowEndHour,
        )
    }

    fun write(prefs: SharedPreferences, settings: AlertSettings) {
        prefs.edit()
            .putBoolean(KEY_DEDICATED_JOB, settings.dedicatedJob)
            .putInt(KEY_INTERVAL_HOURS, settings.intervalHours)
            .putInt(KEY_WINDOW_START, settings.windowStartHour)
            .putInt(KEY_WINDOW_END, settings.windowEndHour)
            .apply()
    }
}
