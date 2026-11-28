package fr.opencarbu.ui.favorites

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import fr.opencarbu.R
import fr.opencarbu.domain.favorites.FavoriteRefuel

/**
 * What a bell does when tapped: switch the alert of a favourite refuel on or off ([onToggleAlert]) and, when it is
 * switched on, make sure notifications can be shown. Android 13+ asks the user for the notification permission the
 * first time; if it is refused (or notifications are blocked in Android's settings), a message says that the alert
 * is kept but cannot notify. The permission is asked only here, when the user wants an alert, never at startup.
 */
@Composable
fun rememberAlertToggle(alerts: Set<FavoriteRefuel>, onToggleAlert: (FavoriteRefuel) -> Unit): (FavoriteRefuel) -> Unit {
    val context = LocalContext.current
    val currentAlerts by rememberUpdatedState(alerts)
    val blocked = { Toast.makeText(context, R.string.alert_notifications_blocked, Toast.LENGTH_LONG).show() }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) blocked()
    }
    return { favorite ->
        val switchingOn = favorite !in currentAlerts
        onToggleAlert(favorite)
        if (switchingOn) {
            val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            when {
                needsPermission -> askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                !NotificationManagerCompat.from(context).areNotificationsEnabled() -> blocked()
            }
        }
    }
}
