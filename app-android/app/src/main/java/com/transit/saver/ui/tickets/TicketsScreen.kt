package com.transit.saver.ui.tickets

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.transit.saver.R
import com.transit.saver.network.dto.TicketDto
import com.transit.saver.network.dto.TripDto
import com.transit.saver.ui.qr.QrCode
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val MobillyPurple = Color(0xFF9747FF)
private val MobillyNeutral = Color(0xFFE7E5E4)
private val MobillyDisabled = Color(0xFFB0B0B0)
private val MobillySecondaryText = Color(0xFF858585)
private val MobillyFont = FontFamily(
    Font(R.font.rubik_regular, FontWeight.Normal),
    Font(R.font.rubik_medium, FontWeight.Medium),
)

private data class ActiveQrTicket(val ticket: TicketDto, val trip: TripDto)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TicketsScreen(
    onLogout: () -> Unit,
    onRegisterAnother: () -> Unit,
    viewModel: TicketsViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    var fullscreenIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) { viewModel.refresh() }

    val activeTickets = state.tickets.mapNotNull { ticket ->
        ticket.trips.firstOrNull {
            it.expired != true && !it.qrCode.isNullOrBlank()
        }?.let { ActiveQrTicket(ticket, it) }
    }

    fullscreenIndex?.let { requestedIndex ->
        val safeIndex = requestedIndex.coerceIn(0, (activeTickets.size - 1).coerceAtLeast(0))
        MobillyQrDialog(
            activeQr = activeTickets.getOrNull(safeIndex),
            index = safeIndex,
            count = activeTickets.size,
            onIndexChange = { fullscreenIndex = it },
            onRegisterAnother = {
                fullscreenIndex = null
                onRegisterAnother()
            },
            onClose = { fullscreenIndex = null },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Мой билет")
                        Text(
                            "Данные из Mobilly",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refresh, enabled = !state.loading) {
                        Icon(Icons.Default.Refresh, "Обновить")
                    }
                    IconButton(onClick = onLogout) {
                        Icon(Icons.Default.ExitToApp, "Отключить Mobilly")
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (state.loading && state.tickets.isEmpty()) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    activeTickets.firstOrNull()?.let { activeQr ->
                        item { QrCard(activeQr) { fullscreenIndex = 0 } }
                    } ?: run {
                        if (state.tickets.isNotEmpty()) item { WaitingForRegistrationCard() }
                    }
                    state.error?.let { item { ErrorCard(it) } }
                    if (state.tickets.isEmpty()) {
                        item { EmptyTicketCard() }
                    } else {
                        item {
                            Text(
                                "Купленные билеты",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        items(state.tickets, key = { it.id ?: it.hashCode() }) { TicketCard(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun QrCard(activeQr: ActiveQrTicket, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Покажи контролёру",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Нажми на QR, чтобы открыть на весь экран",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            QrCode(
                value = activeQr.trip.qrCode.orEmpty(),
                modifier = Modifier.size(260.dp).clip(RoundedCornerShape(16.dp)),
            )
        }
    }
}

@Composable
private fun MobillyQrDialog(
    activeQr: ActiveQrTicket?,
    index: Int,
    count: Int,
    onIndexChange: (Int) -> Unit,
    onRegisterAnother: () -> Unit,
    onClose: () -> Unit,
) {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(activity) {
        val window = activity?.window
        val oldBrightness = window?.attributes?.screenBrightness
        if (window != null) {
            val attributes = window.attributes
            attributes.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
            window.attributes = attributes
        }
        onDispose {
            if (window != null && oldBrightness != null) {
                val attributes = window.attributes
                attributes.screenBrightness = oldBrightness
                window.attributes = attributes
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(Modifier.fillMaxSize(), color = Color.White) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                MobillyModalHeader(onClose)
                if (activeQr == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MobillyPurple)
                    }
                } else {
                    MobillyQrContent(
                        activeQr = activeQr,
                        hasPrevious = index > 0,
                        hasNext = index + 1 < count,
                        onPrevious = { if (index > 0) onIndexChange(index - 1) },
                        onNext = { if (index + 1 < count) onIndexChange(index + 1) },
                        onRegisterAnother = onRegisterAnother,
                    )
                }
            }
        }
    }
}

@Composable
private fun MobillyModalHeader(onClose: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.mobilly_close),
            contentDescription = "Закрыть",
            modifier = Modifier.size(40.dp).clickable(onClick = onClose),
        )
        Text(
            text = "Рижский кодовый билет",
            modifier = Modifier.weight(1f).padding(start = 10.dp, end = 30.dp),
            color = Color.Black,
            fontFamily = MobillyFont,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun MobillyQrContent(
    activeQr: ActiveQrTicket,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRegisterAnother: () -> Unit,
) {
    val ticket = activeQr.ticket
    val trip = activeQr.trip

    Column(Modifier.fillMaxSize().background(Color.White)) {
        Column(
            Modifier.fillMaxWidth().background(MobillyPurple).padding(16.dp),
        ) {
            Text(
                text = "Покажите этот QR-код контролеру!",
                modifier = Modifier.padding(bottom = 16.dp),
                color = Color.White,
                fontFamily = MobillyFont,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            MobillyInfoLine("Время регистрации: ", formatMobillyDateTime(trip.time))
            MobillyInfoLine("Номер транспортного средства: ", trip.vehicleNumber.orEmpty())
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(hasPrevious, hasNext) {
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onHorizontalDrag = { _, amount -> totalDrag += amount },
                            onDragEnd = {
                                if (abs(totalDrag) > 60f) {
                                    if (totalDrag > 0 && hasPrevious) onPrevious()
                                    if (totalDrag < 0 && hasNext) onNext()
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                val qrSize = minOf(320.dp, maxHeight * 0.85f, maxWidth - 24.dp)
                QrCode(
                    value = trip.qrCode.orEmpty(),
                    modifier = Modifier.size(qrSize).clip(RoundedCornerShape(16.dp)),
                    sizePx = 960,
                )
                MobillyArrow(
                    visible = hasPrevious,
                    pointsLeft = true,
                    onClick = onPrevious,
                    modifier = Modifier.align(Alignment.CenterStart).offset(x = (-16).dp),
                )
                MobillyArrow(
                    visible = hasNext,
                    pointsLeft = false,
                    onClick = onNext,
                    modifier = Modifier.align(Alignment.CenterEnd).offset(x = 16.dp),
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 70.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        ticket.name ?: "Билет Rīgas satiksme",
                        color = Color.Black,
                        fontFamily = MobillyFont,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        "Регистрируйте снова до ${formatMobillyDateTime(ticket.expiresAt)}",
                        color = MobillySecondaryText,
                        fontFamily = MobillyFont,
                        fontSize = 15.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(55.dp)
                        .clip(CircleShape)
                        .background(if (ticket.expired == true) MobillyNeutral else MobillyPurple)
                        .clickable(
                            enabled = ticket.expired != true,
                            onClick = onRegisterAnother,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Регистрировать в другом транспортном средстве",
                        color = if (ticket.expired == true) MobillyDisabled else Color.White,
                        fontFamily = MobillyFont,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun MobillyInfoLine(label: String, value: String) {
    Text(
        text = buildAnnotatedString {
            append(label)
            withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(value) }
        },
        color = Color.White,
        fontFamily = MobillyFont,
        fontSize = 15.sp,
    )
}

@Composable
private fun MobillyArrow(
    visible: Boolean,
    pointsLeft: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(width = 28.dp, height = 36.dp)
            .graphicsLayer {
                alpha = if (visible) 1f else 0f
                scaleX = if (pointsLeft) -1f else 1f
            }
            .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp))
            .background(MobillyNeutral)
            .clickable(enabled = visible, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.mobilly_caret_right),
            contentDescription = if (pointsLeft) "Предыдущий билет" else "Следующий билет",
            modifier = Modifier.size(12.dp),
        )
    }
}

@Composable
private fun WaitingForRegistrationCard() {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Билет готов к регистрации",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Зарегистрируй номер транспорта на первой вкладке. После подтверждения Mobilly QR появится здесь.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyTicketCard() {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Купленного билета нет",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Когда билет будет куплен вне приложения, он автоматически появится здесь после обновления.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ErrorCard(message: String) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Text(message, Modifier.padding(16.dp))
    }
}

@Composable
private fun TicketCard(ticket: TicketDto) {
    val trip = ticket.trips.firstOrNull { it.expired != true } ?: ticket.trips.firstOrNull()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    ticket.name ?: "Билет Rīgas satiksme",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (trip?.qrCode.isNullOrBlank()) "Куплен" else "Активен",
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            trip?.vehicleNumber?.let { DetailLine("Транспорт", it) }
            trip?.time?.let { DetailLine("Регистрация", formatMobillyDateTime(it)) }
            ticket.expiresAt?.let { DetailLine("Можно регистрировать до", formatMobillyDateTime(it)) }
            ticket.price?.let {
                DetailLine("Стоимость", "%.2f €".format(Locale.getDefault(), it / 100.0))
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Medium)
    }
}

private fun formatMobillyDateTime(value: String?): String {
    if (value.isNullOrBlank()) return "—"
    val format = DateTimeFormatter
        .ofPattern("dd.MM.yyyy HH:mm")
        .withLocale(Locale.getDefault())
        .withZone(ZoneId.systemDefault())
    runCatching { Instant.parse(value) }.getOrNull()?.let { return format.format(it) }
    runCatching { OffsetDateTime.parse(value).toInstant() }
        .getOrNull()?.let { return format.format(it) }
    return value.replace('T', ' ').take(16)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
