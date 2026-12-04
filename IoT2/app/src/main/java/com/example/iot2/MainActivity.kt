package com.example.iot2

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.iot2.ui.navigation.LuminaIoTApp
import com.example.iot2.ui.theme.IoT2Theme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IoT2Theme {
                LuminaIoTApp()
            }
        }
    }
}
