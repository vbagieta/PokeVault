package com.example.ui.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private val dateTimeFormat = SimpleDateFormat("dd.MM.yyyy · HH:mm", Locale("pl", "PL"))

    fun formatTimestamp(millis: Long): String {
        if (millis <= 0L) return "Brak synchronizacji"
        return dateTimeFormat.format(Date(millis))
    }

    fun formatDateKeyShort(dateKey: String): String {
        return runCatching {
            val parts = dateKey.split("-")
            if (parts.size == 3) "${parts[2]}.${parts[1]}" else dateKey
        }.getOrDefault(dateKey)
    }
}
