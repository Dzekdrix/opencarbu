package fr.opencarbu.domain.favorites

import fr.opencarbu.domain.model.FuelType
import fr.opencarbu.domain.model.GeoPoint
import fr.opencarbu.domain.model.Station
import fr.opencarbu.domain.nearest.JourneyCost
import fr.opencarbu.domain.routing.RouteResult

/**
 * A "favourite refuel": one fuel at one station, saved by the user from the station sheet so that its price can
 * be followed in the "Favourite refuels" list.
 */
data class FavoriteRefuel(val stationId: Long, val fuel: FuelType) {
    /**
     * How it is saved: "1000001:DIESEL". The fuel is saved by its NAME, not its position in [FuelType], so that
     * the saved list never depends on the order of that enum.
     */
    fun toStored(): String = "$stationId$SEPARATOR${fuel.name}"

    companion object {
        private const val SEPARATOR = ':'

        /** Reads back [toStored]'s text; null for anything unreadable (unknown fuel, damaged text). */
        fun fromStored(text: String): FavoriteRefuel? {
            val id = text.substringBefore(SEPARATOR, missingDelimiterValue = "").toLongOrNull() ?: return null
            val fuel = FuelType.entries.firstOrNull { it.name == text.substringAfter(SEPARATOR) } ?: return null
            return FavoriteRefuel(id, fuel)
        }
    }
}

/**
 * One line of the favourites list.
 * @property station null when the station is no longer in the price feed.
 * @property euroPerLitre null when the fuel is unavailable: not in the feed any more, out of stock, or the station
 *   itself is gone. The line is still listed, showing "Unavailable".
 * @property distanceKm by road when [isRoad], else in a straight line; null while the user's position (or the
 *   station's) is unknown.
 * @property cost what the trip and a full tank cost; null when the price or the distance is unknown.
 */
class FavoriteEntry(
    val favorite: FavoriteRefuel,
    val station: Station?,
    val euroPerLitre: Double?,
    val distanceKm: Double?,
    val isRoad: Boolean,
    val cost: JourneyCost?,
    /** A full tank at [euroPerLitre], known even without a distance; null when the fuel is unavailable. */
    val fillUpCostEuro: Double?,
) {
    val isAvailable: Boolean get() = euroPerLitre != null
}

/** Builds and sorts the "Favourite refuels" list. */
object FavoriteRefuels {
    /**
     * The lines of [favorites], nearest first, like the nearest-stations list. Lines without a distance (no
     * position, station gone) come last, ordered by city then station and fuel, so the order never jumps around.
     * Two fuels of the same station are next to each other, in [FuelType] order.
     *
     * @param stationsById the stations of the feed.
     * @param origin the user's position, or null while unknown.
     * @param roads road distances by station id when known (a station missing or null falls back to the
     *   straight-line distance).
     */
    fun entries(
        favorites: Collection<FavoriteRefuel>,
        stationsById: Map<Long, Station>,
        origin: GeoPoint?,
        roads: Map<Long, RouteResult?>?,
        consumptionLitresPer100Km: Double,
        tankLitres: Int,
    ): List<FavoriteEntry> = favorites.map { favorite ->
        val station = stationsById[favorite.stationId]
        val price = station?.takeUnless { it.isReferenceOnly }?.prices?.get(favorite.fuel)?.euroPerLitre
        val road = roads?.get(favorite.stationId)
        val straight = if (station != null && origin != null) {
            origin.straightLineKmTo(GeoPoint(station.latitude, station.longitude))
        } else {
            null
        }
        val distance = if (straight == null) null else road?.distanceKm ?: straight
        FavoriteEntry(
            favorite = favorite,
            station = station,
            euroPerLitre = price,
            distanceKm = distance,
            isRoad = straight != null && road != null,
            cost = if (price != null && distance != null) {
                JourneyCost.of(distance, price, consumptionLitresPer100Km, tankLitres)
            } else {
                null
            },
            fillUpCostEuro = price?.let { tankLitres * it },
        )
    }.sortedWith(
        compareBy<FavoriteEntry> { it.distanceKm == null }
            .thenBy { it.distanceKm ?: 0.0 }
            .thenBy { it.station?.city.orEmpty() }
            .thenBy { it.favorite.stationId }
            .thenBy { it.favorite.fuel.ordinal },
    )

    /**
     * The stations of [favorites] that are in the feed, nearest first in a straight line from [origin], once each
     * (a station saved for two fuels is asked only once): what to ask the routing server for.
     */
    fun stationsToRoute(
        favorites: Collection<FavoriteRefuel>,
        stationsById: Map<Long, Station>,
        origin: GeoPoint,
    ): List<Station> = favorites.mapNotNull { stationsById[it.stationId] }
        .distinctBy { it.id }
        .sortedBy { origin.straightLineKmTo(GeoPoint(it.latitude, it.longitude)) }
}
