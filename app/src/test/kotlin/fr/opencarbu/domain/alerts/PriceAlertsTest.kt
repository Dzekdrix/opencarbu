package fr.opencarbu.domain.alerts

import fr.opencarbu.domain.favorites.FavoriteRefuel
import fr.opencarbu.domain.model.FuelPrice
import fr.opencarbu.domain.model.FuelType
import fr.opencarbu.domain.model.Station
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PriceAlertsTest {
    private val diesel = FavoriteRefuel(1, FuelType.DIESEL)
    private val sp98 = FavoriteRefuel(1, FuelType.SP98)

    private fun station(vararg prices: Pair<FuelType, Double>, id: Long = 1) =
        Station(id, 45.0, 2.0, "Avenue X", "19300", "Égletons", prices.associate { (f, e) -> f to FuelPrice(e, 0L) }, false)

    private fun snapshot(favorite: FavoriteRefuel, milli: Int?) = AlertSnapshot(favorite, milli, "Super U", "Égletons")

    @Test
    fun snapshotTextRoundTrips() {
        val s = AlertSnapshot(diesel, 1789, "Station | Nord", "Égletons")
        assertEquals("1|DIESEL|1789|Station / Nord|Égletons", s.toStored())
        assertEquals(s.copy(stationName = "Station / Nord"), AlertSnapshot.fromStored(s.toStored()))
        val unavailable = snapshot(sp98, null)
        assertEquals(unavailable, AlertSnapshot.fromStored(unavailable.toStored()))
        assertNull(AlertSnapshot.fromStored("1|DIESEL|abc|a|b"))
        assertNull(AlertSnapshot.fromStored("1|KEROSENE|1789|a|b"))
        assertNull(AlertSnapshot.fromStored("garbage"))
    }

    @Test
    fun firstSightingIsOnlyRemembered() {
        val outcome = PriceAlerts.evaluate(setOf(diesel), emptyMap(), mapOf(1L to station(FuelType.DIESEL to 1.789)))
        assertTrue(outcome.events.isEmpty())
        assertEquals(AlertSnapshot(diesel, 1789, "Avenue X", "Égletons"), outcome.snapshots[diesel])
    }

    @Test
    fun shortageBackInStockAndPriceChangeAreReported() {
        val previous = mapOf(diesel to snapshot(diesel, 1789), sp98 to snapshot(sp98, null))
        val now = mapOf(1L to station(FuelType.SP98 to 1.994))
        val outcome = PriceAlerts.evaluate(setOf(diesel, sp98), previous, now)
        assertEquals(
            setOf(
                AlertEvent.Shortage(diesel, "Super U", "Égletons"),
                AlertEvent.BackInStock(sp98, "Super U", "Égletons", 1994),
            ),
            outcome.events.toSet(),
        )
        val changed = PriceAlerts.evaluate(setOf(diesel), mapOf(diesel to snapshot(diesel, 1789)), mapOf(1L to station(FuelType.DIESEL to 1.809)))
        assertEquals(listOf<AlertEvent>(AlertEvent.PriceChanged(diesel, "Super U", "Égletons", 1789, 1809)), changed.events)
    }

    @Test
    fun anUnchangedPriceSaysNothing() {
        val outcome = PriceAlerts.evaluate(setOf(diesel), mapOf(diesel to snapshot(diesel, 1789)), mapOf(1L to station(FuelType.DIESEL to 1.789)))
        assertTrue(outcome.events.isEmpty())
        assertEquals(1789, outcome.snapshots[diesel]?.milliEuros)
    }

    @Test
    fun aMissingStationKeepsItsSnapshotAndSwitchedOffAlertsAreDropped() {
        val previous = mapOf(diesel to snapshot(diesel, 1789), sp98 to snapshot(sp98, 1994))
        val outcome = PriceAlerts.evaluate(setOf(diesel), previous, emptyMap())
        assertTrue(outcome.events.isEmpty())
        assertEquals(mapOf(diesel to snapshot(diesel, 1789)), outcome.snapshots)
    }

    @Test
    fun knownLabelsReplaceTheSavedOnes() {
        val outcome = PriceAlerts.evaluate(
            setOf(diesel),
            mapOf(diesel to snapshot(diesel, 1789)),
            mapOf(1L to station()),
            labels = mapOf(diesel to ("Intermarché" to "Ussel")),
        )
        assertEquals(listOf<AlertEvent>(AlertEvent.Shortage(diesel, "Intermarché", "Ussel")), outcome.events)
        assertEquals("Intermarché", outcome.snapshots[diesel]?.stationName)
    }

    @Test
    fun simulatedShortageRemovesOnlyTheAlertedFuels() {
        val stations = listOf(station(FuelType.DIESEL to 1.8, FuelType.E10 to 1.7), station(FuelType.DIESEL to 1.6, id = 2))
        val result = PriceAlerts.withShortage(stations, setOf(diesel))
        assertEquals(setOf(FuelType.E10), result[0].prices.keys)
        assertEquals(setOf(FuelType.DIESEL), result[1].prices.keys)
    }
}
