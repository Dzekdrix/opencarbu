package fr.opencarbu.domain.alerts

import fr.opencarbu.domain.favorites.FavoriteRefuel
import fr.opencarbu.domain.history.PriceHistoryRules
import fr.opencarbu.domain.model.Station

/**
 * What an alert last saw for its fuel, kept between two checks so that a change can be noticed.
 *
 * @property milliEuros the price in thousandths of a euro, or null when the fuel was unavailable (out of stock,
 *   no longer sold).
 * @property stationName and [city] label the notification. They are saved with the snapshot because a check in
 *   the background has no station names at hand (the names file is only loaded by the app).
 */
data class AlertSnapshot(
    val favorite: FavoriteRefuel,
    val milliEuros: Int?,
    val stationName: String,
    val city: String,
) {
    /**
     * How it is saved: `1000001|DIESEL|1789|Super U|Égletons`, with `-` for an unavailable fuel. A `|` in a name
     * becomes `/`, so the text always splits back into five fields.
     */
    fun toStored(): String = listOf(
        favorite.stationId.toString(),
        favorite.fuel.name,
        milliEuros?.toString() ?: UNAVAILABLE,
        stationName.replace(SEPARATOR, '/'),
        city.replace(SEPARATOR, '/'),
    ).joinToString(SEPARATOR.toString())

    companion object {
        private const val SEPARATOR = '|'
        private const val UNAVAILABLE = "-"

        /** Reads back [toStored]'s text; null for anything unreadable. */
        fun fromStored(text: String): AlertSnapshot? {
            val parts = text.split(SEPARATOR)
            if (parts.size != 5) return null
            val favorite = FavoriteRefuel.fromStored("${parts[0]}:${parts[1]}") ?: return null
            val milli = if (parts[2] == UNAVAILABLE) null else parts[2].toIntOrNull() ?: return null
            return AlertSnapshot(favorite, milli, parts[3], parts[4])
        }
    }
}

/** A change worth a notification, for one favourite refuel with its alert on. */
sealed interface AlertEvent {
    val favorite: FavoriteRefuel
    val stationName: String
    val city: String

    /** The fuel had a price and has none any more: out of stock (or no longer sold). */
    data class Shortage(override val favorite: FavoriteRefuel, override val stationName: String, override val city: String) : AlertEvent

    /** The fuel had no price and has one again, [milliEuros]. */
    data class BackInStock(
        override val favorite: FavoriteRefuel,
        override val stationName: String,
        override val city: String,
        val milliEuros: Int,
    ) : AlertEvent

    /** The price went from [oldMilliEuros] to [newMilliEuros]. */
    data class PriceChanged(
        override val favorite: FavoriteRefuel,
        override val stationName: String,
        override val city: String,
        val oldMilliEuros: Int,
        val newMilliEuros: Int,
    ) : AlertEvent
}

/** Compares the prices of the favourite refuels with their alert on to what was seen at the previous check. */
object PriceAlerts {

    /** What a check found, and what to remember for the next one. */
    class Outcome(val events: List<AlertEvent>, val snapshots: Map<FavoriteRefuel, AlertSnapshot>)

    /**
     * Checks [alerts] against [stations] (by id; the whole feed or only the alerted stations).
     *
     * - The first time an alert sees its fuel, nothing is notified: the snapshot is only the starting point.
     * - A station missing from [stations] tells nothing (partial or failed data): its snapshot is kept as is.
     * - Price → no price: [AlertEvent.Shortage]; no price → price: [AlertEvent.BackInStock]; another price:
     *   [AlertEvent.PriceChanged].
     * - Snapshots of alerts that were switched off are dropped.
     *
     * @param labels the station's name and city when the caller knows them (the app has the names file); else the
     *   saved ones are kept, or the feed's address and city are used.
     */
    fun evaluate(
        alerts: Set<FavoriteRefuel>,
        previous: Map<FavoriteRefuel, AlertSnapshot>,
        stations: Map<Long, Station>,
        labels: Map<FavoriteRefuel, Pair<String, String>> = emptyMap(),
    ): Outcome {
        val events = ArrayList<AlertEvent>()
        val snapshots = HashMap<FavoriteRefuel, AlertSnapshot>()
        for (alert in alerts) {
            val before = previous[alert]
            val station = stations[alert.stationId]
            if (station == null) {
                before?.let { snapshots[alert] = it }
                continue
            }
            val label = labels[alert]
                ?: before?.let { it.stationName to it.city }
                ?: (station.address to station.city)
            val now = station.takeUnless { it.isReferenceOnly }?.prices?.get(alert.fuel)?.euroPerLitre
                ?.let(PriceHistoryRules::toMilliEuros)
            snapshots[alert] = AlertSnapshot(alert, now, label.first, label.second)
            if (before == null) continue
            val old = before.milliEuros
            when {
                old != null && now == null -> events.add(AlertEvent.Shortage(alert, label.first, label.second))
                old == null && now != null -> events.add(AlertEvent.BackInStock(alert, label.first, label.second, now))
                old != null && now != null && old != now ->
                    events.add(AlertEvent.PriceChanged(alert, label.first, label.second, old, now))
            }
        }
        return Outcome(events, snapshots)
    }

    /**
     * [stations] with the alerted fuels removed, as if they were all out of stock. Only for the "simulate a
     * shortage" test buttons of development builds.
     */
    fun withShortage(stations: List<Station>, alerts: Set<FavoriteRefuel>): List<Station> {
        val byStation = alerts.groupBy({ it.stationId }, { it.fuel })
        return stations.map { station ->
            val fuels = byStation[station.id] ?: return@map station
            station.copy(prices = station.prices - fuels.toSet())
        }
    }
}
