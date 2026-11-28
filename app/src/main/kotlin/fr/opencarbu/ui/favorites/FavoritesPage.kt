package fr.opencarbu.ui.favorites

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.opencarbu.R
import fr.opencarbu.domain.favorites.FavoriteEntry
import fr.opencarbu.domain.favorites.FavoriteRefuel
import fr.opencarbu.domain.favorites.FavoriteRefuels
import fr.opencarbu.domain.model.FuelType
import fr.opencarbu.domain.model.GeoPoint
import fr.opencarbu.domain.model.NearestSettings
import fr.opencarbu.domain.model.RoutingSettings
import fr.opencarbu.domain.model.Station
import fr.opencarbu.domain.model.StationIdentity
import fr.opencarbu.domain.nearest.NearestStations
import fr.opencarbu.domain.routing.RouteResult
import fr.opencarbu.ui.formatKm
import fr.opencarbu.ui.insetsAllSides
import fr.opencarbu.ui.labelRes
import kotlinx.coroutines.CancellationException
import java.text.NumberFormat

/** Where the distances of the list come from (as on the nearest-stations page). */
private sealed interface DistanceSource {
    /** The user's position is unknown: no distance, no trip cost. */
    data object NoPosition : DistanceSource
    data object Straight : DistanceSource
    data object Loading : DistanceSource
    data object Road : DistanceSource
    data class Progress(val done: Int, val total: Int) : DistanceSource
    data class Interrupted(val message: String) : DistanceSource
    data class Failed(val message: String) : DistanceSource
}

/**
 * Round button of the map that opens the favourite refuels; the Material Symbols "favorite" heart. Always usable:
 * without a position the list is shown without distances.
 */
@Composable
fun FavoritesButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.favorites_open)
    SmallFloatingActionButton(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = description },
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_favorite),
            contentDescription = null, // described by the button
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * Full-screen list of the favourite refuels (a fuel at a station, saved from the station sheet), laid out like the
 * nearest-stations list and sorted the same way, nearest first: by road when the road-distance option is on (the
 * list first shows straight-line distances), else in a straight line. A fuel that is no longer sold, out of stock,
 * or at a station gone from the feed keeps its line, with "Unavailable" in place of the price. Tapping a line calls
 * [onChosen]; the heart at its end removes it, after a confirmation.
 */
@Composable
fun FavoritesPage(
    favorites: Set<FavoriteRefuel>,
    stations: List<Station>,
    names: Map<Long, StationIdentity>,
    origin: GeoPoint?,
    settings: NearestSettings,
    routing: RoutingSettings,
    onRoadDistances: suspend (GeoPoint, List<Pair<Long, GeoPoint>>) -> List<RouteResult?>,
    cachedRoadDistances: (GeoPoint, List<Long>) -> List<RouteResult?>?,
    onRemove: (FavoriteRefuel) -> Unit,
    /** The favourites whose price alert is on, and how to switch one (bell at the end of each line). */
    alerts: Set<FavoriteRefuel>,
    onToggleAlert: (FavoriteRefuel) -> Unit,
    onChosen: (Station, FuelType) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val consumption = settings.consumptionLitresPer100Km.toDouble()
    val tankLitres = settings.tankLitres
    val stationsById = remember(stations) { stations.associateBy { it.id } }
    // The stations to ask road distances for: once each, nearest first.
    val toRoute = remember(favorites, stationsById, origin) {
        if (origin == null) emptyList() else FavoriteRefuels.stationsToRoute(favorites, stationsById, origin)
    }
    // Road distances already known for about this position (within 100 m): shown at once, no request.
    val cached = remember(toRoute, routing.enabled, routing.serverUrl) {
        if (origin != null && routing.enabled && toRoute.isNotEmpty()) {
            cachedRoadDistances(origin, toRoute.map { it.id })?.let { answers -> toRoute.map { it.id }.zip(answers).toMap() }
        } else {
            null
        }
    }
    var roads by remember(toRoute, cached) { mutableStateOf(cached) }
    var source by remember(toRoute, cached) {
        mutableStateOf(
            when {
                origin == null -> DistanceSource.NoPosition
                cached != null -> DistanceSource.Road
                routing.enabled && toRoute.isNotEmpty() -> DistanceSource.Loading
                else -> DistanceSource.Straight
            },
        )
    }
    val entries = remember(favorites, stationsById, origin, roads, consumption, tankLitres) {
        FavoriteRefuels.entries(favorites, stationsById, origin, roads, consumption, tankLitres)
    }

    // Same pacing as the nearest-stations page: batch after batch, nearest first, the rows updating each time.
    // Removing a favourite does not ask again: only the set of stations to route matters.
    LaunchedEffect(toRoute, routing.enabled, routing.serverUrl) {
        if (origin == null || cached != null) return@LaunchedEffect
        if (!routing.enabled || toRoute.isEmpty()) {
            source = DistanceSource.Straight
            return@LaunchedEffect
        }
        source = DistanceSource.Loading
        val answered = HashMap<Long, RouteResult?>()
        try {
            for (batch in toRoute.chunked(NearestStations.ROAD_BATCH_SIZE)) {
                val answers = onRoadDistances(origin, batch.map { it.id to GeoPoint(it.latitude, it.longitude) })
                batch.zip(answers).forEach { (station, answer) -> answered[station.id] = answer }
                roads = answered.toMap()
                source = if (answered.size < toRoute.size) DistanceSource.Progress(answered.size, toRoute.size) else DistanceSource.Road
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val reason = e.message ?: e.javaClass.simpleName
            source = if (answered.isEmpty()) DistanceSource.Failed(reason) else DistanceSource.Interrupted(reason)
        }
    }

    val toggleAlert = rememberAlertToggle(alerts, onToggleAlert)
    // The favourite whose removal awaits confirmation.
    var toRemove by remember { mutableStateOf<FavoriteRefuel?>(null) }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.insetsAllSides()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.favorites_title), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(R.string.nearest_tank_volume, tankLitres),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val consumptionText = remember(consumption) {
                        NumberFormat.getInstance().apply { maximumFractionDigits = 1 }.format(consumption)
                    }
                    Text(
                        stringResource(R.string.nearest_consumption, consumptionText),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onClose) { Text(stringResource(R.string.search_close)) }
            }
            HorizontalDivider()
            val notice = when (val current = source) {
                DistanceSource.NoPosition -> if (favorites.isEmpty()) null else stringResource(R.string.favorites_no_position)
                DistanceSource.Loading -> stringResource(R.string.nearest_loading_roads)
                is DistanceSource.Failed -> stringResource(R.string.nearest_roads_failed, current.message)
                DistanceSource.Straight -> if (toRoute.isEmpty()) null else stringResource(R.string.nearest_straight_notice)
                is DistanceSource.Progress -> stringResource(R.string.nearest_roads_progress, current.done, current.total)
                is DistanceSource.Interrupted -> stringResource(R.string.nearest_roads_interrupted, current.message)
                DistanceSource.Road -> null
            }
            notice?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            if (entries.isEmpty()) {
                Text(
                    stringResource(R.string.favorites_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            } else {
                LazyColumn(Modifier.fillMaxWidth()) {
                    items(entries, key = { it.favorite.toStored() }) { entry ->
                        FavoriteRow(
                            entry = entry,
                            identity = names[entry.favorite.stationId],
                            onClick = entry.station?.let { station -> { onChosen(station, entry.favorite.fuel) } },
                            onRemove = { toRemove = entry.favorite },
                            isAlert = entry.favorite in alerts,
                            onToggleAlert = { toggleAlert(entry.favorite) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    toRemove?.let { favorite ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text(stringResource(R.string.favorites_remove_title)) },
            text = {
                val body = stringResource(R.string.favorites_remove_body, stringResource(favorite.fuel.labelRes))
                // Removing the favourite also switches its alert off: say so when there is one.
                Text(if (favorite in alerts) body + "\n\n" + stringResource(R.string.favorites_remove_alert_too) else body)
            },
            confirmButton = {
                TextButton(onClick = { onRemove(favorite); toRemove = null }) {
                    Text(stringResource(R.string.favorites_remove_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { toRemove = null }) { Text(stringResource(R.string.favorites_remove_cancel)) }
            },
        )
    }
}

/**
 * One favourite: name, city, fuel and distance on the left; price (or "Unavailable"), fill-up, trip and total cost
 * on the right, as in the nearest-stations list; at the end the heart to remove it and, to its right, the alert bell.
 * [onClick] is null when the station is no longer in the feed (there is nothing to show on the map).
 */
@Composable
private fun FavoriteRow(
    entry: FavoriteEntry,
    identity: StationIdentity?,
    onClick: (() -> Unit)?,
    onRemove: () -> Unit,
    isAlert: Boolean,
    onToggleAlert: () -> Unit,
) {
    val station = entry.station
    val name = identity?.lines?.joinToString(" ")?.takeIf { it.isNotBlank() }
        ?: station?.address?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.favorites_unknown_station, entry.favorite.stationId.toString())
    val city = identity?.city?.takeIf { it.isNotBlank() } ?: station?.city.orEmpty()
    val priceFormat = remember { NumberFormat.getInstance().apply { minimumFractionDigits = 3; maximumFractionDigits = 3 } }
    val costFormat = remember { NumberFormat.getInstance().apply { minimumFractionDigits = 2; maximumFractionDigits = 2 } }
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 20.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
            if (city.isNotEmpty()) {
                Text(
                    city,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Text(
                stringResource(entry.favorite.fuel.labelRes),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            entry.distanceKm?.let { km ->
                Text(
                    stringResource(if (entry.isRoad) R.string.nearest_distance_road else R.string.nearest_distance_straight, formatKm(km)),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        // Capped so the cost lines never squeeze the name.
        Column(Modifier.widthIn(max = 150.dp), horizontalAlignment = Alignment.End) {
            val price = entry.euroPerLitre
            if (price == null) {
                Text(
                    stringResource(R.string.favorites_unavailable),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                Text(stringResource(R.string.sheet_price, priceFormat.format(price)), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                val small = MaterialTheme.typography.bodySmall
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                entry.fillUpCostEuro?.let {
                    Text(stringResource(R.string.nearest_fill_cost, costFormat.format(it)), style = small, color = muted, textAlign = TextAlign.End)
                }
                // The trip, hence the total, needs the distance: not shown while the position is unknown.
                entry.cost?.let { cost ->
                    Text(stringResource(R.string.nearest_trip_cost, costFormat.format(cost.tripCostEuro)), style = small, color = muted, textAlign = TextAlign.End)
                    Text(
                        stringResource(R.string.nearest_total_cost, costFormat.format(cost.totalCostEuro)),
                        style = small,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
        // Heart and bell side by side, without space between their touch areas.
        Row {
            RowIcon(R.drawable.ic_heart_smile_filled, active = true, label = stringResource(R.string.favorite_remove), onClick = onRemove)
            RowIcon(
                if (isAlert) R.drawable.ic_notifications_active_filled else R.drawable.ic_notification_add,
                active = isAlert,
                label = stringResource(if (isAlert) R.string.alert_remove else R.string.alert_add),
                onClick = onToggleAlert,
            )
        }
    }
}

/** A 36 dp tappable icon at the end of a line: in the theme colour when [active], muted otherwise. */
@Composable
private fun RowIcon(@DrawableRes icon: Int, active: Boolean, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null, // described by the box
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
