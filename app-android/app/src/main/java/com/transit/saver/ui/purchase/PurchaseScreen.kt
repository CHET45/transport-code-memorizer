package com.transit.saver.ui.purchase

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.transit.saver.data.PendingPurchaseAttempt
import com.transit.saver.data.PurchasePhase
import com.transit.saver.data.model.SavedNumber
import com.transit.saver.ui.home.formatCodeTime
import com.transit.saver.network.dto.TicketTypeDto
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseScreen(
    onOpenTickets: () -> Unit,
    onManageNumbers: () -> Unit,
    viewModel: PurchaseViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val numbers by viewModel.numbers.collectAsState()
    var numberPickerVisible by remember { mutableStateOf(false) }
    var tariffPickerVisible by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            if (event is PurchaseEvent.Completed) onOpenTickets()
        }
    }

    val selectedNumber = numbers.firstOrNull { it.id == state.selectedNumberId }
    val selectedType = state.ticketTypes.firstOrNull { it.id == state.selectedTicketTypeId }
    val privateSourceReady = state.chargeSources.any { it.chargeSource == "private" }
    val hasUnactivatedTicket = state.activeTickets.any {
        !it.registerTill.isNullOrBlank() && it.registeredAt.isNullOrBlank()
    }
    val canReview = selectedNumber != null && selectedType?.price != null &&
        privateSourceReady && !hasUnactivatedTicket && state.pending == null && state.busyStage == null

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Купить билет")
                        Text(
                            "Rīgas satiksme",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refresh, enabled = state.busyStage == null) {
                        Icon(Icons.Default.Refresh, contentDescription = "Обновить данные")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.busyStage != null) {
                item {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            state.pending?.let { pending ->
                item {
                    RecoveryCard(
                        attempt = pending,
                        busy = state.busyStage != null,
                        onContinue = viewModel::continuePending,
                    )
                }
            }

            if (state.activeTickets.isNotEmpty()) {
                item {
                    ActiveTicketCard(
                        count = state.activeTickets.size,
                        onOpen = onOpenTickets,
                    )
                }
            }

            item { SectionTitle("1. Транспорт") }
            if (numbers.isEmpty()) {
                item {
                    EmptyChoiceCard(
                        title = "Добавь номер транспорта",
                        body = "Сохрани номер из салона один раз — дальше он будет доступен в одно касание.",
                        button = "Добавить номер",
                        onClick = onManageNumbers,
                    )
                }
            } else {
                item {
                    SelectedVehicleCard(
                        number = selectedNumber ?: numbers.first(),
                        onChange = { numberPickerVisible = true },
                    )
                }
            }

            item { SectionTitle("2. Тариф") }
            if (state.ticketTypes.isEmpty()) {
                if (state.busyStage == null) {
                    item {
                        EmptyChoiceCard(
                            title = "Тарифы не загрузились",
                            body = "Покупка отключена, пока Mobilly не вернёт точную цену.",
                            button = "Повторить",
                            onClick = viewModel::refresh,
                        )
                    }
                }
            } else {
                item {
                    SelectedTicketTypeCard(
                        ticketType = selectedType ?: state.ticketTypes.first(),
                        onChange = { tariffPickerVisible = true },
                    )
                }
            }

            item { SectionTitle("3. Оплата") }
            item {
                PaymentCard(verified = privateSourceReady)
            }

            state.error?.let { message ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) {
                        Text(
                            message,
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = viewModel::showConfirmation,
                    enabled = canReview,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                ) {
                    Icon(Icons.Default.ShoppingCart, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        selectedType?.price?.let { "Проверить покупку · ${formatPrice(it)}" }
                            ?: "Проверить покупку",
                    )
                }
            }
            item {
                Text(
                    "Нажатие откроет подтверждение. Деньги не списываются без второго явного нажатия.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (state.confirmationVisible && selectedNumber != null && selectedType != null) {
        PurchaseConfirmationDialog(
            number = selectedNumber,
            ticketType = selectedType,
            onDismiss = viewModel::hideConfirmation,
            onConfirm = viewModel::confirmPurchase,
        )
    }

    if (numberPickerVisible) {
        NumberPickerDialog(
            numbers = numbers,
            selectedId = state.selectedNumberId,
            onSelect = { id ->
                viewModel.selectNumber(id)
                numberPickerVisible = false
            },
            onManage = {
                numberPickerVisible = false
                onManageNumbers()
            },
            onDismiss = { numberPickerVisible = false },
        )
    }

    if (tariffPickerVisible) {
        TariffPickerDialog(
            ticketTypes = state.ticketTypes,
            selectedId = state.selectedTicketTypeId,
            onSelect = { id ->
                viewModel.selectTicketType(id)
                tariffPickerVisible = false
            },
            onDismiss = { tariffPickerVisible = false },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun ActiveTicketCard(count: Int, onOpen: () -> Unit) {
    ElevatedCard(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Есть активный билет", fontWeight = FontWeight.SemiBold)
                Text(
                    if (count == 1) "Открыть QR и срок действия" else "Активных билетов: $count",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("Открыть", color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun RecoveryCard(
    attempt: PendingPurchaseAttempt,
    busy: Boolean,
    onContinue: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (attempt.phase == PurchasePhase.PURCHASED) "Билет куплен — нужна активация"
                else "Проверяем незавершённую покупку",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                if (attempt.phase == PurchasePhase.PURCHASED)
                    "Повторится только привязка к транспорту ${attempt.vehicleNumber}. Нового списания не будет."
                else
                    "Используем тот же защитный ключ Mobilly. Повтор не создаст вторую оплату.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onContinue, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.width(20.dp).height(20.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (attempt.phase == PurchasePhase.PURCHASED) "Активировать билет" else "Продолжить безопасно")
            }
        }
    }
}

@Composable
private fun SelectedVehicleCard(number: SavedNumber, onChange: () -> Unit) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(number.number, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    formatCodeTime(number.savedAtEpochMs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onChange) { Text("Изменить") }
        }
    }
}

@Composable
private fun NumberPickerDialog(
    numbers: List<SavedNumber>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onManage: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выбрать транспорт") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(numbers, key = { it.id }) { number ->
                    ElevatedCard(
                        onClick = { onSelect(number.id) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = number.id == selectedId,
                                onClick = { onSelect(number.id) },
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(number.number, fontWeight = FontWeight.SemiBold)
                                Text(
                                    formatCodeTime(number.savedAtEpochMs),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onManage) { Text("Управлять номерами") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}

@Composable
private fun SelectedTicketTypeCard(ticketType: TicketTypeDto, onChange: () -> Unit) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(displayTicketName(ticketType), fontWeight = FontWeight.SemiBold)
                ticketType.validPeriod?.let { seconds ->
                    Text(
                        "Действует ${formatDuration(seconds)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    ticketType.price?.let(::formatPrice) ?: "—",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(onClick = onChange) { Text("Изменить") }
            }
        }
    }
}

@Composable
private fun TariffPickerDialog(
    ticketTypes: List<TicketTypeDto>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выбрать тариф") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(ticketTypes, key = { it.id ?: it.name.orEmpty() }) { ticketType ->
                    TicketTypeChoice(
                        ticketType = ticketType,
                        selected = ticketType.id == selectedId,
                        onClick = { ticketType.id?.let(onSelect) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}

@Composable
private fun TicketTypeChoice(ticketType: TicketTypeDto, selected: Boolean, onClick: () -> Unit) {
    ElevatedCard(
        onClick = onClick,
        enabled = ticketType.id != null && ticketType.price != null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                enabled = ticketType.id != null && ticketType.price != null,
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(displayTicketName(ticketType), fontWeight = FontWeight.SemiBold)
                ticketType.validPeriod?.let { seconds ->
                    Text(
                        "Действует ${formatDuration(seconds)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                ticketType.price?.let(::formatPrice) ?: "—",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun PaymentCard(verified: Boolean) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Личный счёт Mobilly", fontWeight = FontWeight.SemiBold)
                Text(
                    if (verified) "Способ оплаты подтверждён Mobilly"
                    else "Ожидаем подтверждение способа оплаты",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                if (verified) "Готово" else "Недоступно",
                color = if (verified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun EmptyChoiceCard(
    title: String,
    body: String,
    button: String,
    onClick: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onClick) { Text(button) }
        }
    }
}

@Composable
private fun PurchaseConfirmationDialog(
    number: SavedNumber,
    ticketType: TicketTypeDto,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.ShoppingCart, contentDescription = null) },
        title = { Text("Купить и активировать?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SummaryLine("Транспорт", number.number)
                SummaryLine("Билет", displayTicketName(ticketType))
                SummaryLine("Оплата", "Личный счёт Mobilly")
                SummaryLine("К списанию", ticketType.price?.let(::formatPrice) ?: "—")
                Text(
                    "Сначала Mobilly купит билет, затем приложение привяжет его к указанному транспорту.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(ticketType.price?.let { "Купить за ${formatPrice(it)}" } ?: "Купить")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

private fun displayTicketName(ticketType: TicketTypeDto): String = when (ticketType.validPeriod) {
    5_400L -> "90 минут"
    86_400L -> "24 часа"
    259_200L -> "3 дня"
    432_000L -> "5 дней"
    2_592_000L -> "1 месяц (30 дней)"
    else -> ticketType.name ?: "Билет"
}

private fun formatPrice(cents: Int): String =
    NumberFormat.getCurrencyInstance(Locale("lv", "LV")).format(cents / 100.0)

private fun formatDuration(seconds: Long): String = when {
    seconds % 3600L == 0L -> "${seconds / 3600L} ч"
    seconds >= 3600L -> "${seconds / 3600L} ч ${seconds % 3600L / 60L} мин"
    else -> "${seconds / 60L} мин"
}