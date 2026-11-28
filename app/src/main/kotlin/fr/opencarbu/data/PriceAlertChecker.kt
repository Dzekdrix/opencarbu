package fr.opencarbu.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import fr.opencarbu.MainActivity
import fr.opencarbu.R
import fr.opencarbu.domain.alerts.AlertEvent
import fr.opencarbu.domain.alerts.AlertSnapshot
import fr.opencarbu.domain.alerts.PriceAlerts
import fr.opencarbu.domain.favorites.FavoriteRefuel
import fr.opencarbu.domain.model.Station
import fr.opencarbu.ui.labelRes
import java.text.NumberFormat

/**
 * Checks the price alerts against freshly downloaded prices and shows an Android notification for each change
 * ([PriceAlerts] decides what changed). Called after every download of the whole feed (by the app and by the daily
 * job) and by the optional dedicated job ([AlertJobService]), all in the same process: a lock keeps two checks from
 * reading and writing the saved snapshots at the same time.
 *
 * Everything is kept in the `settings` preferences: the alerts ([FavoritesPreference.KEY_ALERTS]), what each one
 * saw last ([KEY_SNAPSHOTS], see [AlertSnapshot.toStored]) and when the last check happened.
 */
object PriceAlertChecker {
    private const val PREFS = "settings"
    private const val KEY_SNAPSHOTS = "alert_snapshots"
    private const val KEY_LAST_CHECK = "alert_last_check_at"

    private const val CHANNEL_ID = "price_alerts"

    /** Extras of the intent a notification opens: the station and fuel to show. */
    const val EXTRA_STATION_ID = "fr.opencarbu.extra.STATION_ID"
    const val EXTRA_FUEL = "fr.opencarbu.extra.FUEL"

    private val lock = Any()

    private fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The favourites whose alert is on. */
    fun alerts(context: Context): Set<FavoriteRefuel> =
        FavoritesPreference.fromStored(prefs(context).getStringSet(FavoritesPreference.KEY_ALERTS, null))

    /** When alerts were last checked (any source), null if never. */
    fun lastCheckMillis(context: Context): Long? = prefs(context).getLong(KEY_LAST_CHECK, 0L).takeIf { it > 0L }

    /**
     * Compares [stations] (the whole feed, or only the alerted stations) with the last check, saves the new
     * snapshots and notifies each change. Blocking (disk): call it off the main thread.
     *
     * @param labels station name and city by alert, when the caller knows them (the app has the names file).
     * @return the changes found.
     */
    fun check(
        context: Context,
        stations: Collection<Station>,
        labels: Map<FavoriteRefuel, Pair<String, String>> = emptyMap(),
    ): List<AlertEvent> = synchronized(lock) {
        val prefs = prefs(context)
        val alerts = alerts(context)
        val outcome = PriceAlerts.evaluate(alerts, readSnapshots(prefs), stations.associateBy { it.id }, labels)
        prefs.edit()
            .putStringSet(KEY_SNAPSHOTS, outcome.snapshots.values.mapTo(HashSet()) { it.toStored() })
            .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
            .commit() // not apply(): a background job may end as soon as this returns
        for (event in outcome.events) notify(context, event)
        outcome.events
    }

    /**
     * Development builds only: moves every saved price by [deltaMilliEuros], so that the next check sees a price
     * change (and notifies it) although the real prices did not move.
     */
    fun debugShiftSavedPrices(context: Context, deltaMilliEuros: Int) = synchronized(lock) {
        val prefs = prefs(context)
        val shifted = readSnapshots(prefs).values.map { it.copy(milliEuros = it.milliEuros?.plus(deltaMilliEuros)) }
        prefs.edit().putStringSet(KEY_SNAPSHOTS, shifted.mapTo(HashSet()) { it.toStored() }).commit()
    }

    private fun readSnapshots(prefs: SharedPreferences): Map<FavoriteRefuel, AlertSnapshot> =
        prefs.getStringSet(KEY_SNAPSHOTS, null).orEmpty()
            .mapNotNull { AlertSnapshot.fromStored(it) }
            .associateBy { it.favorite }

    /**
     * One notification per favourite refuel (a new change for the same one replaces the previous notification):
     * "Super U · Égletons" then "Diesel: 2.015€/L (was 1.994€/L)", "Diesel: Shortage" or "Diesel: available again,
     * 2.015€/L". Tapping it opens the app on that station and fuel. Silently skipped when the user refused
     * notifications.
     */
    private fun notify(context: Context, event: AlertEvent) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        ensureChannel(context)
        val fuel = context.getString(event.favorite.fuel.labelRes)
        val text = when (event) {
            is AlertEvent.Shortage -> context.getString(R.string.alert_text_shortage, fuel)
            is AlertEvent.BackInStock -> context.getString(R.string.alert_text_back, fuel, price(context, event.milliEuros))
            is AlertEvent.PriceChanged ->
                context.getString(R.string.alert_text_changed, fuel, price(context, event.newMilliEuros), price(context, event.oldMilliEuros))
        }
        val title = listOf(event.stationName, event.city).filter { it.isNotBlank() }.joinToString(" · ")
        val open = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_STATION_ID, event.favorite.stationId)
            .putExtra(EXTRA_FUEL, event.favorite.fuel.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val id = event.favorite.hashCode()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notifications_active_filled)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
            // The permission was withdrawn between the check above and now: nothing to do.
        }
    }

    /** "2,015€/L" in the phone's language. */
    private fun price(context: Context, milliEuros: Int): String {
        val format = NumberFormat.getInstance().apply { minimumFractionDigits = 3; maximumFractionDigits = 3 }
        return context.getString(R.string.sheet_price, format.format(milliEuros / 1000.0))
    }

    /** The notification channel the user sees in Android's settings ("Price alerts"); creating it again is harmless. */
    private fun ensureChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.alert_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
        channel.description = context.getString(R.string.alert_channel_description)
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }
}
