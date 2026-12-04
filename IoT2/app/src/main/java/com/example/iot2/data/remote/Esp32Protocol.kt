package com.example.iot2.data.remote

import com.example.iot2.data.model.PirSensorState
import org.json.JSONObject

data class Esp32Status(
    val isLightOn: Boolean,
    val isAutoMode: Boolean,
    val motionDetected: Boolean,
    val pirSensorState: PirSensorState,
    val ipAddress: String? = null
)

object Esp32Protocol {

    /**
     * Parsea líneas de texto enviadas por SerialBT:
     * Ejemplo: "LUZ:ON,MODO:AUTO,MOVIMIENTO:NO,PIR:ACTIVE,IP:192.168.1.50"
     */
    fun parseLine(rawLine: String): Esp32Status? {
        val trimmed = rawLine.trim()
        if (!trimmed.contains("LUZ:")) return null

        val fields = mutableMapOf<String, String>()
        trimmed.split(",").forEach { part ->
            val idx = part.indexOf(':')
            if (idx > 0 && idx < part.length - 1) {
                val key = part.substring(0, idx).trim().uppercase()
                val value = part.substring(idx + 1).trim()
                fields[key] = value
            }
        }

        val luzValue = fields["LUZ"]?.uppercase() ?: return null
        val isLightOn = luzValue == "ON" || luzValue == "1" || luzValue == "TRUE"
        val isAutoMode = fields["MODO"]?.uppercase() != "MANUAL"
        val movValue = fields["MOVIMIENTO"]?.uppercase()
        val motionDetected = movValue == "SI" || movValue == "1" || movValue == "TRUE"

        val pirState = parsePirState(fields["PIR"], isAutoMode)
        val ip = fields["IP"]?.takeIf { it.isNotBlank() && !it.equals("NONE", ignoreCase = true) }

        return Esp32Status(
            isLightOn = isLightOn,
            isAutoMode = isAutoMode,
            motionDetected = motionDetected,
            pirSensorState = pirState,
            ipAddress = ip
        )
    }

    /**
     * Parsea respuestas JSON del WebServer HTTP del ESP32:
     * Ejemplo: {"luz":"ON","modo":"AUTO","movimiento":"NO","pir":"ACTIVE","ip":"192.168.1.50"}
     */
    fun parseJson(jsonString: String): Esp32Status? {
        return try {
            val obj = JSONObject(jsonString)
            val luzValue = obj.optString("luz", "").uppercase()
            if (luzValue.isEmpty()) return null

            val isLightOn = luzValue == "ON" || luzValue == "1" || luzValue == "TRUE"
            val isAutoMode = obj.optString("modo", "AUTO").uppercase() != "MANUAL"
            val movValue = obj.optString("movimiento", "NO").uppercase()
            val motionDetected = movValue == "SI" || movValue == "1" || movValue == "TRUE"
            val pirRaw = obj.optString("pir", "")
            val pirState = parsePirState(pirRaw, isAutoMode)
            val ip = obj.optString("ip", "")
                .takeIf { it.isNotBlank() && !it.equals("NONE", ignoreCase = true) }

            Esp32Status(
                isLightOn = isLightOn,
                isAutoMode = isAutoMode,
                motionDetected = motionDetected,
                pirSensorState = pirState,
                ipAddress = ip
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parsePirState(rawPir: String?, isAutoMode: Boolean): PirSensorState {
        return when (rawPir?.uppercase()) {
            "ACTIVE", "ACTIVO" -> PirSensorState.ACTIVE
            "STANDBY", "ESPERA" -> PirSensorState.STANDBY
            "INACTIVE", "DESACTIVADO" -> PirSensorState.INACTIVE
            else -> if (isAutoMode) PirSensorState.ACTIVE else PirSensorState.STANDBY
        }
    }
}
