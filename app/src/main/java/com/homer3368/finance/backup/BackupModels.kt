package com.homer3368.finance.backup

enum class ImportMode {
    REPLACE, // «Заменить всё»
    MERGE    // «Объединить»
}

/** Содержимое manifest.json в архиве. */
data class BackupManifest(
    val schemaVersion: Int = 1,
    val createdAt: Long = 0L,
    val device: String = "",
    val appVersion: String = "",
    val mode: String = "FULL", // FULL | LIGHT
    val counts: Counts = Counts(),
    val checksums: Map<String, String> = emptyMap()
)

data class Counts(
    val accounts: Int = 0,
    val categories: Int = 0,
    val merchants: Int = 0,
    val transactions: Int = 0,
    val receipts: Int = 0,
    val receiptItems: Int = 0,
    val attachments: Int = 0
)

/** Отчёт об импорте, показывается пользователю. */
data class ImportReport(
    val mode: String = "",
    val accounts: Int = 0,
    val categories: Int = 0,
    val merchants: Int = 0,
    val transactions: Int = 0,
    val receipts: Int = 0,
    val receiptItems: Int = 0,
    val attachments: Int = 0,
    val duplicates: Int = 0,
    val conflicts: Int = 0,
    val errors: Int = 0,
    val warnings: List<String> = emptyList()
) {
    fun summary(): String {
        val sb = StringBuilder()
        sb.append("Режим: ").append(if (mode == "REPLACE") "Заменить" else "Объединить").append('\n')
        sb.append("Транзакций: ").append(transactions).append('\n')
        sb.append("Чеков: ").append(receipts).append('\n')
        sb.append("Позиций: ").append(receiptItems).append('\n')
        sb.append("Вложений: ").append(attachments).append('\n')
        if (duplicates > 0) sb.append("Пропущено дублей: ").append(duplicates).append('\n')
        if (conflicts > 0) sb.append("Конфликтов: ").append(conflicts).append('\n')
        if (errors > 0) sb.append("Ошибок: ").append(errors).append('\n')
        return sb.toString().trim()
    }
}
