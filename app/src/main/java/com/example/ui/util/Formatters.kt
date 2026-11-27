package com.example.ui.util

import com.example.domain.model.DisplayCurrency
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private val plSymbols = DecimalFormatSymbols(Locale("pl", "PL")).apply {
        decimalSeparator = ','
        groupingSeparator = ' '
    }

    private val amountFormat = DecimalFormat("#,##0.00", plSymbols)
    private val rateFormat = DecimalFormat("0.0000", plSymbols)
    private val percentFormat = DecimalFormat("0.0", plSymbols)
    private val dateTimeFormat = SimpleDateFormat("dd.MM.yyyy · HH:mm", Locale("pl", "PL"))
    private val shortDateFormat = SimpleDateFormat("dd.MM", Locale("pl", "PL"))

    fun formatMoney(amount: Double, currency: DisplayCurrency): String {
        val formatted = amountFormat.format(amount)
        return when (currency) {
            DisplayCurrency.PLN -> "$formatted zł"
            DisplayCurrency.EUR -> "€$formatted"
        }
    }

    fun formatSignedMoney(amount: Double, currency: DisplayCurrency): String {
        val sign = if (amount >= 0.0) "+" else "-"
        val absFormatted = amountFormat.format(kotlin.math.abs(amount))
        return when (currency) {
            DisplayCurrency.PLN -> "$sign$absFormatted zł"
            DisplayCurrency.EUR -> "$sign€$absFormatted"
        }
    }

    fun formatSignedPercent(percent: Double): String {
        val sign = if (percent >= 0.0) "+" else "-"
        return "$sign${percentFormat.format(kotlin.math.abs(percent))}%"
    }

    fun formatRate(rate: Double): String = rateFormat.format(rate)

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
