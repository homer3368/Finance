package com.homer3368.finance.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {

    fun amount(cents: Long, currency: String = "RUB"): String {
        val sym = when (currency) {
            "USD" -> "$"
            "EUR" -> "€"
            "RUB" -> "₽"
            else -> currency
        }
        val sign = if (cents < 0) "-" else ""
        val whole = Math.abs(cents) / 100
        val frac = Math.abs(cents) % 100
        return "$sign$whole,${frac.toString().padStart(2, '0')} $sym"
    }

    fun date(millis: Long): String =
        SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(millis))

    fun dateTime(millis: Long): String =
        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(millis))

    fun monthLabel(yearMonth: String): String {
        val parts = yearMonth.split("-")
        if (parts.size != 2) return yearMonth
        val month = parts[1].toIntOrNull() ?: return yearMonth
        val names = arrayOf(
            "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
            "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
        )
        return "${names.getOrElse(month - 1) { parts[1] }} ${parts[0]}"
    }
}
