package com.example.iot2.data.model

enum class ConnectionState(val label: String, val detail: String) {
    CONNECTED_SIMULATED(
        label = "Modo Simulado",
        detail = "Pruebas locales sin hardware físico"
    ),
    CONNECTED_HARDWARE(
        label = "Conectado · ESP32",
        detail = "Enlace activo con módulo LED y PIR"
    ),
    CONNECTING(
        label = "Conectando...",
        detail = "Estableciendo enlace con ESP32"
    ),
    DISCONNECTED(
        label = "Desconectado",
        detail = "Sin enlace con el prototipo físico"
    )
}

enum class ConnectionTransport(val label: String) {
    BLUETOOTH("Bluetooth"),
    WIFI("Wi-Fi"),
    SIMULATED("Simulado"),
    NONE("Sin conexión")
}

enum class PirSensorState(val label: String) {
    ACTIVE("Activo"),
    STANDBY("En espera"),
    INACTIVE("Desactivado")
}

enum class LightChangeSource(val label: String) {
    MANUAL("Control manual"),
    PIR_SENSOR("Sensor PIR"),
    SYSTEM("Sistema")
}

data class BluetoothDeviceInfo(
    val name: String,
    val address: String,
    val isPreferredEsp32: Boolean = false
)

data class HistoryEntry(
    val id: Long,
    val isLightOn: Boolean,
    val timestampMillis: Long,
    val source: LightChangeSource
)

data class IoTDeviceState(
    val isLightOn: Boolean = false,
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val transport: ConnectionTransport = ConnectionTransport.NONE,
    val connectedTarget: String? = null,
    val esp32IpAddress: String? = null,
    val statusNote: String? = null,
    val pirSensorState: PirSensorState = PirSensorState.ACTIVE,
    val motionDetected: Boolean = false,
    val lastChangeSource: LightChangeSource = LightChangeSource.SYSTEM,
    val lastUpdatedMillis: Long = System.currentTimeMillis(),
    val isFirebaseSynced: Boolean = false,
    val firebaseStatusNote: String? = null
)

sealed class AuthResult {
    data class Success(val userIdentifier: String, val isDemoMode: Boolean = false) : AuthResult()
    data class Error(val message: String) : AuthResult()
}
