package com.example.iot2.data.remote

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.iot2.data.model.BluetoothDeviceInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.UUID

class Esp32BluetoothClient(context: Context) {

    private val appContext = context.applicationContext
    private val bluetoothManager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private var socket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    private var readerJob: Job? = null
    private var discoveryReceiver: BroadcastReceiver? = null

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun isBluetoothAvailable(): Boolean = bluetoothAdapter != null

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun getPairedDevices(): Result<List<BluetoothDeviceInfo>> {
        val adapter = bluetoothAdapter
            ?: return Result.failure(IllegalStateException("Este teléfono no tiene adaptador Bluetooth."))
        if (!hasConnectPermission()) {
            return Result.failure(SecurityException("Falta el permiso de Bluetooth para listar dispositivos."))
        }
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Enciende el Bluetooth del teléfono para continuar."))
        }

        val devices = adapter.bondedDevices.orEmpty()
            .filter { device ->
                val name = device.name.orEmpty()
                device.type != BluetoothDevice.DEVICE_TYPE_LE || isLikelyEsp32(name)
            }
            .map { device ->
                val displayName = device.name?.takeIf { it.isNotBlank() } ?: "Dispositivo (${device.address})"
                BluetoothDeviceInfo(
                    name = displayName,
                    address = device.address,
                    isPreferredEsp32 = isLikelyEsp32(displayName)
                )
            }
            .sortedWith(compareByDescending<BluetoothDeviceInfo> { it.isPreferredEsp32 }.thenBy { it.name })

        Log.d(TAG, "Dispositivos emparejados encontrados: ${devices.size}")
        return Result.success(devices)
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery(
        onDeviceFound: (BluetoothDeviceInfo) -> Unit,
        onDiscoveryFinished: () -> Unit
    ): Result<Unit> {
        val adapter = bluetoothAdapter
            ?: return Result.failure(IllegalStateException("Bluetooth no disponible."))
        if (!hasConnectPermission() || !hasScanPermission()) {
            return Result.failure(SecurityException("Falta permiso de búsqueda Bluetooth."))
        }
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("El Bluetooth está apagado."))
        }

        stopDiscovery()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND,
                    BluetoothDevice.ACTION_NAME_CHANGED -> {
                        @Suppress("DEPRECATION")
                        val device: BluetoothDevice? =
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                intent.getParcelableExtra(
                                    BluetoothDevice.EXTRA_DEVICE,
                                    BluetoothDevice::class.java
                                )
                            } else {
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                            }
                        if (device != null && hasConnectPermission()) {
                            val extraName = intent.getStringExtra(BluetoothDevice.EXTRA_NAME)
                            val rawName = extraName?.takeIf { it.isNotBlank() }
                                ?: device.name?.takeIf { it.isNotBlank() }

                            // Ignorar únicamente beacons BLE sin nombre que no sean ESP32
                            if (device.type == BluetoothDevice.DEVICE_TYPE_LE &&
                                rawName != null &&
                                !isLikelyEsp32(rawName)
                            ) {
                                return
                            }
                            if (device.type == BluetoothDevice.DEVICE_TYPE_LE && rawName == null) {
                                return
                            }

                            val resolvedName = rawName ?: "Dispositivo (${device.address})"
                            Log.d(
                                TAG,
                                "Descubierto: $resolvedName [${device.address}] type=${device.type} bond=${device.bondState}"
                            )
                            onDeviceFound(
                                BluetoothDeviceInfo(
                                    name = resolvedName,
                                    address = device.address,
                                    isPreferredEsp32 = isLikelyEsp32(resolvedName)
                                )
                            )
                        }
                    }

                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        Log.d(TAG, "Búsqueda Bluetooth finalizada")
                        stopDiscovery()
                        onDiscoveryFinished()
                    }
                }
            }
        }

        discoveryReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_NAME_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )

        if (adapter.isDiscovering) {
            adapter.cancelDiscovery()
        }
        val started = adapter.startDiscovery()
        Log.d(TAG, "startDiscovery() = $started")
        if (!started) {
            stopDiscovery()
            return Result.failure(
                IllegalStateException(
                    "No se pudo iniciar la búsqueda Bluetooth. Verifica que el Bluetooth y la Ubicación estén activos."
                )
            )
        }
        return Result.success(Unit)
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        val receiver = discoveryReceiver
        discoveryReceiver = null
        if (receiver != null) {
            try {
                appContext.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
            }
        }
        try {
            if (hasScanPermission() && bluetoothAdapter?.isDiscovering == true) {
                bluetoothAdapter?.cancelDiscovery()
            }
        } catch (_: SecurityException) {
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun connect(
        address: String,
        scope: CoroutineScope,
        onStatusReceived: (Esp32Status) -> Unit,
        onDisconnected: (String?) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val adapter = bluetoothAdapter
            ?: return@withContext Result.failure(IllegalStateException("Bluetooth no disponible en este equipo."))
        if (!hasConnectPermission()) {
            return@withContext Result.failure(SecurityException("Permiso de Bluetooth requerido."))
        }
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IllegalStateException("El Bluetooth está apagado."))
        }

        stopDiscovery()
        try {
            if (hasScanPermission() && adapter.isDiscovering) {
                adapter.cancelDiscovery()
                delay(150)
            }
        } catch (_: SecurityException) {
        }

        disconnectInternal()

        val device: BluetoothDevice = try {
            adapter.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            return@withContext Result.failure(IllegalArgumentException("Dirección Bluetooth inválida: $address"))
        }

        val deviceLabel = device.name?.takeIf { it.isNotBlank() } ?: address
        val attemptErrors = mutableListOf<String>()
        Log.d(
            TAG,
            "Intentando conectar a $deviceLabel [$address] type=${device.type} bond=${device.bondState}"
        )

        // Si está en proceso de emparejamiento en curso, esperar a que termine antes de abrir RFCOMM
        if (device.bondState == BluetoothDevice.BOND_BONDING) {
            awaitBondState(device, timeoutMs = 12_000L)
        }

        var connectedSocket: BluetoothSocket? = null

        if (device.bondState == BluetoothDevice.BOND_BONDED) {
            connectedSocket = tryStrategiesForBondedDevice(device, attemptErrors)
        } else {
            // Sin emparejar aún: intentar primero conexión insegura (evita colisión con popup),
            // y si falla, solicitar emparejamiento (createBond) y reintentar canales seguros.
            connectedSocket =
                tryConnectSocket(attemptErrors, "SPP inseguro (sin vincular)") {
                    device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
                }
                    ?: tryConnectSocket(attemptErrors, "Canal 1 inseguro") {
                        createRfcommByReflection(device, channel = 1, secure = false)
                    }

            if (connectedSocket == null) {
                val bonded = requestBondAndAwait(device)
                if (bonded) {
                    delay(300)
                    connectedSocket = tryStrategiesForBondedDevice(device, attemptErrors)
                } else {
                    attemptErrors.add("Emparejamiento no completado o rechazado")
                }
            }
        }

        if (connectedSocket == null) {
            val summary = attemptErrors.distinct().takeLast(2).joinToString(" | ")
                .ifBlank { "Sin respuesta RFCOMM" }
            Log.e(TAG, "Fallo conexión BT con $deviceLabel [$address]: $summary")
            return@withContext Result.failure(
                IOException(
                    "No se pudo conectar con $deviceLabel ($summary). " +
                        "Verifica que el ESP32 esté encendido, presiona su botón EN/RST si no responde y vuelve a intentar."
                )
            )
        }

        socket = connectedSocket
        outputStream = connectedSocket.outputStream

        readerJob = scope.launch(Dispatchers.IO) {
            try {
                val reader = BufferedReader(InputStreamReader(connectedSocket.inputStream))
                while (isActive && connectedSocket.isConnected) {
                    val line = reader.readLine() ?: break
                    Log.d(TAG, "RX ESP32: $line")
                    Esp32Protocol.parseLine(line)?.let(onStatusReceived)
                }
                if (isActive) {
                    disconnectInternal()
                    onDisconnected("Se cerró la conexión Bluetooth con el ESP32.")
                }
            } catch (e: IOException) {
                Log.w(TAG, "Lectura BT interrumpida: ${e.message}")
                if (isActive) {
                    disconnectInternal()
                    onDisconnected("Conexión Bluetooth perdida con el ESP32.")
                }
            }
        }

        val initialStatusSent = sendCommand("STATUS")
        if (initialStatusSent.isFailure || socket?.isConnected != true) {
            disconnectInternal()
            return@withContext Result.failure(
                IOException("El socket se abrió pero el ESP32 cerró el canal inmediatamente.")
            )
        }

        scope.launch(Dispatchers.IO) {
            delay(500)
            if (socket?.isConnected == true) {
                sendCommand("STATUS")
            }
        }

        Log.d(TAG, "Conectado exitosamente a $deviceLabel [$address]")
        Result.success(deviceLabel)
    }

    @SuppressLint("MissingPermission")
    private suspend fun tryStrategiesForBondedDevice(
        device: BluetoothDevice,
        attemptErrors: MutableList<String>
    ): BluetoothSocket? {
        return tryConnectSocket(attemptErrors, "SPP seguro") {
            device.createRfcommSocketToServiceRecord(SPP_UUID)
        }
            ?: tryConnectSocket(attemptErrors, "SPP inseguro") {
                device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
            }
            ?: tryConnectSocket(attemptErrors, "Canal 1 seguro") {
                createRfcommByReflection(device, channel = 1, secure = true)
            }
            ?: tryConnectSocket(attemptErrors, "Canal 1 inseguro") {
                createRfcommByReflection(device, channel = 1, secure = false)
            }
            ?: tryConnectSocket(attemptErrors, "Canal 2 inseguro") {
                createRfcommByReflection(device, channel = 2, secure = false)
            }
    }

    private fun createRfcommByReflection(
        device: BluetoothDevice,
        channel: Int,
        secure: Boolean
    ): BluetoothSocket {
        val methodName = if (secure) "createRfcommSocket" else "createInsecureRfcommSocket"
        val method = device.javaClass.getMethod(methodName, Int::class.javaPrimitiveType)
        return method.invoke(device, channel) as BluetoothSocket
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestBondAndAwait(device: BluetoothDevice): Boolean {
        if (device.bondState == BluetoothDevice.BOND_BONDED) return true
        val initiated = try {
            device.createBond()
        } catch (_: Exception) {
            false
        }
        if (!initiated && device.bondState != BluetoothDevice.BOND_BONDING) {
            return false
        }
        return awaitBondState(device, timeoutMs = 15_000L)
    }

    @SuppressLint("MissingPermission")
    private suspend fun awaitBondState(device: BluetoothDevice, timeoutMs: Long): Boolean {
        if (device.bondState == BluetoothDevice.BOND_BONDED) return true
        val deferred = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
                @Suppress("DEPRECATION")
                val changedDevice: BluetoothDevice? =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(
                            BluetoothDevice.EXTRA_DEVICE,
                            BluetoothDevice::class.java
                        )
                    } else {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                if (changedDevice?.address != device.address) return
                val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
                Log.d(TAG, "Bond state para ${device.address}: $state")
                if (state == BluetoothDevice.BOND_BONDED) {
                    deferred.complete(true)
                } else if (state == BluetoothDevice.BOND_NONE) {
                    deferred.complete(false)
                }
            }
        }

        ContextCompat.registerReceiver(
            appContext,
            receiver,
            IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED
        )

        return try {
            withTimeoutOrNull(timeoutMs) { deferred.await() }
                ?: (device.bondState == BluetoothDevice.BOND_BONDED)
        } finally {
            try {
                appContext.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun tryConnectSocket(
        errors: MutableList<String>,
        strategyName: String,
        factory: () -> BluetoothSocket
    ): BluetoothSocket? {
        var candidate: BluetoothSocket? = null
        return try {
            candidate = factory()
            candidate.connect()
            Log.d(TAG, "Estrategia '$strategyName' conectada")
            candidate
        } catch (e: Exception) {
            val msg = e.message ?: e.javaClass.simpleName
            Log.w(TAG, "Estrategia '$strategyName' falló: $msg")
            errors.add("$strategyName: $msg")
            try {
                candidate?.close()
            } catch (_: IOException) {
            }
            delay(200)
            null
        }
    }

    suspend fun sendCommand(command: String): Result<Unit> = withContext(Dispatchers.IO) {
        val stream = outputStream
        val currentSocket = socket
        if (stream == null || currentSocket == null || !currentSocket.isConnected) {
            return@withContext Result.failure(IllegalStateException("Sin conexión Bluetooth activa."))
        }
        return@withContext try {
            stream.write("$command\n".toByteArray(Charsets.UTF_8))
            stream.flush()
            Log.d(TAG, "TX ESP32: $command")
            Result.success(Unit)
        } catch (e: IOException) {
            disconnectInternal()
            Result.failure(IOException("Error enviando comando '$command' por Bluetooth.", e))
        }
    }

    fun disconnect() {
        stopDiscovery()
        disconnectInternal()
    }

    private fun disconnectInternal() {
        readerJob?.cancel()
        readerJob = null
        try {
            outputStream?.close()
        } catch (_: IOException) {
        }
        outputStream = null
        try {
            socket?.close()
        } catch (_: IOException) {
        }
        socket = null
    }

    private fun isLikelyEsp32(name: String): Boolean {
        return name.contains("LuzInteligente", ignoreCase = true) ||
            name.contains("ESP32", ignoreCase = true)
    }

    companion object {
        private const val TAG = "Esp32Bluetooth"
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
