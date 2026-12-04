package com.example.iot2.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.iot2.data.model.AuthResult
import com.example.iot2.data.model.BluetoothDeviceInfo
import com.example.iot2.data.model.HistoryEntry
import com.example.iot2.data.model.IoTDeviceState
import com.example.iot2.data.model.LightChangeSource
import com.example.iot2.data.repository.AuthRepository
import com.example.iot2.data.repository.FirebaseAuthRepository
import com.example.iot2.data.repository.HybridIoTRepository
import com.example.iot2.data.repository.IoTRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HistoryFilter(val label: String) {
    ALL("Todos"),
    ON("Encendidos"),
    OFF("Apagados")
}

data class LoginUiState(
    val identifier: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isRegisterMode: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val isFirebaseConfigured: Boolean = false,
    val isAuthenticated: Boolean = false,
    val signedInUser: String? = null,
    val isDemoMode: Boolean = false
)

class IoTViewModel(application: Application) : AndroidViewModel(application) {

    private val authRepository: AuthRepository = FirebaseAuthRepository(application)
    private val iotRepository: IoTRepository = HybridIoTRepository(application, authRepository)

    private val _loginUiState = MutableStateFlow(
        LoginUiState(
            isFirebaseConfigured = authRepository.isFirebaseConfigured,
            isAuthenticated = authRepository.currentUserIdentifier() != null,
            signedInUser = authRepository.currentUserIdentifier()
        )
    )
    val loginUiState: StateFlow<LoginUiState> = _loginUiState.asStateFlow()

    val deviceState: StateFlow<IoTDeviceState> = iotRepository.deviceState
    val history: StateFlow<List<HistoryEntry>> = iotRepository.history
    val pairedBluetoothDevices: StateFlow<List<BluetoothDeviceInfo>> =
        iotRepository.pairedBluetoothDevices
    val discoveredBluetoothDevices: StateFlow<List<BluetoothDeviceInfo>> =
        iotRepository.discoveredBluetoothDevices
    val isScanningBluetooth: StateFlow<Boolean> = iotRepository.isScanningBluetooth
    val savedWifiHost: StateFlow<String> = iotRepository.savedWifiHost

    private val _historyFilter = MutableStateFlow(HistoryFilter.ALL)
    val historyFilter: StateFlow<HistoryFilter> = _historyFilter.asStateFlow()

    init {
        if (authRepository.currentUserIdentifier() != null) {
            iotRepository.startCloudSync()
        }
    }

    fun onIdentifierChanged(value: String) {
        _loginUiState.update { it.copy(identifier = value, errorMessage = null) }
    }

    fun onPasswordChanged(value: String) {
        _loginUiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun onConfirmPasswordChanged(value: String) {
        _loginUiState.update { it.copy(confirmPassword = value, errorMessage = null) }
    }

    fun toggleRegisterMode() {
        _loginUiState.update {
            it.copy(
                isRegisterMode = !it.isRegisterMode,
                confirmPassword = "",
                errorMessage = null
            )
        }
    }

    fun signIn() {
        val current = _loginUiState.value
        if (current.isLoading) return

        viewModelScope.launch {
            _loginUiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = if (current.isRegisterMode) {
                authRepository.signUp(
                    identifier = current.identifier,
                    password = current.password,
                    confirmPassword = current.confirmPassword
                )
            } else {
                authRepository.signIn(current.identifier, current.password)
            }

            when (result) {
                is AuthResult.Success -> {
                    _loginUiState.update {
                        it.copy(
                            isLoading = false,
                            isAuthenticated = true,
                            signedInUser = result.userIdentifier,
                            isDemoMode = result.isDemoMode,
                            password = "",
                            confirmPassword = "",
                            errorMessage = null
                        )
                    }
                    iotRepository.startCloudSync()
                }

                is AuthResult.Error -> {
                    _loginUiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun signOut() {
        iotRepository.stopCloudSync()
        iotRepository.disconnect()
        authRepository.signOut()
        _loginUiState.update {
            it.copy(
                isAuthenticated = false,
                signedInUser = null,
                isDemoMode = false,
                password = "",
                confirmPassword = "",
                errorMessage = null
            )
        }
    }

    fun hasBluetoothPermission(): Boolean = iotRepository.hasBluetoothConnectPermission()

    fun hasBluetoothScanPermission(): Boolean = iotRepository.hasBluetoothScanPermission()

    fun isBluetoothEnabled(): Boolean = iotRepository.isBluetoothEnabled()

    fun refreshPairedBluetoothDevices(): Result<List<BluetoothDeviceInfo>> =
        iotRepository.refreshPairedBluetoothDevices()

    fun startBluetoothDiscovery() {
        iotRepository.startBluetoothDiscovery()
    }

    fun stopBluetoothDiscovery() {
        iotRepository.stopBluetoothDiscovery()
    }

    fun connectBluetooth(address: String) {
        iotRepository.connectBluetooth(address)
    }

    fun connectWifi(host: String) {
        iotRepository.connectWifi(host)
    }

    fun enableSimulatedMode() {
        iotRepository.enableSimulatedMode()
    }

    fun disconnect() {
        iotRepository.disconnect()
    }

    fun turnLightOn() {
        iotRepository.setLightState(turnOn = true, source = LightChangeSource.MANUAL)
    }

    fun turnLightOff() {
        iotRepository.setLightState(turnOn = false, source = LightChangeSource.MANUAL)
    }

    fun toggleConnectionSimulation() {
        iotRepository.toggleConnectionSimulation()
    }

    fun togglePirSensorState() {
        iotRepository.togglePirSensorActive()
    }

    fun simulateMotion(detected: Boolean) {
        iotRepository.triggerMotionSimulation(detected)
    }

    fun setHistoryFilter(filter: HistoryFilter) {
        _historyFilter.value = filter
    }

    fun clearHistory() {
        iotRepository.clearHistory()
    }

    override fun onCleared() {
        super.onCleared()
        iotRepository.stopCloudSync()
        iotRepository.disconnect()
    }
}
