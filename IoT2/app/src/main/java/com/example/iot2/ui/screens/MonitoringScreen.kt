package com.example.iot2.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.iot2.data.model.ConnectionState
import com.example.iot2.data.model.ConnectionTransport
import com.example.iot2.data.model.IoTDeviceState
import com.example.iot2.data.model.PirSensorState
import com.example.iot2.ui.theme.AmberGlowContainerDark
import com.example.iot2.ui.theme.AmberGlowContainerLight
import com.example.iot2.ui.theme.AmberLightOn
import com.example.iot2.ui.theme.AmberTextDark
import com.example.iot2.ui.theme.AmberTextLight
import com.example.iot2.ui.theme.EmeraldConnectedDark
import com.example.iot2.ui.theme.EmeraldConnectedLight
import com.example.iot2.ui.theme.EmeraldContainerDark
import com.example.iot2.ui.theme.EmeraldContainerLight
import com.example.iot2.ui.theme.IoT2Theme
import com.example.iot2.ui.util.TimeFormatters

@Composable
fun MonitoringScreen(
    deviceState: IoTDeviceState,
    onTogglePirState: () -> Unit,
    onSimulateMotion: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val isDark = isSystemInDarkTheme()
    val isConnected = deviceState.connectionState == ConnectionState.CONNECTED_HARDWARE ||
        deviceState.connectionState == ConnectionState.CONNECTED_SIMULATED
    val isHardware = deviceState.connectionState == ConnectionState.CONNECTED_HARDWARE
    val isPirActive = deviceState.pirSensorState == PirSensorState.ACTIVE

    val motionHighlightBg by animateColorAsState(
        targetValue = if (deviceState.motionDetected) {
            if (isDark) EmeraldContainerDark else EmeraldContainerLight
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(300),
        label = "motionBg"
    )

    val motionIconTint by animateColorAsState(
        targetValue = if (deviceState.motionDetected) {
            if (isDark) EmeraldConnectedDark else EmeraldConnectedLight
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(300),
        label = "motionTint"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Estado del sensor PIR
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sensors,
                            contentDescription = null,
                            tint = if (isPirActive) {
                                if (isDark) EmeraldConnectedDark else EmeraldConnectedLight
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "Estado del sensor PIR",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = deviceState.pirSensorState.label,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                TextButton(onClick = onTogglePirState) {
                    Text(
                        text = "Cambiar",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        // 2. Detección de movimiento
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                if (deviceState.motionDetected) {
                    (if (isDark) EmeraldConnectedDark else EmeraldConnectedLight).copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.outline
                }
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(motionHighlightBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.DirectionsRun,
                            contentDescription = null,
                            tint = motionIconTint,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "Detección de movimiento",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (deviceState.motionDetected) {
                                "Movimiento detectado"
                            } else {
                                "Sin movimiento"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = if (deviceState.motionDetected) {
                                if (isDark) EmeraldConnectedDark else EmeraldConnectedLight
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Text(
                            text = when {
                                !isConnected -> "Prototipo desconectado"
                                !isPirActive -> "Activa el sensor PIR para detectar presencia"
                                deviceState.motionDetected -> "El sensor activó la iluminación del LED"
                                else -> "Área despejada en espera de señal"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Controles discretos para pruebas antes de conectar Arduino físico
                if (isHardware) {
                    Text(
                        text = "Lectura en vivo desde ESP32 (${deviceState.transport.label})",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isDark) EmeraldConnectedDark else EmeraldConnectedLight
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onSimulateMotion(true) },
                            enabled = isConnected && isPirActive && !deviceState.motionDetected,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Text(
                                text = "Simular detección",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { onSimulateMotion(false) },
                            enabled = isConnected && deviceState.motionDetected,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Text(
                                text = "Limpiar alerta",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 3. Estado actual del LED y 4. Última actualización
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TelemetryMiniCard(
                title = "Estado actual del LED",
                value = if (deviceState.isLightOn) "Encendido" else "Apagado",
                subtitle = "Prototipo Arduino",
                icon = if (deviceState.isLightOn) Icons.Rounded.Lightbulb else Icons.Outlined.Lightbulb,
                iconContainerColor = if (deviceState.isLightOn) {
                    if (isDark) AmberGlowContainerDark else AmberGlowContainerLight
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                iconTint = if (deviceState.isLightOn) {
                    AmberLightOn
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                valueColor = if (deviceState.isLightOn) {
                    if (isDark) AmberTextDark else AmberTextLight
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )

            TelemetryMiniCard(
                title = "Última actualización",
                value = TimeFormatters.formatTime(deviceState.lastUpdatedMillis),
                subtitle = TimeFormatters.formatDate(deviceState.lastUpdatedMillis),
                icon = Icons.Rounded.Schedule,
                iconContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                valueColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    }
}

@Composable
private fun TelemetryMiniCard(
    title: String,
    value: String,
    icon: ImageVector,
    iconContainerColor: Color,
    iconTint: Color,
    valueColor: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = valueColor
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MonitoringScreenPreview() {
    IoT2Theme {
        MonitoringScreen(
            deviceState = IoTDeviceState(
                isLightOn = true,
                pirSensorState = PirSensorState.ACTIVE,
                motionDetected = true
            ),
            onTogglePirState = {},
            onSimulateMotion = {}
        )
    }
}
