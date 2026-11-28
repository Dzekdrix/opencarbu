package fr.opencarbu.domain.history

import java.time.Instant
import java.time.ZoneId

/**
 * Decides whether the daily background job must download the prices, given when the prices on
 * the phone were last downloaded (by the app when it was opened, or by the job itself).
 *
 * Why both a calendar day and a minimum age: the job exists so that prices (and the history) are
 * refreshed at least once a day. Prices already downloaded earlier the same day, typically because
 * the user opened the app that morning, make a second download pointless. The minimum age covers
 * the night: prices downloaded at 23:00 still count as fresh for a job running at 01:00.
 */
object BackgroundRefreshRule {
    /** Prices younger than this are never downloaded again, whatever the day. */
    const val MIN_AGE_MILLIS: Long = 12L * 60 * 60 * 1000

    /**
     * True if the job must download: no prices yet ([fetchedAtMillis] null), or prices downloaded on
     * an earlier day (in [zone]) and at least [MIN_AGE_MILLIS] ago. A download date in the future
     * (the clock was put back) is not trusted: the job downloads, so a wrong date can never block it.
     */
    fun shouldDownload(fetchedAtMillis: Long?, nowEpochMillis: Long, zone: ZoneId): Boolean {
        if (fetchedAtMillis == null || fetchedAtMillis > nowEpochMillis) return true
        if (nowEpochMillis - fetchedAtMillis < MIN_AGE_MILLIS) return false
        return localDay(fetchedAtMillis, zone) != localDay(nowEpochMillis, zone)
    }

    private fun localDay(epochMillis: Long, zone: ZoneId) = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
}
