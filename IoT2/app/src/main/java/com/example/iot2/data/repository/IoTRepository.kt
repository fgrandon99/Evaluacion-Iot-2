package com.example.iot2.data.repository

import android.content.Context
import com.example.iot2.data.model.BluetoothDeviceInfo
import com.example.iot2.data.model.ConnectionState
import com.example.iot2.data.model.ConnectionTransport
import com.example.iot2.data.model.HistoryEntry
import com.example.iot2.data.model.IoTDeviceState
import com.example.iot2.data.model.LightChangeSource
import com.example.iot2.data.model.PirSensorState
import com.example.iot2.data.remote.Esp32BluetoothClient
import com.example.iot2.data.remote.Esp32Status
import com.example.iot2.data.remote.Esp32WifiClient
import com.example.iot2.data.remote.FirestoreIoTDataSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

interface IoTRepository {
    val deviceState: StateFlow<IoTDeviceState>
    val history: StateFlow<List<HistoryEntry>>
    val pairedBluetoothDevices: StateFlow<List<BluetoothDeviceInfo>>
    val discoveredBluetoothDevices: StateFlow<List<BluetoothDeviceInfo>>
    val isScanningBluetooth: StateFlow<Boolean>
    val savedWifiHost: StateFlow<String>
    val savedBluetoothAddress: StateFlow<String?>

    fun startCloudSync()
    fun stopCloudSync()
    fun refreshPairedBluetoothDevices(): Result<List<BluetoothDeviceInfo>>
    fun startBluetoothDiscovery()
    fun stopBluetoothDiscovery()
    fun hasBluetoothConnectPermission(): Boolean
    fun hasBluetoothScanPermission(): Boolean
    fun isBluetoothEnabled(): Boolean

    fun connectBluetooth(address: String)
    fun connectWifi(host: String)
    fun enableSimulatedMode()
    fun disconnect()

    fun setLightState(turnOn: Boolean, source: LightChangeSource = LightChangeSource.MANUAL)
    fun toggleConnectionSimulation()
    fun togglePirSensorActive()
    fun triggerMotionSimulation(detected: Boolean)
    fun clearHistory()
    fun clearStatusNote()
}

class HybridIoTRepository(
    context: Context,
    private val authRepository: AuthRepository
) : IoTRepository {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val bluetoothClient = Esp32BluetoothClient(appContext)
    private val wifiClient = Esp32WifiClient()
    private val firestoreDataSource = FirestoreIoTDataSource(appContext)

    private val idGenerator = AtomicLong(System.currentTimeMillis())

    private var btConnectJob: Job? = null
    private var wifiPollingJob: Job? = null
    private var cloudDeviceJob: Job? = null
    private var cloudHistoryJob: Job? = null

    @Volatile
    private var lastLocalWriteMillis: Long = 0L

    @Volatile
    private var suppressNextEchoLightUntilMillis: Long = 0L

    private val _pairedBluetoothDevices = MutableStateFlow<List<BluetoothDeviceInfo>>(emptyList())
    override val pairedBluetoothDevices: StateFlow<List<BluetoothDeviceInfo>> =
        _pairedBluetoothDevices.asStateFlow()

    private val _discoveredBluetoothDevices = MutableStateFlow<List<BluetoothDeviceInfo>>(emptyList())
    override val discoveredBluetoothDevices: StateFlow<List<BluetoothDeviceInfo>> =
        _discoveredBluetoothDevices.asStateFlow()

    private val _isScanningBluetooth = MutableStateFlow(false)
    override val isScanningBluetooth: StateFlow<Boolean> = _isScanningBluetooth.asStateFlow()

    private val _savedWifiHost = MutableStateFlow(
        prefs.getString(KEY_WIFI_HOST, DEFAULT_WIFI_HOST) ?: DEFAULT_WIFI_HOST
    )
    override val savedWifiHost: StateFlow<String> = _savedWifiHost.asStateFlow()

    private val _savedBluetoothAddress = MutableStateFlow(
        prefs.getString(KEY_BT_ADDRESS, null)
    )
    override val savedBluetoothAddress: StateFlow<String?> = _savedBluetoothAddress.asStateFlow()

    private val _deviceState = MutableStateFlow(
        IoTDeviceState(
            isLightOn = false,
            connectionState = ConnectionState.DISCONNECTED,
            transport = ConnectionTransport.NONE,
            esp32IpAddress = prefs.getString(KEY_WIFI_HOST, null),
            statusNote = "Conecta tu ESP32 por Bluetooth o Wi-Fi"
        )
    )
    override val deviceState: StateFlow<IoTDeviceState> = _deviceState.asStateFlow()

    private val _history = MutableStateFlow<List<HistoryEntry>>(emptyList())
    override val history: StateFlow<List<HistoryEntry>> = _history.asStateFlow()

    override fun startCloudSync() {
        if (cloudDeviceJob != null || cloudHistoryJob != null) return

        // Registrar o actualizar el documento del dispositivo al iniciar sesión
        syncStateToFirestore()

        cloudDeviceJob = scope.launch {
            firestoreDataSource.observeDeviceState(
                onError = { err ->
                    _deviceState.update {
                        it.copy(
                            isFirebaseSynced = false,
                            firebaseStatusNote = formatFirestoreError(err)
                        )
                    }
                }
            ).collect { snapshot ->
                if (snapshot == null) return@collect

                _deviceState.update { current ->
                    val shouldUpdateIp = !snapshot.esp32IpAddress.isNullOrBlank() &&
                        current.esp32IpAddress.isNullOrBlank()
                    current.copy(
                        esp32IpAddress = if (shouldUpdateIp) snapshot.esp32IpAddress else current.esp32IpAddress,
                        isFirebaseSynced = true,
                        firebaseStatusNote = "Firestore sincronizado en tiempo real (iot2-2e407)"
                    )
                }

                if (!snapshot.esp32IpAddress.isNullOrBlank() &&
                    _savedWifiHost.value == DEFAULT_WIFI_HOST
                ) {
                    _savedWifiHost.value = snapshot.esp32IpAddress
                }

                // Si hubo un cambio remoto más reciente (por ejemplo desde la consola de Firebase o desde otro celular)
                val isRemoteNewer = snapshot.lastUpdatedMillis > lastLocalWriteMillis + 1200L
                if (isRemoteNewer) {
                    val current = _deviceState.value
                    val lightChanged = current.isLightOn != snapshot.isLightOn
                    _deviceState.update {
                        it.copy(
                            isLightOn = snapshot.isLightOn,
                            pirSensorState = snapshot.pirSensorState,
                            motionDetected = snapshot.motionDetected,
                            lastChangeSource = snapshot.lastChangeSource,
                            lastUpdatedMillis = snapshot.lastUpdatedMillis,
                            isFirebaseSynced = true,
                            firebaseStatusNote = "Firestore sincronizado en tiempo real (iot2-2e407)"
                        )
                    }

                    // Reenviar orden al ESP32 si está conectado por Bluetooth o Wi-Fi
                    if (lightChanged && current.connectionState == ConnectionState.CONNECTED_HARDWARE) {
                        sendLightCommandToHardware(snapshot.isLightOn, current.transport)
                    }
                }
            }
        }

        cloudHistoryJob = scope.launch {
            firestoreDataSource.observeHistory(
                onError = { err ->
                    _deviceState.update {
                        it.copy(
                            isFirebaseSynced = false,
                            firebaseStatusNote = formatFirestoreError(err)
                        )
                    }
                }
            ).collect { remoteEntries ->
                if (remoteEntries.isNotEmpty() || _deviceState.value.isFirebaseSynced) {
                    _history.value = remoteEntries
                }
            }
        }
    }

    override fun stopCloudSync() {
        cloudDeviceJob?.cancel()
        cloudDeviceJob = null
        cloudHistoryJob?.cancel()
        cloudHistoryJob = null
    }

    override fun refreshPairedBluetoothDevices(): Result<List<BluetoothDeviceInfo>> {
        val result = bluetoothClient.getPairedDevices()
        result.onSuccess { list ->
            _pairedBluetoothDevices.value = list
        }
        return result
    }

    override fun startBluetoothDiscovery() {
        _discoveredBluetoothDevices.value = emptyList()
        _isScanningBluetooth.value = true
        val res = bluetoothClient.startDiscovery(
            onDeviceFound = { found ->
                _discoveredBluetoothDevices.update { current ->
                    val alreadyPaired = _pairedBluetoothDevices.value.any { it.address == found.address }
                    if (alreadyPaired) {
                        current
                    } else {
                        val filtered = current.filterNot { it.address == found.address }
                        (filtered + found).sortedWith(
                            compareByDescending<BluetoothDeviceInfo> { it.isPreferredEsp32 }
                                .thenBy { it.name }
                        )
                    }
                }
            },
            onDiscoveryFinished = {
                _isScanningBluetooth.value = false
            }
        )
        res.onFailure { error ->
            _isScanningBluetooth.value = false
            _deviceState.update {
                it.copy(statusNote = error.message ?: "No se pudo buscar dispositivos Bluetooth")
            }
        }
    }

    override fun stopBluetoothDiscovery() {
        bluetoothClient.stopDiscovery()
        _isScanningBluetooth.value = false
    }

    override fun hasBluetoothConnectPermission(): Boolean = bluetoothClient.hasConnectPermission()

    override fun hasBluetoothScanPermission(): Boolean = bluetoothClient.hasScanPermission()

    override fun isBluetoothEnabled(): Boolean = bluetoothClient.isBluetoothEnabled()

    override fun connectBluetooth(address: String) {
        stopActiveTransport()

        _deviceState.update {
            it.copy(
                connectionState = ConnectionState.CONNECTING,
                transport = ConnectionTransport.BLUETOOTH,
                connectedTarget = address,
                statusNote = "Conectando vía Bluetooth con el ESP32..."
            )
        }

        btConnectJob = scope.launch {
            val result = bluetoothClient.connect(
                address = address,
                scope = scope,
                onStatusReceived = { status ->
                    scope.launch {
                        applyHardwareStatus(status, ConnectionTransport.BLUETOOTH)
                    }
                },
                onDisconnected = { reason ->
                    scope.launch {
                        _deviceState.update { current ->
                            if (current.transport == ConnectionTransport.BLUETOOTH) {
                                current.copy(
                                    connectionState = ConnectionState.DISCONNECTED,
                                    transport = ConnectionTransport.NONE,
                                    motionDetected = false,
                                    statusNote = reason ?: "Bluetooth desconectado",
                                    lastUpdatedMillis = System.currentTimeMillis()
                                )
                            } else {
                                current
                            }
                        }
                        syncStateToFirestore()
                    }
                }
            )

            result.onSuccess { deviceName ->
                prefs.edit().putString(KEY_BT_ADDRESS, address).apply()
                _savedBluetoothAddress.value = address

                _deviceState.update {
                    it.copy(
                        connectionState = ConnectionState.CONNECTED_HARDWARE,
                        transport = ConnectionTransport.BLUETOOTH,
                        connectedTarget = deviceName,
                        statusNote = "Conectado por Bluetooth a $deviceName",
                        lastUpdatedMillis = System.currentTimeMillis()
                    )
                }
                syncStateToFirestore()
            }.onFailure { error ->
                _deviceState.update {
                    it.copy(
                        connectionState = ConnectionState.DISCONNECTED,
                        transport = ConnectionTransport.NONE,
                        connectedTarget = null,
                        statusNote = error.message ?: "No se pudo conectar por Bluetooth",
                        lastUpdatedMillis = System.currentTimeMillis()
                    )
                }
            }
        }
    }

    override fun connectWifi(host: String) {
        val normalized = wifiClient.normalizeHost(host)
        if (normalized.isEmpty()) {
            _deviceState.update {
                it.copy(statusNote = "Ingresa una IP válida del ESP32 (ej. 192.168.1.50)")
            }
            return
        }

        stopActiveTransport()

        _deviceState.update {
            it.copy(
                connectionState = ConnectionState.CONNECTING,
                transport = ConnectionTransport.WIFI,
                connectedTarget = normalized,
                statusNote = "Conectando por Wi-Fi a $normalized..."
            )
        }

        scope.launch {
            val result = wifiClient.fetchStatus(normalized)
            result.onSuccess { initialStatus ->
                val resolvedIp = initialStatus.ipAddress ?: normalized
                prefs.edit().putString(KEY_WIFI_HOST, normalized).apply()
                _savedWifiHost.value = normalized

                _deviceState.update {
                    it.copy(
                        connectionState = ConnectionState.CONNECTED_HARDWARE,
                        transport = ConnectionTransport.WIFI,
                        connectedTarget = normalized,
                        esp32IpAddress = resolvedIp,
                        statusNote = "Conectado por Wi-Fi a $normalized",
                        lastUpdatedMillis = System.currentTimeMillis()
                    )
                }
                applyHardwareStatus(initialStatus, ConnectionTransport.WIFI)
                startWifiPolling(normalized)
            }.onFailure { error ->
                _deviceState.update {
                    it.copy(
                        connectionState = ConnectionState.DISCONNECTED,
                        transport = ConnectionTransport.NONE,
                        connectedTarget = null,
                        statusNote = error.message ?: "Error al conectar por Wi-Fi",
                        lastUpdatedMillis = System.currentTimeMillis()
                    )
                }
            }
        }
    }

    private fun startWifiPolling(host: String) {
        wifiPollingJob?.cancel()
        wifiPollingJob = scope.launch {
            var consecutiveErrors = 0
            while (isActive) {
                delay(WIFI_POLL_INTERVAL_MS)
                val current = _deviceState.value
                if (current.connectionState != ConnectionState.CONNECTED_HARDWARE ||
                    current.transport != ConnectionTransport.WIFI
                ) {
                    break
                }

                val statusResult = wifiClient.fetchStatus(host)
                statusResult.onSuccess { status ->
                    consecutiveErrors = 0
                    applyHardwareStatus(status, ConnectionTransport.WIFI)
                }.onFailure {
                    consecutiveErrors++
                    if (consecutiveErrors >= 3) {
                        _deviceState.update {
                            it.copy(
                                connectionState = ConnectionState.DISCONNECTED,
                                transport = ConnectionTransport.NONE,
                                motionDetected = false,
                                statusNote = "Se perdió la conexión Wi-Fi con $host",
                                lastUpdatedMillis = System.currentTimeMillis()
                            )
                        }
                        syncStateToFirestore()
                        break
                    }
                }
            }
        }
    }

    override fun enableSimulatedMode() {
        stopActiveTransport()
        val now = System.currentTimeMillis()
        _deviceState.update {
            it.copy(
                connectionState = ConnectionState.CONNECTED_SIMULATED,
                transport = ConnectionTransport.SIMULATED,
                connectedTarget = "Simulador local",
                statusNote = "Modo simulado activo (conecta BT o Wi-Fi para controlar el ESP32 real)",
                lastUpdatedMillis = now
            )
        }
        syncStateToFirestore()
    }

    override fun disconnect() {
        stopActiveTransport()
        val now = System.currentTimeMillis()
        _deviceState.update {
            it.copy(
                connectionState = ConnectionState.DISCONNECTED,
                transport = ConnectionTransport.NONE,
                connectedTarget = null,
                motionDetected = false,
                statusNote = "Desconectado del prototipo",
                lastUpdatedMillis = now
            )
        }
        syncStateToFirestore()
    }

    override fun toggleConnectionSimulation() {
        val current = _deviceState.value
        if (current.connectionState != ConnectionState.DISCONNECTED) {
            disconnect()
            return
        }

        // Reconectar con el último método usado si existe, o modo simulado
        val lastBt = _savedBluetoothAddress.value
        if (!lastBt.isNullOrBlank() && bluetoothClient.hasConnectPermission() && bluetoothClient.isBluetoothEnabled()) {
            connectBluetooth(lastBt)
        } else {
            enableSimulatedMode()
        }
    }

    override fun setLightState(turnOn: Boolean, source: LightChangeSource) {
        val current = _deviceState.value
        if (current.connectionState == ConnectionState.DISCONNECTED ||
            current.connectionState == ConnectionState.CONNECTING
        ) {
            _deviceState.update {
                it.copy(statusNote = "Conecta el ESP32 por Bluetooth o Wi-Fi antes de enviar comandos.")
            }
            return
        }

        val now = System.currentTimeMillis()
        suppressNextEchoLightUntilMillis = now + 1200L

        when (current.transport) {
            ConnectionTransport.BLUETOOTH -> {
                scope.launch {
                    val cmd = if (turnOn) "ON" else "OFF"
                    val sendResult = bluetoothClient.sendCommand(cmd)
                    sendResult.onSuccess {
                        recordLightTransition(
                            turnOn = turnOn,
                            source = source,
                            pirState = if (source == LightChangeSource.MANUAL &&
                                current.pirSensorState == PirSensorState.ACTIVE
                            ) {
                                PirSensorState.STANDBY
                            } else {
                                current.pirSensorState
                            },
                            note = "Comando $cmd enviado por Bluetooth"
                        )
                    }.onFailure { error ->
                        _deviceState.update {
                            it.copy(
                                connectionState = ConnectionState.DISCONNECTED,
                                transport = ConnectionTransport.NONE,
                                statusNote = error.message ?: "Error enviando comando Bluetooth"
                            )
                        }
                    }
                }
            }

            ConnectionTransport.WIFI -> {
                val host = current.connectedTarget ?: _savedWifiHost.value
                scope.launch {
                    val endpoint = if (turnOn) "on" else "off"
                    val result = wifiClient.sendCommand(host, endpoint)
                    result.onSuccess { status ->
                        recordLightTransition(
                            turnOn = status.isLightOn,
                            source = source,
                            pirState = status.pirSensorState,
                            note = "Comando ${endpoint.uppercase()} enviado por Wi-Fi"
                        )
                    }.onFailure { error ->
                        _deviceState.update {
                            it.copy(statusNote = error.message ?: "Error enviando comando por Wi-Fi")
                        }
                    }
                }
            }

            ConnectionTransport.SIMULATED -> {
                recordLightTransition(
                    turnOn = turnOn,
                    source = source,
                    pirState = current.pirSensorState,
                    note = null
                )
            }

            ConnectionTransport.NONE -> Unit
        }
    }

    override fun togglePirSensorActive() {
        val current = _deviceState.value
        val nextPir = when (current.pirSensorState) {
            PirSensorState.ACTIVE -> PirSensorState.STANDBY
            PirSensorState.STANDBY -> PirSensorState.INACTIVE
            PirSensorState.INACTIVE -> PirSensorState.ACTIVE
        }

        val now = System.currentTimeMillis()

        when (current.transport) {
            ConnectionTransport.BLUETOOTH -> {
                scope.launch {
                    bluetoothClient.sendCommand("PIR:${nextPir.name}")
                }
            }

            ConnectionTransport.WIFI -> {
                val host = current.connectedTarget ?: _savedWifiHost.value
                scope.launch {
                    wifiClient.sendCommand(host, "pir?estado=${nextPir.name}")
                }
            }

            ConnectionTransport.SIMULATED,
            ConnectionTransport.NONE -> Unit
        }

        _deviceState.update {
            it.copy(
                pirSensorState = nextPir,
                motionDetected = if (nextPir == PirSensorState.ACTIVE) it.motionDetected else false,
                lastUpdatedMillis = now
            )
        }
        syncStateToFirestore()
    }

    override fun triggerMotionSimulation(detected: Boolean) {
        val current = _deviceState.value
        if (current.connectionState != ConnectionState.CONNECTED_SIMULATED ||
            current.pirSensorState != PirSensorState.ACTIVE
        ) {
            return
        }

        val timestamp = System.currentTimeMillis()
        _deviceState.update {
            it.copy(
                motionDetected = detected,
                lastUpdatedMillis = timestamp
            )
        }

        if (detected && !current.isLightOn) {
            setLightState(turnOn = true, source = LightChangeSource.PIR_SENSOR)
        } else {
            syncStateToFirestore()
        }
    }

    override fun clearHistory() {
        _history.value = emptyList()
        scope.launch {
            firestoreDataSource.clearHistory()
        }
    }

    override fun clearStatusNote() {
        _deviceState.update { it.copy(statusNote = null) }
    }

    private fun applyHardwareStatus(status: Esp32Status, transport: ConnectionTransport) {
        val previous = _deviceState.value
        val now = System.currentTimeMillis()

        if (!status.ipAddress.isNullOrBlank()) {
            prefs.edit().putString(KEY_WIFI_HOST, status.ipAddress).apply()
            _savedWifiHost.value = status.ipAddress
        }

        val lightChanged = previous.isLightOn != status.isLightOn
        val shouldSuppressEcho = now < suppressNextEchoLightUntilMillis

        val inferredSource = when {
            status.isAutoMode && status.motionDetected -> LightChangeSource.PIR_SENSOR
            status.isAutoMode && !status.isLightOn -> LightChangeSource.PIR_SENSOR
            shouldSuppressEcho -> previous.lastChangeSource
            else -> LightChangeSource.MANUAL
        }

        _deviceState.update {
            it.copy(
                isLightOn = status.isLightOn,
                connectionState = ConnectionState.CONNECTED_HARDWARE,
                transport = transport,
                pirSensorState = status.pirSensorState,
                motionDetected = status.motionDetected,
                esp32IpAddress = status.ipAddress ?: it.esp32IpAddress,
                lastChangeSource = if (lightChanged) inferredSource else it.lastChangeSource,
                lastUpdatedMillis = now
            )
        }

        if (lightChanged && !shouldSuppressEcho) {
            appendHistoryEntry(
                isLightOn = status.isLightOn,
                source = inferredSource,
                timestamp = now
            )
            syncStateToFirestore()
        } else if (previous.motionDetected != status.motionDetected ||
            previous.pirSensorState != status.pirSensorState ||
            previous.esp32IpAddress != status.ipAddress
        ) {
            syncStateToFirestore()
        }
    }

    private fun recordLightTransition(
        turnOn: Boolean,
        source: LightChangeSource,
        pirState: PirSensorState,
        note: String?
    ) {
        val now = System.currentTimeMillis()
        val previous = _deviceState.value
        val changed = previous.isLightOn != turnOn

        _deviceState.update {
            it.copy(
                isLightOn = turnOn,
                pirSensorState = pirState,
                lastChangeSource = source,
                lastUpdatedMillis = now,
                statusNote = note ?: it.statusNote
            )
        }

        if (changed) {
            appendHistoryEntry(isLightOn = turnOn, source = source, timestamp = now)
        }
        syncStateToFirestore()
    }

    private fun appendHistoryEntry(
        isLightOn: Boolean,
        source: LightChangeSource,
        timestamp: Long
    ) {
        val entry = HistoryEntry(
            id = idGenerator.incrementAndGet(),
            isLightOn = isLightOn,
            timestampMillis = timestamp,
            source = source
        )
        _history.update { listOf(entry) + it }

        val transportLabel = _deviceState.value.transport.name
        val user = authRepository.currentUserIdentifier()
        lastLocalWriteMillis = timestamp
        scope.launch {
            val result = firestoreDataSource.addHistoryEntry(entry, user, transportLabel)
            result.onSuccess {
                _deviceState.update {
                    it.copy(
                        isFirebaseSynced = true,
                        firebaseStatusNote = "Firestore sincronizado en tiempo real (iot2-2e407)"
                    )
                }
            }.onFailure { err ->
                _deviceState.update {
                    it.copy(
                        isFirebaseSynced = false,
                        firebaseStatusNote = formatFirestoreError(err.message)
                    )
                }
            }
        }
    }

    private fun syncStateToFirestore() {
        val snapshot = _deviceState.value
        val user = authRepository.currentUserIdentifier()
        lastLocalWriteMillis = System.currentTimeMillis()
        scope.launch {
            val result = firestoreDataSource.saveDeviceState(snapshot, user)
            result.onSuccess {
                _deviceState.update {
                    it.copy(
                        isFirebaseSynced = true,
                        firebaseStatusNote = "Firestore sincronizado en tiempo real (iot2-2e407)"
                    )
                }
            }.onFailure { err ->
                _deviceState.update {
                    it.copy(
                        isFirebaseSynced = false,
                        firebaseStatusNote = formatFirestoreError(err.message)
                    )
                }
            }
        }
    }

    private fun formatFirestoreError(raw: String?): String {
        val msg = raw.orEmpty()
        return if (msg.contains("PERMISSION_DENIED", ignoreCase = true)) {
            "Firestore: permiso denegado (publica las reglas de firestore.rules en Firebase)"
        } else if (msg.isNotBlank()) {
            "Firestore: $msg"
        } else {
            "Firestore: error de sincronización"
        }
    }

    private fun sendLightCommandToHardware(turnOn: Boolean, transport: ConnectionTransport) {
        scope.launch {
            when (transport) {
                ConnectionTransport.BLUETOOTH -> {
                    bluetoothClient.sendCommand(if (turnOn) "ON" else "OFF")
                }

                ConnectionTransport.WIFI -> {
                    val host = _deviceState.value.connectedTarget ?: _savedWifiHost.value
                    wifiClient.sendCommand(host, if (turnOn) "on" else "off")
                }

                ConnectionTransport.SIMULATED,
                ConnectionTransport.NONE -> Unit
            }
        }
    }

    private fun stopActiveTransport() {
        btConnectJob?.cancel()
        btConnectJob = null
        wifiPollingJob?.cancel()
        wifiPollingJob = null
        bluetoothClient.disconnect()
    }

    companion object {
        private const val PREFS_NAME = "iot2_connection_prefs"
        private const val KEY_BT_ADDRESS = "last_bt_address"
        private const val KEY_WIFI_HOST = "last_wifi_host"
        private const val DEFAULT_WIFI_HOST = "luzinteligente.local"
        private const val WIFI_POLL_INTERVAL_MS = 1500L
    }
}
