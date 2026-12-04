package com.example.iot2.ui.screens

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.iot2.data.model.BluetoothDeviceInfo
import com.example.iot2.data.model.ConnectionState
import com.example.iot2.data.model.ConnectionTransport
import com.example.iot2.data.model.IoTDeviceState
import com.example.iot2.data.model.LightChangeSource
import com.example.iot2.ui.theme.AmberGlowContainerDark
import com.example.iot2.ui.theme.AmberGlowContainerLight
import com.example.iot2.ui.theme.AmberLightOn
import com.example.iot2.ui.theme.AmberTextDark
import com.example.iot2.ui.theme.AmberTextLight
import com.example.iot2.ui.theme.EmeraldConnectedDark
import com.example.iot2.ui.theme.EmeraldConnectedLight
import com.example.iot2.ui.theme.IoT2Theme
import com.example.iot2.ui.theme.RoseAlertDark
import com.example.iot2.ui.theme.RoseAlertLight

@Composable
fun DashboardScreen(
    deviceState: IoTDeviceState,
    pairedBluetoothDevices: List<BluetoothDeviceInfo>,
    discoveredBluetoothDevices: List<BluetoothDeviceInfo>,
    isScanningBluetooth: Boolean,
    savedWifiHost: String,
    hasBluetoothPermission: () -> Boolean,
    hasBluetoothScanPermission: () -> Boolean,
    isBluetoothEnabled: () -> Boolean,
    onRefreshBluetoothDevices: () -> Unit,
    onStartBluetoothDiscovery: () -> Unit,
    onStopBluetoothDiscovery: () -> Unit,
    onConnectBluetooth: (String) -> Unit,
    onConnectWifi: (String) -> Unit,
    onEnableSimulatedMode: () -> Unit,
    onDisconnect: () -> Unit,
    onTurnLightOn: () -> Unit,
    onTurnLightOff: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val isDark = isSystemInDarkTheme()
    val isConnected = deviceState.connectionState == ConnectionState.CONNECTED_HARDWARE ||
        deviceState.connectionState == ConnectionState.CONNECTED_SIMULATED
    val isConnecting = deviceState.connectionState == ConnectionState.CONNECTING

    var showConnectionDialog by rememberSaveable { mutableStateOf(false) }

    val statusColor = when (deviceState.connectionState) {
        ConnectionState.CONNECTED_HARDWARE,
        ConnectionState.CONNECTED_SIMULATED ->
            if (isDark) EmeraldConnectedDark else EmeraldConnectedLight

        ConnectionState.CONNECTING -> AmberLightOn

        ConnectionState.DISCONNECTED ->
            if (isDark) RoseAlertDark else RoseAlertLight
    }

    val connectionTitle = when (deviceState.connectionState) {
        ConnectionState.CONNECTED_HARDWARE -> "Conectado · ${deviceState.transport.label}"
        ConnectionState.CONNECTED_SIMULATED -> deviceState.connectionState.label
        ConnectionState.CONNECTING -> "Conectando (${deviceState.transport.label})..."
        ConnectionState.DISCONNECTED -> deviceState.connectionState.label
    }

    val connectionSubtitle = when {
        !deviceState.statusNote.isNullOrBlank() -> deviceState.statusNote
        !deviceState.connectedTarget.isNullOrBlank() -> deviceState.connectedTarget
        else -> deviceState.connectionState.detail
    }

    val glowBackgroundColor by animateColorAsState(
        targetValue = if (deviceState.isLightOn) {
            if (isDark) AmberGlowContainerDark else AmberGlowContainerLight
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(durationMillis = 350),
        label = "glowBackground"
    )

    val bulbIconTint by animateColorAsState(
        targetValue = if (deviceState.isLightOn) {
            AmberLightOn
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 350),
        label = "bulbTint"
    )

    val cardBorderColor by animateColorAsState(
        targetValue = if (deviceState.isLightOn) {
            AmberLightOn.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.outline
        },
        animationSpec = tween(durationMillis = 350),
        label = "cardBorder"
    )

    val bulbScale by animateFloatAsState(
        targetValue = if (deviceState.isLightOn) 1.06f else 1f,
        animationSpec = tween(durationMillis = 350),
        label = "bulbScale"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Estado de conexión (Bluetooth / Wi-Fi / Firebase)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Enlace con ESP32",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = connectionTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = connectionSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (hasBluetoothPermission()) {
                                onRefreshBluetoothDevices()
                            }
                            showConnectionDialog = true
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = when (deviceState.transport) {
                                ConnectionTransport.WIFI -> Icons.Rounded.Wifi
                                ConnectionTransport.SIMULATED -> Icons.Rounded.Tune
                                else -> Icons.Rounded.Bluetooth
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isConnected) "Cambiar conexión" else "Conectar BT / Wi-Fi",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isConnected) {
                        OutlinedButton(
                            onClick = onDisconnect,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Desconectar")
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = if (deviceState.isFirebaseSynced) {
                            if (isDark) EmeraldConnectedDark else EmeraldConnectedLight
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = deviceState.firebaseStatusNote ?: if (deviceState.isFirebaseSynced) {
                            "Firestore conectado en tiempo real (iot2-2e407)"
                        } else {
                            "Firestore listo para sincronizar eventos"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (deviceState.firebaseStatusNote?.contains("permiso", ignoreCase = true) == true) {
                            if (isDark) RoseAlertDark else RoseAlertLight
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }

        // Indicador de estado de iluminación
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, cardBorderColor)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(128.dp)
                        .scale(bulbScale)
                        .clip(CircleShape)
                        .background(glowBackgroundColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (deviceState.isLightOn) {
                            Icons.Rounded.Lightbulb
                        } else {
                            Icons.Outlined.Lightbulb
                        },
                        contentDescription = if (deviceState.isLightOn) {
                            "Luz encendida"
                        } else {
                            "Luz apagada"
                        },
                        tint = bulbIconTint,
                        modifier = Modifier.size(56.dp)
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "ESTADO DE ILUMINACIÓN",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (deviceState.isLightOn) "Luz encendida" else "Luz apagada",
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (deviceState.isLightOn) {
                        if (isDark) AmberTextDark else AmberTextLight
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (!isConnected) {
                        "Conecta el ESP32 por Bluetooth o Wi-Fi para controlar el LED"
                    } else if (deviceState.isLightOn) {
                        "Origen: ${deviceState.lastChangeSource.label}"
                    } else {
                        "LED en espera de activación"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Controles principales: Botón encender luz y Botón apagar luz
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = onTurnLightOn,
                enabled = isConnected && !deviceState.isLightOn,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberLightOn,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = if (deviceState.isLightOn && isConnected) {
                        AmberLightOn.copy(alpha = 0.25f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    disabledContentColor = if (deviceState.isLightOn && isConnected) {
                        if (isDark) AmberTextDark else AmberTextLight
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.WbSunny,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Encender luz",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }

            OutlinedButton(
                onClick = onTurnLightOff,
                enabled = isConnected && deviceState.isLightOn,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isConnected && deviceState.isLightOn) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    }
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Apagar luz",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    }

    if (showConnectionDialog) {
        ConnectionChooserDialog(
            pairedDevices = pairedBluetoothDevices,
            discoveredDevices = discoveredBluetoothDevices,
            isScanning = isScanningBluetooth,
            initialWifiHost = deviceState.esp32IpAddress ?: savedWifiHost,
            hasBluetoothPermission = hasBluetoothPermission,
            hasBluetoothScanPermission = hasBluetoothScanPermission,
            isBluetoothEnabled = isBluetoothEnabled,
            onRefreshBluetoothDevices = onRefreshBluetoothDevices,
            onStartDiscovery = onStartBluetoothDiscovery,
            onStopDiscovery = onStopBluetoothDiscovery,
            onSelectBluetoothDevice = { address ->
                onStopBluetoothDiscovery()
                showConnectionDialog = false
                onConnectBluetooth(address)
            },
            onConnectWifi = { host ->
                onStopBluetoothDiscovery()
                showConnectionDialog = false
                onConnectWifi(host)
            },
            onEnableSimulated = {
                onStopBluetoothDiscovery()
                showConnectionDialog = false
                onEnableSimulatedMode()
            },
            onDismiss = {
                onStopBluetoothDiscovery()
                showConnectionDialog = false
            }
        )
    }
}

@Composable
private fun ConnectionChooserDialog(
    pairedDevices: List<BluetoothDeviceInfo>,
    discoveredDevices: List<BluetoothDeviceInfo>,
    isScanning: Boolean,
    initialWifiHost: String,
    hasBluetoothPermission: () -> Boolean,
    hasBluetoothScanPermission: () -> Boolean,
    isBluetoothEnabled: () -> Boolean,
    onRefreshBluetoothDevices: () -> Unit,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onSelectBluetoothDevice: (String) -> Unit,
    onConnectWifi: (String) -> Unit,
    onEnableSimulated: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Bluetooth, 1 = Wi-Fi
    var wifiHostInput by rememberSaveable(initialWifiHost) { mutableStateOf(initialWifiHost) }
    var permissionGranted by remember { mutableStateOf(hasBluetoothPermission()) }
    var scanPermissionGranted by remember { mutableStateOf(hasBluetoothScanPermission()) }
    var btEnabled by remember { mutableStateOf(isBluetoothEnabled()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionGranted = hasBluetoothPermission()
                scanPermissionGranted = hasBluetoothScanPermission()
                btEnabled = isBluetoothEnabled()
                if (permissionGranted && btEnabled) {
                    onRefreshBluetoothDevices()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Si "LuzInteligente" aún no está emparejado, iniciar búsqueda automática al abrir
    LaunchedEffect(selectedTab, permissionGranted, scanPermissionGranted, btEnabled) {
        if (selectedTab == 0 &&
            permissionGranted &&
            scanPermissionGranted &&
            btEnabled &&
            pairedDevices.none { it.isPreferredEsp32 } &&
            !isScanning &&
            discoveredDevices.isEmpty()
        ) {
            onStartDiscovery()
        }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionGranted = hasBluetoothPermission()
        scanPermissionGranted = hasBluetoothScanPermission()
        btEnabled = isBluetoothEnabled()
        if (permissionGranted && btEnabled) {
            onRefreshBluetoothDevices()
        }
    }

    val scanPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        scanPermissionGranted = hasBluetoothScanPermission()
        if (scanPermissionGranted) {
            onStartDiscovery()
        }
    }

    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        btEnabled = isBluetoothEnabled()
        if (permissionGranted && btEnabled) {
            onRefreshBluetoothDevices()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Conectar con ESP32",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedTab == 0) {
                        Button(
                            onClick = { selectedTab = 0 },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Bluetooth")
                        }
                        OutlinedButton(
                            onClick = { selectedTab = 1 },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Wi-Fi")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { selectedTab = 0 },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Bluetooth")
                        }
                        Button(
                            onClick = { selectedTab = 1 },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Wi-Fi")
                        }
                    }
                }

                if (selectedTab == 0) {
                    if (!permissionGranted) {
                        Text(
                            text = "Necesitas otorgar permiso de Bluetooth para ver y conectar el ESP32 \"LuzInteligente\".",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = {
                                val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    arrayOf(
                                        Manifest.permission.BLUETOOTH_CONNECT,
                                        Manifest.permission.BLUETOOTH_SCAN
                                    )
                                } else {
                                    arrayOf(
                                        Manifest.permission.BLUETOOTH,
                                        Manifest.permission.BLUETOOTH_ADMIN
                                    )
                                }
                                bluetoothPermissionLauncher.launch(perms)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Conceder permiso Bluetooth")
                        }
                    } else if (!btEnabled) {
                        Text(
                            text = "El Bluetooth del celular está apagado.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = {
                                enableBluetoothLauncher.launch(
                                    Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Encender Bluetooth")
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Dispositivos emparejados",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Row {
                                IconButton(onClick = onRefreshBluetoothDevices) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Actualizar lista"
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        context.startActivity(
                                            Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                                        )
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = "Ajustes Bluetooth"
                                    )
                                }
                            }
                        }

                        if (pairedDevices.isEmpty()) {
                            Text(
                                text = "No hay dispositivos emparejados. Pulsa \"Buscar cercanos\" o abre Ajustes Bluetooth para emparejar \"LuzInteligente\".",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                pairedDevices.forEach { device ->
                                    BluetoothDeviceRow(
                                        device = device,
                                        subtitle = "${device.address} · Emparejado",
                                        onClick = { onSelectBluetoothDevice(device.address) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (isScanning) {
                                        onStopDiscovery()
                                    } else if (scanPermissionGranted) {
                                        onStartDiscovery()
                                    } else {
                                        val scanPerms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            arrayOf(
                                                Manifest.permission.BLUETOOTH_SCAN,
                                                Manifest.permission.BLUETOOTH_CONNECT
                                            )
                                        } else {
                                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                                        }
                                        scanPermissionLauncher.launch(scanPerms)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (isScanning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Detener búsqueda")
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Buscar cercanos")
                                }
                            }
                        }

                        if (discoveredDevices.isNotEmpty()) {
                            Text(
                                text = "Encontrados cercanos",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                discoveredDevices.forEach { device ->
                                    BluetoothDeviceRow(
                                        device = device,
                                        subtitle = "${device.address} · Toca para conectar",
                                        onClick = { onSelectBluetoothDevice(device.address) }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Ingresa la IP local que muestra el Monitor Serial del Arduino IDE o usa luzinteligente.local (en la misma red Wi-Fi).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = wifiHostInput,
                        onValueChange = { wifiHostInput = it },
                        label = { Text("IP o Host del ESP32") },
                        placeholder = { Text("192.168.1.50 o luzinteligente.local") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Button(
                        onClick = { onConnectWifi(wifiHostInput) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Conectar por Wi-Fi")
                    }
                }

                HorizontalDivider()

                TextButton(
                    onClick = onEnableSimulated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Usar modo simulado (sin ESP32 físico)")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
private fun BluetoothDeviceRow(
    device: BluetoothDeviceInfo,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            1.dp,
            if (device.isPreferredEsp32) {
                AmberLightOn
            } else {
                MaterialTheme.colorScheme.outline
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = if (device.isPreferredEsp32) {
                    "${device.name} (ESP32)"
                } else {
                    device.name
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DashboardScreenPreview() {
    IoT2Theme {
        DashboardScreen(
            deviceState = IoTDeviceState(
                isLightOn = true,
                connectionState = ConnectionState.CONNECTED_HARDWARE,
                transport = ConnectionTransport.BLUETOOTH,
                connectedTarget = "LuzInteligente",
                lastChangeSource = LightChangeSource.MANUAL,
                isFirebaseSynced = true
            ),
            pairedBluetoothDevices = emptyList(),
            discoveredBluetoothDevices = emptyList(),
            isScanningBluetooth = false,
            savedWifiHost = "luzinteligente.local",
            hasBluetoothPermission = { true },
            hasBluetoothScanPermission = { true },
            isBluetoothEnabled = { true },
            onRefreshBluetoothDevices = {},
            onStartBluetoothDiscovery = {},
            onStopBluetoothDiscovery = {},
            onConnectBluetooth = {},
            onConnectWifi = {},
            onEnableSimulatedMode = {},
            onDisconnect = {},
            onTurnLightOn = {},
            onTurnLightOff = {}
        )
    }
}
