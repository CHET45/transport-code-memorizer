package com.transit.saver

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.transit.saver.garmin.GarminBridgeService
import com.transit.saver.ui.AppRoot
import com.transit.saver.ui.theme.TransitSaverTheme

class MainActivity : ComponentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* best-effort */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Resurrect the watch bridge if the user left it enabled, so the watch keeps working after
        // the app is reopened (a foreground service does not survive a reboot on its own).
        val app = application as MainApplication
        if (app.armedActivationStore.bridgeEnabled) {
            ensureNotificationPermission()
            GarminBridgeService.start(this)
        }

        setContent {
            TransitSaverTheme {
                AppRoot()
            }
        }
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
