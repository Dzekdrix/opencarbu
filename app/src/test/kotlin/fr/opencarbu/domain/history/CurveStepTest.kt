package fr.opencarbu.domain.history

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CurveStepTest {
    // Window 0..100: price 1700 in force before the window, changes at 30 and 60, extended to 100.
    private val recorded = listOf(PricePoint(-50, 1700), PricePoint(30, 1750), PricePoint(60, 1720))
    private val curve = PriceHistoryRules.curve(recorded, 0, 100)
    private val recordedAt = recorded.mapTo(HashSet()) { it.atEpochMillis }

    @Test
    fun theStepBeforeTheFirstChangeStartedBeforeTheWindow() {
        assertEquals(CurveStep(1700, null, 30), PriceHistoryRules.stepAt(curve, recordedAt, 10))
    }

    @Test
    fun aStepBetweenTwoChangesHasBothEnds() {
        assertEquals(CurveStep(1750, 30, 60), PriceHistoryRules.stepAt(curve, recordedAt, 45))
        assertEquals(CurveStep(1750, 30, 60), PriceHistoryRules.stepAt(curve, recordedAt, 30)) // on the step itself
    }

    @Test
    fun theLastStepIsStillInForce() {
        assertEquals(CurveStep(1720, 60, null), PriceHistoryRules.stepAt(curve, recordedAt, 90))
        // The synthetic end point belongs to the last step.
        assertEquals(CurveStep(1720, 60, null), PriceHistoryRules.stepAt(curve, recordedAt, 100))
    }

    @Test
    fun momentsOutsideTheCurveAreClamped() {
        assertEquals(CurveStep(1700, null, 30), PriceHistoryRules.stepAt(curve, recordedAt, -10))
        assertEquals(CurveStep(1720, 60, null), PriceHistoryRules.stepAt(curve, recordedAt, 500))
    }

    @Test
    fun aPriceUnchangedOverTheWholeWindowHasNoEnds() {
        val flat = PriceHistoryRules.curve(listOf(PricePoint(-5, 1800)), 0, 100)
        assertEquals(CurveStep(1800, null, null), PriceHistoryRules.stepAt(flat, setOf(-5L), 50))
    }

    @Test
    fun emptyCurveHasNoStep() {
        assertNull(PriceHistoryRules.stepAt(emptyList(), emptySet(), 0))
    }
}
