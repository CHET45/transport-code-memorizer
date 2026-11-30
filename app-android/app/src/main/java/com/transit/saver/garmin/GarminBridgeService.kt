package com.transit.saver.garmin

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.transit.saver.MainApplication
import com.transit.saver.R
import com.transit.saver.data.NumbersRepository
import com.transit.saver.data.TicketsRepository
import com.garmin.android.connectiq.ConnectIQ
import com.garmin.android.connectiq.ConnectIQ.ConnectIQListener
import com.garmin.android.connectiq.ConnectIQ.IQConnectType
import com.garmin.android.connectiq.ConnectIQ.IQSdkErrorStatus
import com.garmin.android.connectiq.IQApp
import com.garmin.android.connectiq.IQDevice
import com.garmin.android.connectiq.exception.InvalidStateException
import com.garmin.android.connectiq.exception.ServiceUnavailableException
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import retrofit2.HttpException

/**
 * Keeps a live Connect IQ link so the Garmin watch can register a Mobilly trip while the phone is
 * pocketed. The watch never sees tokens: it sends {type:"activate", code} and this service calls
 * [TicketsRepository.registerExistingTicket] and replies {type:"result", ok, message}.
 *
 * Runs as a foreground service (type dataSync) because Connect IQ delivery must survive the app
 * being backgrounded or its screen off.
 */
class GarminBridgeService : Service() {

    private val app get() = application as MainApplication
    private val ticketsRepo: TicketsRepository get() = app.ticketsRepository
    private val numbersRepo: NumbersRepository get() = app.numbersRepository
    private val armedStore: ArmedActivationStore get() = app.armedActivationStore
    private val bridgeState: GarminBridgeState get() = app.garminBridgeState

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val watchApp = IQApp(GarminProtocol.WATCH_APP_ID)
    private val connected = mutableListOf<IQDevice>()

    private var connectIQ: ConnectIQ? = null
    private var sdkReady = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startInForeground()
        bridgeState.update { it.copy(running = true, error = null) }
        initConnectIQ()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PUSH_STATE -> pushStateToAll()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        val ciq = connectIQ
        if (ciq != null) {
            for (device in connected) {
                runCatching { ciq.unregisterForDeviceEvents(device) }
                runCatching { ciq.unregisterForApplicationEvents(device, watchApp) }
            }
            runCatching { ciq.shutdown(this) }
        }
        connected.clear()
        sdkReady = false
        bridgeState.update { GarminBridgeStatus(running = false) }
        super.onDestroy()
    }

    // --- Connect IQ lifecycle -------------------------------------------------------------------

    private fun initConnectIQ() {
        val ciq = ConnectIQ.getInstance(this, IQConnectType.WIRELESS)
        connectIQ = ciq
        // autoUI = false: never let the SDK launch its own activities from a background service.
        ciq.initialize(this, false, object : ConnectIQListener {
            override fun onSdkReady() {
                sdkReady = true
                bridgeState.update { it.copy(sdkReady = true, error = null) }
                refreshDevices()
            }

            override fun onInitializeError(status: IQSdkErrorStatus) {
                sdkReady = false
                bridgeState.update { it.copy(sdkReady = false, error = describe(status)) }
            }

            override fun onSdkShutDown() {
                sdkReady = false
            }
        })
    }

    private fun refreshDevices() {
        val ciq = connectIQ ?: return
        val devices = runCatching { ciq.connectedDevices }.getOrNull().orEmpty()
        connected.clear()
        connected.addAll(devices)
        val primary = devices.firstOrNull()
        bridgeState.update {
            it.copy(
                deviceName = primary?.friendlyName ?: it.deviceName,
                connected = devices.isNotEmpty(),
            )
        }
        for (device in devices) {
            runCatching { ciq.registerForDeviceEvents(device, deviceListener) }
            registerAppEvents(device)
            checkWatchAppInstalled(device)
        }
        if (devices.isNotEmpty()) pushState(primary)
    }

    private val deviceListener = ConnectIQ.IQDeviceEventListener { device, status ->
        val isConnected = status == IQDevice.IQDeviceStatus.CONNECTED
        connected.removeAll { it.deviceIdentifier == device.deviceIdentifier }
        if (isConnected) {
            connected.add(device)
            registerAppEvents(device)
            checkWatchAppInstalled(device)
        }
        bridgeState.update {
            it.copy(
                connected = connected.isNotEmpty(),
                deviceName = device.friendlyName ?: it.deviceName,
                watchAppInstalled = if (isConnected) it.watchAppInstalled else null,
            )
        }
        if (isConnected) pushState(device)
    }

    private fun registerAppEvents(device: IQDevice) {
        val ciq = connectIQ ?: return
        runCatching {
            ciq.registerForAppEvents(device, watchApp) { fromDevice, _, message, _ ->
                onWatchMessage(fromDevice, message)
            }
        }
    }

    private fun checkWatchAppInstalled(device: IQDevice) {
        val ciq = connectIQ ?: return
        runCatching {
            ciq.getApplicationInfo(
                GarminProtocol.WATCH_APP_ID,
                device,
                object : ConnectIQ.IQApplicationInfoListener {
                    override fun onApplicationInfoReceived(app: IQApp?) {
                        bridgeState.update { it.copy(watchAppInstalled = true) }
                    }

                    override fun onApplicationNotInstalled(applicationId: String?) {
                        bridgeState.update { it.copy(watchAppInstalled = false) }
                    }
                },
            )
        }
    }

    // --- Messaging ------------------------------------------------------------------------------

    private fun onWatchMessage(device: IQDevice, message: List<Any>?) {
        val payload = message?.firstOrNull() as? Map<*, *> ?: return
        when (payload[GarminProtocol.KEY_TYPE]?.toString()) {
            GarminProtocol.TYPE_HELLO -> pushState(device)
            GarminProtocol.TYPE_ACTIVATE -> {
                val code = payload[GarminProtocol.KEY_CODE]?.toString().orEmpty()
                activate(device, code)
            }
        }
    }

    private fun activate(device: IQDevice, rawCode: String) {
        val code = rawCode.filterNot(Char::isWhitespace)
        if (code.isBlank()) {
            reply(device, code, ok = false, message = "Empty code")
            return
        }
        scope.launch {
            val ticket = resolveTicket()
            if (ticket == null) {
                reply(device, code, ok = false, message = "No ticket")
                publishResult(false, "Нет купленного билета")
                return@launch
            }
            val saved = runCatching { numbersRepo.add(code) }.getOrNull()
            runCatching {
                ticketsRepo.registerExistingTicket(ticketId = ticket.id, vehicleNumber = code)
            }.onSuccess { registration ->
                if (saved != null) {
                    runCatching { numbersRepo.markRegistered(saved.id, registration.registeredAtEpochMs) }
                }
                // Watch text stays Latin (eng device fonts lack Cyrillic); phone UI keeps Russian.
                reply(device, code, ok = true, message = "OK")
                publishResult(true, "Код $code · ${ticket.name}")
            }.onFailure { failure ->
                reply(device, code, ok = false, message = watchError(failure))
                publishResult(false, registrationError(failure))
            }
        }
    }

    /** Prefer the explicitly armed ticket; otherwise fall back to the first active Mobilly ticket. */
    private suspend fun resolveTicket(): ResolvedTicket? {
        armedStore.load()?.takeIf { it.ticketId.isNotBlank() }?.let {
            return ResolvedTicket(it.ticketId, it.ticketName)
        }
        val active = runCatching { ticketsRepo.activeTickets() }.getOrNull() ?: return null
        return active.tickets
            .firstOrNull { it.expired != true && !it.id.isNullOrBlank() }
            ?.let { ResolvedTicket(it.id!!, it.name ?: "Mobilly") }
    }

    private fun pushStateToAll() {
        for (device in connected) pushState(device)
    }

    private fun pushState(device: IQDevice?) {
        device ?: return
        scope.launch {
            val armed = armedStore.load()
            val recent = runCatching { numbersRepo.numbers.first() }.getOrDefault(emptyList())
                .map { it.number }
                .distinct()
                .take(GarminProtocol.RECENT_LIMIT)
            val ticket = resolveTicket()
            bridgeState.update {
                it.copy(armedTicket = ticket?.name, armedCode = armed?.code?.takeIf(String::isNotBlank))
            }
            val data = hashMapOf<String, Any>(
                GarminProtocol.KEY_TYPE to GarminProtocol.TYPE_STATE,
                GarminProtocol.KEY_READY to (ticket != null),
                GarminProtocol.KEY_TICKET to (ticket?.name ?: armed?.ticketName ?: ""),
                GarminProtocol.KEY_ARMED_CODE to (armed?.code ?: ""),
                GarminProtocol.KEY_RECENT to ArrayList(recent),
            )
            send(device, data)
        }
    }

    private fun reply(device: IQDevice, code: String, ok: Boolean, message: String) {
        send(
            device,
            hashMapOf(
                GarminProtocol.KEY_TYPE to GarminProtocol.TYPE_RESULT,
                GarminProtocol.KEY_OK to ok,
                GarminProtocol.KEY_CODE to code,
                GarminProtocol.KEY_MESSAGE to message,
            ),
        )
    }

    private fun send(device: IQDevice, data: Map<String, Any>) {
        val ciq = connectIQ ?: return
        try {
            ciq.sendMessage(device, watchApp, data) { _, _, _ -> /* delivery status ignored */ }
        } catch (_: InvalidStateException) {
        } catch (_: ServiceUnavailableException) {
        }
    }

    private fun publishResult(ok: Boolean, text: String) {
        bridgeState.update { it.copy(lastResult = text, lastResultOk = ok) }
    }

    // --- Helpers --------------------------------------------------------------------------------

    private fun registrationError(error: Throwable): String = when (error) {
        is IOException -> "Нет связи. Проверь в Mobilly"
        is HttpException -> when (error.code()) {
            401, 403 -> "Сессия Mobilly истекла"
            409 -> "Уже зарегистрирован"
            else -> "Ошибка Mobilly ${error.code()}"
        }
        is IllegalArgumentException, is IllegalStateException -> error.message ?: "Не удалось"
        else -> "Не удалось зарегистрировать"
    }

    /** Short Latin status for the watch (eng device fonts have no Cyrillic glyphs). */
    private fun watchError(error: Throwable): String = when (error) {
        is IOException -> "No network"
        is HttpException -> when (error.code()) {
            401, 403 -> "Session expired"
            409 -> "Already active"
            else -> "Mobilly ${error.code()}"
        }
        else -> "Failed"
    }

    // Match on name() so a future SDK enum rename can never turn this into a compile error.
    private fun describe(status: IQSdkErrorStatus): String = when (status.name) {
        "GCM_NOT_INSTALLED" -> "Установи Garmin Connect на телефон"
        "GCM_UPGRADE_NEEDED" -> "Обнови Garmin Connect"
        "SERVICE_ERROR" -> "Garmin Connect недоступен"
        else -> "Не удалось запустить мост Garmin"
    }

    private fun startInForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Мост с часами Garmin",
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = "Позволяет активировать билет с часов" }
            manager.createNotificationChannel(channel)
        }
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Часы могут активировать билет")
            .setContentText("Мост Garmin активен")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private data class ResolvedTicket(val id: String, val name: String)

    companion object {
        private const val CHANNEL_ID = "garmin_bridge"
        private const val NOTIFICATION_ID = 4711
        const val ACTION_PUSH_STATE = "com.transit.saver.garmin.PUSH_STATE"

        fun start(context: Context) {
            val intent = Intent(context, GarminBridgeService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GarminBridgeService::class.java))
        }

        /** Ask the running service to re-send the armed state to the watch (after arming changed). */
        fun pushState(context: Context) {
            val intent = Intent(context, GarminBridgeService::class.java).setAction(ACTION_PUSH_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
