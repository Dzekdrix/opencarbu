package fr.opencarbu.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import fr.opencarbu.domain.alerts.AlertSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.time.ZoneId

/**
 * The optional job dedicated to the price alerts (Settings > Data, off by default). It downloads only the stations
 * whose alert is on (`where=id in (…)`, a few hundred bytes, so any network will do) and hands them to
 * [PriceAlertChecker].
 *
 * Why one-off jobs chained one after the other rather than a periodic job: a periodic job cannot be kept inside
 * the daily window. Each run schedules the next one at [AlertSettings.nextRunAt], so the phone is not woken at night
 * at all. If the chain ever broke, the app schedules it again each time it opens ([apply]).
 */
class AlertJobService : JobService() {

    private val scope = CoroutineScope(Dispatchers.IO)
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        running = scope.launch {
            var retry = false
            try {
                run(applicationContext)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                retry = true // network trouble: the system tries again a little later (back-off)
            }
            // Finished first: scheduling the same job id while it still runs would stop it.
            jobFinished(params, retry)
            if (!retry) schedule(applicationContext)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return true // try again when the conditions are back
    }

    companion object {
        private const val JOB_ID = 4202

        private fun settings(context: Context): AlertSettings =
            AlertSettingsPreference.read(context.getSharedPreferences("settings", Context.MODE_PRIVATE))

        /**
         * Makes the scheduled job match the settings and the alerts: none when the dedicated job is off or no alert
         * is on; otherwise one pending run. [reschedule] replaces a pending run (the interval or window changed);
         * without it a pending run is left alone, so calling this at each opening never delays the next check.
         */
        fun apply(context: Context, reschedule: Boolean = false) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (!settings(context).dedicatedJob || PriceAlertChecker.alerts(context).isEmpty()) {
                scheduler.cancel(JOB_ID)
                return
            }
            if (!reschedule && scheduler.getPendingJob(JOB_ID) != null) return
            schedule(context)
        }

        /** Schedules the next run at [AlertSettings.nextRunAt] from now. */
        private fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            val settings = settings(context)
            if (!settings.dedicatedJob || PriceAlertChecker.alerts(context).isEmpty()) {
                scheduler.cancel(JOB_ID)
                return
            }
            val now = System.currentTimeMillis()
            val delay = (settings.nextRunAt(now, ZoneId.systemDefault()) - now).coerceAtLeast(0L)
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, AlertJobService::class.java))
                .setMinimumLatency(delay)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY) // a few hundred bytes: mobile data is fine
                .setRequiresBatteryNotLow(true)
                .setPersisted(true) // survives a reboot (RECEIVE_BOOT_COMPLETED)
                .build()
            scheduler.schedule(job)
        }

        /** Downloads the alerted stations and checks them, unless outside the window (the system ran us late). */
        private fun run(context: Context) {
            val settings = settings(context)
            val alerts = PriceAlertChecker.alerts(context)
            if (!settings.dedicatedJob || alerts.isEmpty()) return
            if (!settings.isInWindow(System.currentTimeMillis(), ZoneId.systemDefault())) return
            val file = File(context.cacheDir, "alerts-feed.json")
            try {
                OkHttpFeedDownloader(url = FeedConfig.urlForStations(alerts.map { it.stationId }.toSet())).downloadTo(file)
                val stations = MoshiFeedParser.parse(file).stations
                PriceAlertChecker.check(context, stations)
            } finally {
                file.delete()
            }
        }
    }
}
