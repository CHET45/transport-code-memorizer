package com.transit.saver.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.transit.saver.MainApplication
import com.transit.saver.ui.history.HistoryScreen
import com.transit.saver.ui.home.HomeScreen
import com.transit.saver.ui.login.LoginScreen
import com.transit.saver.ui.shizuku.ShizukuConnectScreen
import com.transit.saver.ui.tickets.TicketsScreen

@Composable
fun AppRoot() {
    val app = LocalContext.current.applicationContext as MainApplication
    var loggedIn by remember { mutableStateOf(app.tokenStore.isLoggedIn) }
    var useSms by remember { mutableStateOf(false) }
    when {
        loggedIn -> MainScreen {
            app.tokenStore.clear()
            loggedIn = false
            useSms = false
        }
        useSms -> LoginScreen(onLoggedIn = { loggedIn = true })
        else -> ShizukuConnectScreen(
            onConnected = { loggedIn = true },
            onSmsLogin = { useSms = true },
        )
    }
}

@Composable
private fun MainScreen(onLogout: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        bottomBar = {
            NavigationBar(modifier = Modifier.padding(bottom = 24.dp)) {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.CheckCircle, null) },
                    label = { Text("Регистрация") },
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.Info, null) },
                    label = { Text("Билет") },
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, null) },
                    label = { Text("История") },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> HomeScreen()
                1 -> TicketsScreen(onLogout = onLogout, onRegisterAnother = { tab = 0 })
                2 -> HistoryScreen()
            }
        }
    }
}
