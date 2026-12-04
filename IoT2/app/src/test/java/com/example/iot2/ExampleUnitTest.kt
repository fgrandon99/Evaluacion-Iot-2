package com.example.iot2

import com.example.iot2.data.model.PirSensorState
import com.example.iot2.data.remote.Esp32Protocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun parseLine_parsesFullEsp32BluetoothPayload() {
        val status = Esp32Protocol.parseLine(
            "LUZ:ON,MODO:AUTO,MOVIMIENTO:SI,PIR:ACTIVE,IP:192.168.1.45"
        )

        assertNotNull(status)
        assertTrue(status!!.isLightOn)
        assertTrue(status.isAutoMode)
        assertTrue(status.motionDetected)
        assertEquals(PirSensorState.ACTIVE, status.pirSensorState)
        assertEquals("192.168.1.45", status.ipAddress)
    }

    @Test
    fun parseLine_handlesManualOffAndNoWifiIp() {
        val status = Esp32Protocol.parseLine(
            "LUZ:OFF,MODO:MANUAL,MOVIMIENTO:NO,PIR:STANDBY,IP:NONE"
        )

        assertNotNull(status)
        assertFalse(status!!.isLightOn)
        assertFalse(status.isAutoMode)
        assertFalse(status.motionDetected)
        assertEquals(PirSensorState.STANDBY, status.pirSensorState)
        assertNull(status.ipAddress)
    }

    @Test
    fun parseLine_ignoresNonStatusDebugLines() {
        assertNull(Esp32Protocol.parseLine("SISTEMA IOT INICIADO"))
    }
}
