package fr.opencarbu.ui.details

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.opencarbu.R
import fr.opencarbu.domain.history.CurveStep
import fr.opencarbu.domain.history.PriceHistoryRules
import fr.opencarbu.domain.history.PricePoint
import fr.opencarbu.domain.model.FuelType
import fr.opencarbu.ui.labelRes
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt

/** The periods offered under the curve: days, or [ALL] for everything recorded. */
private val PERIOD_DAYS = listOf(30, 90, 365, 0)
private const val ALL = 0
private const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000

/**
 * The price history of one station and fuel, as a step curve: the price stays the same until the
 * next recorded change. Drawn with the Canvas, no chart library. Only shown when the history is on.
 */
@Composable
fun PriceHistorySection(
    stationId: Long,
    fuel: FuelType,
    load: suspend (stationId: Long, fuel: FuelType, sinceEpochMillis: Long) -> List<PricePoint>,
) {
    var periodIndex by rememberSaveable { mutableStateOf(1) } // 3 months
    var curve by remember { mutableStateOf<List<PricePoint>?>(null) } // null = loading
    // Moments of the recorded changes: the curve also has a start and an end point that are not data.
    var recordedAt by remember { mutableStateOf<Set<Long>>(emptySet()) }
    LaunchedEffect(stationId, fuel, periodIndex) {
        val now = System.currentTimeMillis()
        val days = PERIOD_DAYS[periodIndex]
        val from = if (days == ALL) 0L else now - days * MILLIS_PER_DAY
        val recorded = load(stationId, fuel, from)
        val start = if (days == ALL) recorded.firstOrNull()?.atEpochMillis ?: now else from
        recordedAt = recorded.mapTo(HashSet()) { it.atEpochMillis }
        curve = PriceHistoryRules.curve(recorded, start, now)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.history_title, stringResource(fuel.labelRes)),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val labels = listOf(R.string.history_30d, R.string.history_3m, R.string.history_1y, R.string.history_all)
            labels.forEachIndexed { index, label ->
                FilterChip(
                    selected = periodIndex == index,
                    onClick = { periodIndex = index },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        val points = curve
        when {
            points == null -> Unit
            points.isEmpty() -> Text(
                stringResource(R.string.history_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> Curve(points, recordedAt)
        }
    }
}

@Composable
private fun Curve(points: List<PricePoint>, recordedAt: Set<Long>) {
    val priceFormat = remember { NumberFormat.getInstance().apply { minimumFractionDigits = 3; maximumFractionDigits = 3 } }
    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val momentFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    // A flat curve gets some room above and below, so it is a line in the middle, not on an edge.
    val lowest = points.minOf { it.milliEuros }
    val highest = points.maxOf { it.milliEuros }
    val low = if (lowest == highest) lowest - FLAT_MARGIN else lowest
    val high = if (lowest == highest) highest + FLAT_MARGIN else highest
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val guideColor = MaterialTheme.colorScheme.outline
    val start = points.first().atEpochMillis
    val span = (points.last().atEpochMillis - start).coerceAtLeast(1L)
    // Position of a point as a fraction of the plot (0..1), shared by the drawing and the bubble.
    fun fractionX(at: Long) = (at - start).toFloat() / span
    fun fractionY(milli: Int) = (high - milli).toFloat() / (high - low)
    val recordedPoints = points.filter { it.atEpochMillis in recordedAt }
    // Where the finger last touched the plot, as a fraction of its width (0..1), or null when no bubble is open.
    // A new curve (other period, fuel or station) starts without one.
    var touchedX by remember(points) { mutableStateOf<Float?>(null) }
    // The step crossed by a vertical line at that place: its price is the one the bubble shows.
    val step = touchedX?.let { fx -> PriceHistoryRules.stepAt(points, recordedAt, start + (fx * span).toLong()) }

    Row(Modifier.fillMaxWidth().height(CURVE_HEIGHT), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.sheet_price, priceFormat.format(high / 1000.0)), style = MaterialTheme.typography.labelSmall)
            Text(stringResource(R.string.sheet_price, priceFormat.format(low / 1000.0)), style = MaterialTheme.typography.labelSmall)
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(points) {
                        detectTapGestures { tap ->
                            // A tap anywhere in the plot reads the price there; a tap on the line already shown closes it.
                            val current = touchedX
                            touchedX = if (current != null && abs(current * size.width - tap.x) <= CLOSE_REACH.toPx()) {
                                null
                            } else {
                                (tap.x / size.width).coerceIn(0f, 1f)
                            }
                        }
                    }
                    // Sliding the finger sideways moves the line along the curve. Only sideways drags are taken,
                    // so the sheet still scrolls vertically over the plot.
                    .pointerInput(points) {
                        detectHorizontalDragGestures(
                            onDragStart = { touchedX = (it.x / size.width).coerceIn(0f, 1f) },
                        ) { change, _ ->
                            change.consume()
                            touchedX = (change.position.x / size.width).coerceIn(0f, 1f)
                        }
                    },
            ) {
                fun x(at: Long) = size.width * fractionX(at)
                fun y(milli: Int) = size.height * fractionY(milli)
                drawLine(gridColor, Offset(0f, 0f), Offset(size.width, 0f))
                drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height))
                val path = Path()
                points.forEachIndexed { index, point ->
                    if (index == 0) {
                        path.moveTo(x(point.atEpochMillis), y(point.milliEuros))
                    } else {
                        path.lineTo(x(point.atEpochMillis), y(points[index - 1].milliEuros)) // flat, then the step
                        path.lineTo(x(point.atEpochMillis), y(point.milliEuros))
                    }
                }
                drawPath(path, lineColor, style = Stroke(width = 2.dp.toPx()))
                // A filled dot on each recorded price (not on the synthetic start and end of the window).
                for (point in recordedPoints) {
                    drawCircle(lineColor, radius = DOT_RADIUS.toPx(), center = Offset(x(point.atEpochMillis), y(point.milliEuros)))
                }
                // The vertical line from the touched place, and where it crosses the curve.
                val fx = touchedX
                if (fx != null && step != null) {
                    val lineX = fx * size.width
                    drawLine(guideColor, Offset(lineX, 0f), Offset(lineX, size.height), strokeWidth = 1.dp.toPx())
                    val crossing = Offset(lineX, y(step.milliEuros))
                    drawCircle(lineColor.copy(alpha = 0.25f), radius = SELECTED_HALO.toPx(), center = crossing)
                    drawCircle(lineColor, radius = SELECTED_RADIUS.toPx(), center = crossing)
                }
            }
            val fx = touchedX
            if (fx != null && step != null) {
                // The bubble: a small raised card in the theme's own surface colours, above the crossing (below it when
                // the crossing is near the top), kept inside the plot.
                val fy = fractionY(step.milliEuros)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = MaterialTheme.shapes.small,
                    shadowElevation = 4.dp,
                    modifier = Modifier.layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                        val gap = BUBBLE_GAP.roundToPx()
                        val left = (fx * constraints.maxWidth - placeable.width / 2f)
                            .coerceIn(0f, (constraints.maxWidth - placeable.width).coerceAtLeast(0).toFloat())
                        val above = fy * constraints.maxHeight - placeable.height - gap
                        val top = if (above >= 0f) above else fy * constraints.maxHeight + gap
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place(left.roundToInt(), top.roundToInt())
                        }
                    },
                ) {
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text(
                            stringResource(R.string.sheet_price, priceFormat.format(step.milliEuros / 1000.0)),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        for (line in stepPeriodLines(step, momentFormat)) {
                            Text(line, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = DATE_INDENT), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(dateFormat.format(Date(points.first().atEpochMillis)), style = MaterialTheme.typography.labelSmall)
        Text(dateFormat.format(Date(points.last().atEpochMillis)), style = MaterialTheme.typography.labelSmall)
    }
}

/**
 * When the price of [step] was in force, one or two lines: "From <date>" / "to <date>", "Since <date>" (still in
 * force), "Until <date>" (set before the period shown), or "Whole period".
 */
@Composable
private fun stepPeriodLines(step: CurveStep, format: DateFormat): List<String> {
    val start = step.startAtEpochMillis?.let { format.format(Date(it)) }
    val end = step.endAtEpochMillis?.let { format.format(Date(it)) }
    return when {
        start != null && end != null -> listOf(
            stringResource(R.string.history_step_from, start),
            stringResource(R.string.history_step_to, end),
        )
        start != null -> listOf(stringResource(R.string.history_step_since, start))
        end != null -> listOf(stringResource(R.string.history_step_until, end))
        else -> listOf(stringResource(R.string.history_step_whole))
    }
}

private val CURVE_HEIGHT = 120.dp

/** Radius of the dot drawn on each recorded price, of the crossing of the touched line, and of the halo around it. */
private val DOT_RADIUS = 3.5.dp
private val SELECTED_RADIUS = 5.5.dp
private val SELECTED_HALO = 10.dp

/** A tap this close (sideways) to the line already shown closes the bubble instead of moving the line. */
private val CLOSE_REACH = 16.dp

/** Space between a dot and its bubble. */
private val BUBBLE_GAP = 8.dp

/** Roughly the width of the price labels, so the dates sit under the curve. */
private val DATE_INDENT = 56.dp

/** Thousandths of a euro added above and below a curve that never changes. */
private const val FLAT_MARGIN = 10
