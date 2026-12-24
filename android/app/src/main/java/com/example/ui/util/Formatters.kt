package com.example.ui.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private val plLocale = Locale.forLanguageTag("pl-PL")
    private val dateTimeFormat = SimpleDateFormat("dd.MM.yyyy · HH:mm", plLocale)
    private val currencySymbols = DecimalFormatSymbols(plLocale).apply {
        decimalSeparator = ','
        groupingSeparator = ' '
    }

    fun formatTimestamp(millis: Long): String {
        if (millis <= 0L) return "Brak synchronizacji"
        return dateTimeFormat.format(Date(millis))
    }

    private val polishShortMonths = arrayOf(
        "sty", "lut", "mar", "kwi", "maj", "cze",
        "lip", "sie", "wrz", "paź", "lis", "gru"
    )

    fun formatDateKeyShort(dateKey: String): String {
        return runCatching {
            val parts = dateKey.split("-")
            if (parts.size == 3) {
                val day = parts[2].toInt()
                val monthIdx = parts[1].toInt() - 1
                if (monthIdx in polishShortMonths.indices) {
                    "$day ${polishShortMonths[monthIdx]}"
                } else {
                    "${parts[2]}.${parts[1]}"
                }
            } else {
                dateKey
            }
        }.getOrDefault(dateKey)
    }

    fun formatDateKeyNatural(dateKey: String): String {
        return runCatching {
            val parts = dateKey.split("-")
            if (parts.size == 3) {
                val day = parts[2].toInt()
                val monthIdx = parts[1].toInt() - 1
                val year = parts[0]
                if (monthIdx in polishShortMonths.indices) {
                    "$day ${polishShortMonths[monthIdx]} $year"
                } else {
                    dateKey
                }
            } else {
                dateKey
            }
        }.getOrDefault(dateKey)
    }

    fun formatPlnNumberOnly(amount: Double): String {
        val df = DecimalFormat("#,##0.00", currencySymbols)
        return df.format(amount)
    }

    fun formatPln(amount: Double): String {
        val df = DecimalFormat("#,##0.00", currencySymbols)
        return "${df.format(amount)} zł"
    }

    fun formatEur(amount: Double): String {
        val df = DecimalFormat("#,##0.00", currencySymbols)
        return "${df.format(amount)} €"
    }
}
