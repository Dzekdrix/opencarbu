package fr.opencarbu.domain.history

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackgroundRefreshRuleTest {
    private val paris = ZoneId.of("Europe/Paris")
    private fun at(day: Int, hour: Int, minute: Int = 0) =
        ZonedDateTime.of(2026, 11, day, hour, minute, 0, 0, paris).toInstant().toEpochMilli()

    @Test
    fun noPricesYetMeansDownload() {
        assertTrue(BackgroundRefreshRule.shouldDownload(null, at(28, 21), paris))
    }

    @Test
    fun pricesDownloadedEarlierTheSameDayAreKept() {
        // Opened at 08:00, job at 21:00: 13 h, but the same day, so no second download.
        assertFalse(BackgroundRefreshRule.shouldDownload(at(28, 8), at(28, 21), paris))
        assertFalse(BackgroundRefreshRule.shouldDownload(at(28, 0, 5), at(28, 23, 55), paris))
    }

    @Test
    fun pricesYoungerThanTwelveHoursAreKeptAcrossMidnight() {
        assertFalse(BackgroundRefreshRule.shouldDownload(at(27, 23), at(28, 1), paris))
        assertFalse(BackgroundRefreshRule.shouldDownload(at(27, 14, 1), at(28, 2), paris))
    }

    @Test
    fun pricesFromAnEarlierDayAndOldEnoughAreDownloadedAgain() {
        assertTrue(BackgroundRefreshRule.shouldDownload(at(27, 14), at(28, 2), paris))
        assertTrue(BackgroundRefreshRule.shouldDownload(at(27, 8), at(28, 21), paris))
        assertTrue(BackgroundRefreshRule.shouldDownload(at(20, 8), at(28, 9), paris))
    }

    @Test
    fun aDateInTheFutureNeverBlocksTheDownload() {
        assertTrue(BackgroundRefreshRule.shouldDownload(at(28, 22), at(28, 21), paris))
    }
}
