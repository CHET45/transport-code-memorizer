package com.transit.saver.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.transit.saver.data.TicketRegistration
import com.transit.saver.data.model.SavedNumber
import com.transit.saver.garmin.GarminBridgeStatus
import com.transit.saver.network.dto.TicketDto
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(viewModel: HomeViewModel = viewModel()) {
    val numbers by viewModel.numbers.collectAsState()
    val state by viewModel.state.collectAsState()
    val bridgeStatus by viewModel.bridgeStatus.collectAsState()
    val bridgeEnabled by viewModel.bridgeEnabled.collectAsState()
    val armed by viewModel.armed.collectAsState()
    var draft by rememberSaveable { mutableStateOf("") }
    var ticketPickerVisible by remember { mutableStateOf(false) }
    var pendingRegistrationCode by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSavedId by rememberSaveable { mutableStateOf<String?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* the service runs regardless; a granted permission just shows its notification */ }
    fun toggleBridge(enabled: Boolean) {
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        viewModel.setBridgeEnabled(enabled)
    }
    val normalizedDraft = draft.filter { it.isLetterOrDigit() || it == '-' }.uppercase().take(32)
    val latest = numbers.firstOrNull()
    val selectedTicket = state.tickets.firstOrNull { it.id == state.selectedTicketId }
        ?: state.tickets.firstOrNull()

    fun finishInput() {
        draft = ""
        keyboard?.hide()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Регистрация транспорта")
                        Text(
                            "Купленный билет · без списания денег",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refreshTickets, enabled = !state.ticketsLoading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Обновить билет")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                RegistrationForm(
                    value = draft,
                    onValueChange = { draft = it },
                    ticket = selectedTicket,
                    ticketCount = state.tickets.size,
                    ticketsLoading = state.ticketsLoading,
                    busy = state.saving || state.registering,
                    onChooseTicket = { ticketPickerVisible = true },
                    onSaveOnly = {
                        viewModel.saveOnly(normalizedDraft)
                        finishInput()
                    },
                    onSaveAndRegister = {
                        pendingRegistrationCode = normalizedDraft
                        pendingSavedId = null
                        keyboard?.hide()
                    },
                )
            }

            item {
                GarminWatchCard(
                    enabled = bridgeEnabled,
                    status = bridgeStatus,
                    armedCode = armed?.code?.takeIf { it.isNotBlank() },
                    armedTicket = armed?.ticketName,
                    canArm = selectedTicket != null,
                    onToggle = { toggleBridge(it) },
                    onArm = { viewModel.armForWatch(normalizedDraft.ifBlank { latest?.number ?: "" }) },
                )
            }

            state.lastRegistration?.let { registration ->
                item { RegistrationSuccessCard(registration) }
            }
            state.error?.let { message ->
                item {
                    ErrorCard(
                        message = message,
                        onRetry = viewModel::refreshTickets,
                        onDismiss = viewModel::clearFeedback,
                    )
                }
            }

            latest?.let { code ->
                item {
                    LastSavedCodeCard(
                        code = code,
                        hasTicket = selectedTicket != null,
                        registering = state.registering,
                        onRegister = {
                            pendingRegistrationCode = code.number
                            pendingSavedId = code.id
                        },
                    )
                }
            }
        }
    }

    if (ticketPickerVisible) {
        TicketPickerDialog(
            tickets = state.tickets,
            selectedId = state.selectedTicketId,
            onSelect = { id ->
                viewModel.selectTicket(id)
                ticketPickerVisible = false
            },
            onDismiss = { ticketPickerVisible = false },
        )
    }

    val pendingCode = pendingRegistrationCode
    if (pendingCode != null) {
        AlertDialog(
            onDismissRequest = {
                pendingRegistrationCode = null
                pendingSavedId = null
            },
            title = { Text("Подтвердить регистрацию?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Код транспорта: $pendingCode", fontWeight = FontWeight.SemiBold)
                    Text("Билет: ${selectedTicket?.name ?: "Mobilly"}")
                    Text("Это активирует поездку в Mobilly. Отменить регистрацию после отправки нельзя.")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val saved = pendingSavedId?.let { id -> numbers.firstOrNull { it.id == id } }
                        if (saved != null) {
                            viewModel.register(saved)
                        } else {
                            viewModel.saveAndRegister(pendingCode)
                            finishInput()
                        }
                        pendingRegistrationCode = null
                        pendingSavedId = null
                    },
                ) { Text("Зарегистрировать") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingRegistrationCode = null
                        pendingSavedId = null
                    },
                ) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun RegistrationForm(
    value: String,
    onValueChange: (String) -> Unit,
    ticket: TicketDto?,
    ticketCount: Int,
    ticketsLoading: Boolean,
    busy: Boolean,
    onChooseTicket: () -> Unit,
    onSaveOnly: () -> Unit,
    onSaveAndRegister: () -> Unit,
) {
    val normalized = value.filter { it.isLetterOrDigit() || it == '-' }.uppercase().take(32)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Код в салоне", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = value,
                onValueChange = { input ->
                    onValueChange(input.filter { it.isLetterOrDigit() || it == '-' }.uppercase().take(32))
                },
                label = { Text("Код транспорта") },
                placeholder = { Text("Например, 17845") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (normalized.isNotBlank() && !busy) onSaveOnly()
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            when {
                ticketsLoading && ticket == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.width(20.dp).height(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Проверяем купленный билет…")
                }
                ticket != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Купленный билет", style = MaterialTheme.typography.labelMedium)
                        Text(ticket.name ?: "Билет Mobilly", fontWeight = FontWeight.SemiBold)
                    }
                    if (ticketCount > 1) TextButton(onClick = onChooseTicket) { Text("Изменить") }
                }
                else -> Text(
                    "В Mobilly нет купленного билета для регистрации.",
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Button(
                onClick = onSaveOnly,
                enabled = normalized.isNotBlank() && !busy,
                modifier = Modifier.fillMaxWidth().height(58.dp),
            ) {
                Text("Сохранить код")
            }
            OutlinedButton(
                onClick = onSaveAndRegister,
                enabled = normalized.isNotBlank() && ticket != null && !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Сохранить и зарегистрировать билет")
            }
        }
    }
}

@Composable
private fun LastSavedCodeCard(
    code: SavedNumber,
    hasTicket: Boolean,
    registering: Boolean,
    onRegister: () -> Unit,
) {
    val alreadyRegistered = code.registeredAtEpochMs != null
    val canRegister = code.savedAtEpochMs > 0L && !alreadyRegistered && hasTicket && !registering
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Последний сохранённый код", style = MaterialTheme.typography.labelLarge)
            Text(code.number, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text(formatCodeTime(code.savedAtEpochMs), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onRegister, enabled = canRegister, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.CheckCircle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        alreadyRegistered -> "Уже зарегистрирован"
                        code.savedAtEpochMs <= 0L -> "Введи текущий код заново"
                        else -> "Зарегистрировать этот код"
                    },
                )
            }
        }
    }
}

@Composable
private fun GarminWatchCard(
    enabled: Boolean,
    status: GarminBridgeStatus,
    armedCode: String?,
    armedTicket: String?,
    canArm: Boolean,
    onToggle: (Boolean) -> Unit,
    onArm: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Часы Garmin", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Активация билета одним касанием с часов",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = onToggle)
            }

            if (enabled) {
                Text(garminStatusLine(status), style = MaterialTheme.typography.bodyMedium)

                if (armedCode != null || armedTicket != null) {
                    Text(
                        "Заряжено: ${armedTicket ?: "билет"}" + (armedCode?.let { " · код $it" } ?: ""),
                        fontWeight = FontWeight.Medium,
                    )
                } else {
                    Text(
                        "Ничего не заряжено — введи код и нажми «Зарядить».",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                OutlinedButton(onClick = onArm, enabled = canArm, modifier = Modifier.fillMaxWidth()) {
                    Text("Зарядить код на часы")
                }

                status.lastResult?.let { result ->
                    Text(
                        "Часы: $result",
                        color = if (status.lastResultOk == false) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

private fun garminStatusLine(status: GarminBridgeStatus): String = when {
    status.error != null -> "⚠️ ${status.error}"
    !status.sdkReady -> "Подключаемся к Garmin Connect…"
    status.watchAppInstalled == false -> "Установи приложение на часы (${status.deviceName ?: "часы"})"
    status.connected -> "✓ Готово · ${status.deviceName ?: "часы подключены"}"
    else -> "Ищем часы… открой Garmin Connect"
}

@Composable
private fun RegistrationSuccessCard(registration: TicketRegistration) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CheckCircle, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Билет зарегистрирован", fontWeight = FontWeight.SemiBold)
                Text("Код ${registration.vehicleNumber} · ${formatCodeTime(registration.registeredAtEpochMs)}")
            }
        }
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit, onDismiss: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(message)
            Row {
                TextButton(onClick = onRetry) { Text("Повторить") }
                TextButton(onClick = onDismiss) { Text("Закрыть") }
            }
        }
    }
}

@Composable
private fun TicketPickerDialog(
    tickets: List<TicketDto>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Какой билет регистрировать?") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tickets, key = { it.id ?: it.hashCode() }) { ticket ->
                    Card(
                        onClick = { ticket.id?.let(onSelect) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (ticket.id == selectedId) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text(ticket.name ?: "Билет Mobilly", fontWeight = FontWeight.SemiBold)
                            ticket.expiresAt?.let { Text("Действует до ${it.replace('T', ' ').take(16)}") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}

fun formatCodeTime(epochMs: Long): String {
    if (epochMs <= 0L) return "Время не записано"
    val formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy · HH:mm", Locale("ru"))
    return formatter.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
}
