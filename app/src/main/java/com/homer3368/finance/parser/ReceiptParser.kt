package com.homer3368.finance.parser

import java.util.Calendar
import kotlin.math.round

/**
 * Эвристический разбор OCR-текста чека: магазин, сумма, дата, позиции.
 * Результат всегда показывается в черновике для ручной проверки.
 */
object ReceiptParser {

    data class ParsedReceipt(
        val merchantName: String? = null,
        val totalCents: Long? = null,
        val dateMillis: Long? = null,
        val items: List<ParsedItem> = emptyList()
    )

    data class ParsedItem(
        val name: String,
        val quantity: Double = 1.0,
        val totalCents: Long = 0
    )

    fun parse(text: String): ParsedReceipt {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return ParsedReceipt()
        return ParsedReceipt(
            merchantName = findMerchant(lines),
            totalCents = findTotal(lines),
            dateMillis = findDate(text),
            items = findItems(lines)
        )
    }

    private fun findMerchant(lines: List<String>): String? {
        val markers = listOf("ООО", "ИП ", "ИП:", "АО ", "АО\"", "ПАО", "ЗАО", "ОАО", "ТОО", "LLC", "LTD")
        for (l in lines.take(8)) {
            val upper = l.uppercase()
            if (markers.any { upper.contains(it) }) return l
        }
        for (l in lines.take(4)) {
            if (l.length in 2..60 && l.none { it.isDigit() } && l != "-") return l
        }
        return null
    }

    private fun findTotal(lines: List<String>): Long? {
        val keywords = listOf("ИТОГО", "ИТОГ", "СУММА", "ВСЕГО", "TOTAL", "К ОПЛАТЕ")
        for (l in lines) {
            val upper = l.uppercase()
            if (keywords.any { upper.contains(it) }) {
                extractMaxMoney(l)?.let { return it }
            }
        }
        for (l in lines.reversed()) {
            extractMaxMoney(l)?.let { return it }
        }
        return null
    }

    private fun findDate(text: String): Long? {
        val patterns = listOf(
            Regex("""(\d{2})\.(\d{2})\.(\d{4})"""),
            Regex("""(\d{4})-(\d{2})-(\d{2})"""),
            Regex("""(\d{2})/(\d{2})/(\d{4})""")
        )
        for (p in patterns) {
            val m = p.find(text) ?: continue
            val g = m.groupValues
            return try {
                val (year, month, day) = if (g[1].length == 4) {
                    Triple(g[1], g[2], g[3])
                } else {
                    Triple(g[3], g[2], g[1])
                }
                val cal = Calendar.getInstance()
                cal.set(year.toInt(), month.toInt() - 1, day.toInt(), 0, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis
            } catch (e: Exception) {
                null
            }
        }
        return null
    }

    private fun extractMaxMoney(line: String): Long? {
        val matches = Regex("""\d[\d\s]*[.,]\d{2}""").findAll(line).map { it.value }.toList()
        if (matches.isEmpty()) return null
        var best = Long.MIN_VALUE
        for (token in matches) {
            val cleaned = token.replace(" ", "").replace(",", ".")
            val value = cleaned.toDoubleOrNull() ?: continue
            val cents = round(value * 100).toLong()
            if (cents > best) best = cents
        }
        return if (best == Long.MIN_VALUE) null else best
    }

    private fun findItems(lines: List<String>): List<ParsedItem> {
        val items = mutableListOf<ParsedItem>()
        val qtyRegex = Regex("""^(.{2,40}?)\s+(\d+(?:[.,]\d+)?)\s*[xхX*]\s*(\d+(?:[.,]\d+)?)""")
        val moneyRegex = Regex("""\d[\d\s]*[.,]\d{2}""")
        for (l in lines) {
            val m = qtyRegex.find(l) ?: continue
            val name = m.groupValues[1].trim()
            val qty = m.groupValues[2].replace(",", ".").toDoubleOrNull() ?: 1.0
            val totals = moneyRegex.findAll(l).map { it.value }.toList()
            val total = totals.lastOrNull()?.let { tok ->
                round(tok.replace(" ", "").replace(",", ".").toDouble() * 100).toLong()
            } ?: 0L
            if (name.isNotEmpty() && !name.all { it.isDigit() }) {
                items.add(ParsedItem(name, qty, total))
            }
        }
        return items
    }
}
