package com.transit.saver.ui.shizuku

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.transit.saver.shizuku.ShizukuStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShizukuConnectScreen(
    onConnected: () -> Unit,
    onSmsLogin: () -> Unit,
    viewModel: ShizukuConnectViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Re-check Shizuku when returning to the app (after installing/activating it).
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(state.connected) { if (state.connected) onConnected() }

    Scaffold(topBar = { TopAppBar(title = { Text("Подключение к Mobilly") }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Аппка берёт сессию из установленного Mobilly через Shizuku — свой вход не нужен, из Mobilly тебя не выкинет.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            when (state.status) {
                ShizukuStatus.NOT_RUNNING -> {
                    Text("Shizuku не запущен", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Установи приложение Shizuku и активируй его через беспроводную отладку (без рута). Затем вернись сюда.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = viewModel::refresh, modifier = Modifier.fillMaxWidth()) {
                        Text("Проверить снова")
                    }
                }
                ShizukuStatus.NEEDS_PERMISSION -> {
                    Text("Нужен доступ Shizuku", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = viewModel::requestPermission, modifier = Modifier.fillMaxWidth()) {
                        Text("Дать доступ")
                    }
                }
                ShizukuStatus.READY -> {
                    Button(
                        onClick = viewModel::connect,
                        enabled = !state.loading,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Подключиться к Mobilly") }
                }
            }

            if (state.loading) CircularProgressIndicator()
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(Modifier.weight(1f))
            TextButton(onClick = onSmsLogin, modifier = Modifier.fillMaxWidth()) {
                Text("Вместо этого войти по SMS (своя сессия)")
            }
        }
    }
}
