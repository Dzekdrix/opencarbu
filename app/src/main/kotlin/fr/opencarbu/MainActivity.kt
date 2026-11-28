package fr.opencarbu

import android.content.Intent
import android.graphics.Color
import fr.opencarbu.data.PriceAlertChecker
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import fr.opencarbu.ui.MainViewModel
import fr.opencarbu.ui.map.MapScreen
import fr.opencarbu.ui.menu.DebugAlertActions
import fr.opencarbu.ui.menu.MenuActions
import fr.opencarbu.ui.theme.OpenCarbuTheme

/**
 * The app's only activity: it shows the map screen. Its lifecycle is passed to the map,
 * which must follow it (see StationMapView).
 */
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    /** Each time the app comes to the screen (launch, or return from the background). */
    /** A notification was tapped while the app was already open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFromNotification(intent)
    }

    /** Shows the station and fuel of a price-alert notification, if [intent] comes from one. */
    private fun openFromNotification(intent: Intent?) {
        val stationId = intent?.getLongExtra(PriceAlertChecker.EXTRA_STATION_ID, -1L) ?: return
        if (stationId < 0) return
        viewModel.openFromNotification(stationId, intent.getStringExtra(PriceAlertChecker.EXTRA_FUEL))
        intent.removeExtra(PriceAlertChecker.EXTRA_STATION_ID) // handled once
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppOpened()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Opened by tapping a price-alert notification (not on a re-creation, e.g. a rotation: already handled).
        if (savedInstanceState == null) openFromNotification(intent)
        // The map goes behind the system bars (Android 15 does this for every app; this does it on older
        // versions too). Both bars are transparent; the translucent tint that keeps the status bar icons
        // readable over the map is drawn by MapScreen (it follows the theme colour). With 3-button
        // navigation the system adds its own scrim at the bottom.
        // "light" = dark icons: the app is always in its light scheme, even when the phone is in dark mode.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        val menuActions = MenuActions(
            onPricingChanged = viewModel::setPricingSettings,
            onDisplayChanged = viewModel::setDisplaySettings,
            onDefaultFuelChanged = viewModel::setDefaultFuel,
            onRefresh = viewModel::refresh,
            onRefreshNames = viewModel::refreshNames,
            onResetAll = viewModel::resetSettings,
            onDataChanged = viewModel::setDataSettings,
            onRoutingChanged = viewModel::setRoutingSettings,
            onNearestChanged = viewModel::setNearestSettings,
            onHistoryChanged = viewModel::setHistorySettings,
            onHistoryClear = viewModel::clearHistory,
            onHistoryExport = viewModel::exportHistory,
            onHistoryImport = viewModel::importHistory,
            onAlertSettingsChanged = viewModel::setAlertSettings,
            debugAlerts = DebugAlertActions(
                simulateShortage = viewModel::debugSimulateShortage,
                shiftRememberedPrices = viewModel::debugShiftRememberedPrices,
                checkNow = viewModel::debugCheckAlertsNow,
            ),
        )
        setContent {
            OpenCarbuTheme {
                val state by viewModel.state.collectAsState()
                val mapData by viewModel.mapData.collectAsState()
                MapScreen(
                    state = state,
                    mapData = mapData,
                    lifecycle = lifecycle,
                    onCameraIdle = viewModel::onCameraIdle,
                    onFuelSelected = viewModel::selectFuel,
                    onLocated = viewModel::onLocated,
                    onLocateProblem = viewModel::onLocateProblem,
                    onStartupLocateLaunched = viewModel::markStartupLocateDone,
                    onAreaShown = viewModel::onAreaShown,
                    onStationTapped = viewModel::onStationTapped,
                    onStationDismissed = viewModel::onStationDismissed,
                    onLegendExpandedChange = viewModel::setLegendExpanded,
                    onSearchAddress = viewModel::searchAddress,
                    onAddressChosen = viewModel::onAddressChosen,
                    onRoadRoute = viewModel::roadRoute,
                    onRoadDistances = viewModel::roadDistances,
                    cachedRoadDistances = viewModel::cachedRoadDistances,
                    onNearestChosen = viewModel::onNearestChosen,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onToggleAlert = viewModel::toggleAlert,
                    onFavoriteChosen = viewModel::onFavoriteChosen,
                    onPriceHistory = viewModel::priceHistory,
                    menuActions = menuActions,
                )
            }
        }
    }
}
