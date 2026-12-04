package com.example.iot2.ui.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimeFormatters {
    private val spanishLocale = Locale.forLanguageTag("es")

    fun formatDateTime(millis: Long): String {
        val formatter = SimpleDateFormat("dd MMM yyyy · HH:mm:ss", spanishLocale)
        return formatter.format(Date(millis))
    }

    fun formatDate(millis: Long): String {
        val formatter = SimpleDateFormat("dd MMM yyyy", spanishLocale)
        return formatter.format(Date(millis))
    }

    fun formatTime(millis: Long): String {
        val formatter = SimpleDateFormat("HH:mm:ss", spanishLocale)
        return formatter.format(Date(millis))
    }
}
