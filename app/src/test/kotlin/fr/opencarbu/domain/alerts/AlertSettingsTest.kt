package fr.opencarbu.domain.alerts

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AlertSettingsTest {
    private val paris = ZoneId.of("Europe/Paris")
    private fun at(day: Int, hour: Int, minute: Int = 0) =
        ZonedDateTime.of(2026, 11, day, hour, minute, 0, 0, paris).toInstant().toEpochMilli()

    private val settings = AlertSettings(dedicatedJob = true) // every 3 h, 7:00 to 20:00

    @Test
    fun defaultsAreOffEveryThreeHoursFromSevenToEight() {
        val d = AlertSettings()
        assertFalse(d.dedicatedJob)
        assertEquals(3, d.intervalHours)
        assertEquals(7, d.windowStartHour)
        assertEquals(20, d.windowEndHour)
    }

    @Test
    fun windowIncludesItsStartAndExcludesItsEnd() {
        assertTrue(settings.isInWindow(at(28, 7), paris))
        assertTrue(settings.isInWindow(at(28, 19, 59), paris))
        assertFalse(settings.isInWindow(at(28, 20), paris))
        assertFalse(settings.isInWindow(at(28, 3), paris))
        assertTrue(AlertSettings(windowStartHour = 0, windowEndHour = 24).isInWindow(at(28, 23, 30), paris))
    }

    @Test
    fun nextRunIsOneIntervalLaterInsideTheWindow() {
        assertEquals(at(28, 13), settings.nextRunAt(at(28, 10), paris))
    }

    @Test
    fun nextRunPastTheWindowWaitsForTheNextMorning() {
        assertEquals(at(29, 7), settings.nextRunAt(at(28, 18), paris)) // 21:00 is past 20:00
        assertEquals(at(28, 7), settings.nextRunAt(at(28, 2), paris)) // 5:00 is before 7:00
    }

    @Test
    fun invalidSettingsAreRefused() {
        assertFailsWith<IllegalArgumentException> { AlertSettings(intervalHours = 0) }
        assertFailsWith<IllegalArgumentException> { AlertSettings(windowStartHour = 20, windowEndHour = 7) }
        assertFailsWith<IllegalArgumentException> { AlertSettings(windowStartHour = 8, windowEndHour = 8) }
        assertFailsWith<IllegalArgumentException> { AlertSettings(windowEndHour = 25) }
    }
}
