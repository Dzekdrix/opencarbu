package fr.opencarbu.domain.alerts

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * How the price alerts are checked. By default they are checked each time the whole price feed is downloaded (the
 * app opening, the optional daily refresh). The optional dedicated job also checks them in between, downloading
 * only the alerted stations (a few hundred bytes), every [intervalHours], between [windowStartHour] and
 * [windowEndHour] (local time) so that no notification wakes anyone at night.
 *
 * @property windowEndHour exclusive; 24 means midnight.
 */
data class AlertSettings(
    val dedicatedJob: Boolean = false,
    val intervalHours: Int = DEFAULT_INTERVAL_HOURS,
    val windowStartHour: Int = DEFAULT_WINDOW_START_HOUR,
    val windowEndHour: Int = DEFAULT_WINDOW_END_HOUR,
) {
    init {
        require(intervalHours in MIN_INTERVAL_HOURS..MAX_INTERVAL_HOURS) { "Interval out of range: $intervalHours" }
        require(windowStartHour in 0 until windowEndHour && windowEndHour <= HOURS_PER_DAY) {
            "Invalid window: $windowStartHour-$windowEndHour"
        }
    }

    /** True if [epochMillis] falls inside the daily window, in [zone]. */
    fun isInWindow(epochMillis: Long, zone: ZoneId): Boolean {
        val hour = Instant.ofEpochMilli(epochMillis).atZone(zone).hour
        return hour >= windowStartHour && hour < windowEndHour
    }

    /**
     * When the dedicated job should run next, after a run (or the scheduling) at [fromEpochMillis]: [intervalHours]
     * later if that falls inside the window, else at the next start of the window.
     */
    fun nextRunAt(fromEpochMillis: Long, zone: ZoneId): Long {
        val candidate = fromEpochMillis + intervalHours * MILLIS_PER_HOUR
        if (isInWindow(candidate, zone)) return candidate
        val local = Instant.ofEpochMilli(candidate).atZone(zone)
        val todayStart = local.toLocalDate().atStartOfDay(zone).withHourSafe(windowStartHour)
        val start = if (local.isBefore(todayStart)) todayStart else todayStart.plusDays(1)
        return start.toInstant().toEpochMilli()
    }

    companion object {
        const val DEFAULT_INTERVAL_HOURS = 3
        const val MIN_INTERVAL_HOURS = 1
        const val MAX_INTERVAL_HOURS = 12
        const val DEFAULT_WINDOW_START_HOUR = 7
        const val DEFAULT_WINDOW_END_HOUR = 20
        const val HOURS_PER_DAY = 24
        private const val MILLIS_PER_HOUR = 60L * 60 * 1000

        /** Hour [hour] of that day; on a daylight-saving day the time zone rules pick the valid moment. */
        private fun ZonedDateTime.withHourSafe(hour: Int): ZonedDateTime =
            toLocalDate().atTime(hour, 0).atZone(zone)
    }
}
