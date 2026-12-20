package com.homer3368.finance.parser

import java.util.Calendar
import kotlin.math.round

data class QrReceiptData(
    val dateMillis: Long?,
    val totalCents: Long?,
    val fn: String?,
    val fiscalDocumentId: String?,
    val fiscalSign: String?,
    val raw: String
)

/**
 * Разбор QR-кода российского чека (ФНС). Формат:
 * t=20231231T1200&s=1234.56&fn=9282440300...&i=12345&fp=1234567890&n=1
 */
object QrParser {

    fun parse(raw: String): QrReceiptData? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val params = parseQuery(text)
        val t = params["t"]
        val s = params["s"]
        return QrReceiptData(
            dateMillis = t?.let { parseFnsDate(it) },
            totalCents = s?.let { parseMoney(it) },
            fn = params["fn"],
            fiscalDocumentId = params["i"],
            fiscalSign = params["fp"],
            raw = text
        )
    }

    private fun parseQuery(text: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val tokens = text.split('&', ' ', '\n', '\r', ';')
        for (token in tokens) {
            val idx = token.indexOf('=')
            if (idx > 0) {
                val key = token.substring(0, idx).trim()
                val value = token.substring(idx + 1).trim()
                if (key.isNotEmpty() && !result.containsKey(key)) result[key] = value
            }
        }
        return result
    }

    private fun parseFnsDate(s: String): Long? {
        val digits = s.filter { it.isDigit() }
        if (digits.length < 12) return null
        return try {
            val year = digits.substring(0, 4).toInt()
            val month = digits.substring(4, 6).toInt()
            val day = digits.substring(6, 8).toInt()
            val hour = digits.substring(8, 10).toInt()
            val minute = digits.substring(10, 12).toInt()
            val cal = Calendar.getInstance()
            cal.set(year, month - 1, day, hour, minute, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        } catch (e: Exception) {
            null
        }
    }

    private fun parseMoney(s: String): Long? {
        return try {
            round(s.replace(',', '.').trim().toDouble() * 100).toLong()
        } catch (e: Exception) {
            null
        }
    }
}
