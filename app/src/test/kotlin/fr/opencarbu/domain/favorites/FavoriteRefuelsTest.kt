package fr.opencarbu.domain.favorites

import fr.opencarbu.domain.model.FuelPrice
import fr.opencarbu.domain.model.FuelType
import fr.opencarbu.domain.model.GeoPoint
import fr.opencarbu.domain.model.Station
import fr.opencarbu.domain.routing.RouteResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FavoriteRefuelsTest {
    private val origin = GeoPoint(45.0, 5.0)

    private fun station(id: Long, latitude: Double, city: String = "", vararg prices: Pair<FuelType, Double>) =
        Station(id, latitude, 5.0, "", "", city, prices.associate { (fuel, euro) -> fuel to FuelPrice(euro, 0L) }, false)

    // About 11 km and 22 km north of the origin.
    private val near = station(1, 45.1, "Near", FuelType.DIESEL to 1.80, FuelType.E10 to 1.70)
    private val far = station(2, 45.2, "Far", FuelType.DIESEL to 1.60)
    private val byId = listOf(near, far).associateBy { it.id }

    @Test
    fun storedTextRoundTripsAndRejectsGarbage() {
        val favorite = FavoriteRefuel(1000001, FuelType.SP98)
        assertEquals("1000001:SP98", favorite.toStored())
        assertEquals(favorite, FavoriteRefuel.fromStored(favorite.toStored()))
        assertNull(FavoriteRefuel.fromStored("1000001:KEROSENE"))
        assertNull(FavoriteRefuel.fromStored("abc:DIESEL"))
        assertNull(FavoriteRefuel.fromStored("1000001"))
        assertNull(FavoriteRefuel.fromStored(""))
    }

    @Test
    fun linesAreSortedByDistanceWithCosts() {
        val favorites = listOf(FavoriteRefuel(2, FuelType.DIESEL), FavoriteRefuel(1, FuelType.E10), FavoriteRefuel(1, FuelType.DIESEL))
        val lines = FavoriteRefuels.entries(favorites, byId, origin, null, 6.0, 40)
        assertEquals(
            listOf(FavoriteRefuel(1, FuelType.DIESEL), FavoriteRefuel(1, FuelType.E10), FavoriteRefuel(2, FuelType.DIESEL)),
            lines.map { it.favorite },
        )
        val first = lines.first()
        assertEquals(1.80, first.euroPerLitre)
        assertFalse(first.isRoad)
        assertEquals(11.1, first.distanceKm!!, 0.1)
        assertEquals(72.0, first.fillUpCostEuro!!, 1e-9)
        assertEquals(72.0, first.cost!!.fillUpCostEuro, 1e-9)
    }

    @Test
    fun roadDistancesReorderTheList() {
        val favorites = listOf(FavoriteRefuel(1, FuelType.DIESEL), FavoriteRefuel(2, FuelType.DIESEL))
        val roads = mapOf(1L to RouteResult(40.0, 30), 2L to RouteResult(25.0, 20))
        val lines = FavoriteRefuels.entries(favorites, byId, origin, roads, 6.0, 40)
        assertEquals(listOf(2L, 1L), lines.map { it.favorite.stationId })
        assertTrue(lines.all { it.isRoad })
        assertEquals(25.0, lines.first().distanceKm)
    }

    @Test
    fun anUnavailableFuelStaysListedWithoutPrice() {
        val favorites = listOf(
            FavoriteRefuel(2, FuelType.SP98), // not sold (or out of stock) any more
            FavoriteRefuel(99, FuelType.DIESEL), // station gone from the feed
            FavoriteRefuel(1, FuelType.DIESEL),
        )
        val lines = FavoriteRefuels.entries(favorites, byId, origin, null, 6.0, 40)
        assertEquals(listOf(1L, 2L, 99L), lines.map { it.favorite.stationId })
        val gone = lines[1]
        assertFalse(gone.isAvailable)
        assertNull(gone.cost)
        assertNull(gone.fillUpCostEuro)
        assertEquals(22.2, gone.distanceKm!!, 0.1) // the station is still there: its distance is known
        val missing = lines[2]
        assertNull(missing.station)
        assertNull(missing.distanceKm)
        assertFalse(missing.isAvailable)
    }

    @Test
    fun withoutPositionTheListIsOrderedByCityAndHasNoTripCost() {
        val favorites = listOf(FavoriteRefuel(1, FuelType.DIESEL), FavoriteRefuel(2, FuelType.DIESEL))
        val lines = FavoriteRefuels.entries(favorites, byId, null, null, 6.0, 40)
        assertEquals(listOf(2L, 1L), lines.map { it.favorite.stationId }) // "Far" before "Near"
        assertTrue(lines.all { it.distanceKm == null && it.cost == null && it.fillUpCostEuro != null })
    }

    @Test
    fun eachStationIsRoutedOnceNearestFirst() {
        val favorites = listOf(
            FavoriteRefuel(2, FuelType.DIESEL),
            FavoriteRefuel(1, FuelType.DIESEL),
            FavoriteRefuel(1, FuelType.E10),
            FavoriteRefuel(99, FuelType.DIESEL),
        )
        assertEquals(listOf(1L, 2L), FavoriteRefuels.stationsToRoute(favorites, byId, origin).map { it.id })
    }
}
