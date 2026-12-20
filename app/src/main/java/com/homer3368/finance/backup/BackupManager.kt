package com.homer3368.finance.backup

import android.content.Context
import android.os.Build
import com.google.gson.Gson
import com.homer3368.finance.data.Account
import com.homer3368.finance.data.Category
import com.homer3368.finance.data.FinanceRepository
import com.homer3368.finance.data.Merchant
import com.homer3368.finance.data.Receipt
import com.homer3368.finance.data.ReceiptItem
import com.homer3368.finance.data.Snapshot
import com.homer3368.finance.data.Transaction
import com.homer3368.finance.util.Hash
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Экспорт/импорт всей истории в открытый ZIP-контейнер (раздел 8 ТЗ):
 * manifest.json + data (JSONL) + attachments/ + checksums.sha256.
 * Импорт идемпотентен: повторный импорт того же архива не создаёт дублей.
 */
class BackupManager(
    private val context: Context,
    private val repo: FinanceRepository
) {
    companion object {
        const val SCHEMA_VERSION = 1
        const val ATTACHMENTS_PREFIX = "attachments/"
    }

    private val gson = Gson()

    private fun appVersion(): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }

    fun attachmentDir(): File = File(context.filesDir, "attachments").apply { mkdirs() }

    fun resolveAttachment(relativePath: String): File = File(context.filesDir, relativePath)

    // ---------------- ЭКСПОРТ ----------------

    suspend fun export(out: OutputStream, light: Boolean): Counts {
        val snap = repo.snapshot()
        val zos = ZipOutputStream(BufferedOutputStream(out))
        val checksums = linkedMapOf<String, String>()

        fun put(name: String, bytes: ByteArray) {
            zos.putNextEntry(ZipEntry(name))
            zos.write(bytes)
            zos.closeEntry()
            checksums[name] = Hash.sha256(bytes)
        }

        fun putJsonl(name: String, items: List<Any>) {
            val sb = StringBuilder()
            for (item in items) sb.append(gson.toJson(item)).append('\n')
            put("data/$name", sb.toString().toByteArray(Charsets.UTF_8))
        }

        putJsonl("accounts.jsonl", snap.accounts)
        putJsonl("categories.jsonl", snap.categories)
        putJsonl("merchants.jsonl", snap.merchants)
        putJsonl("transactions.jsonl", snap.transactions)
        putJsonl("receipts.jsonl", snap.receipts)
        putJsonl("receipt_items.jsonl", snap.receiptItems)

        var attachmentCount = 0
        if (!light) {
            for (r in snap.receipts) {
                val rel = r.relativePath ?: continue
                val f = File(context.filesDir, rel)
                if (f.exists()) {
                    put(rel, f.readBytes())
                    attachmentCount++
                }
            }
        }

        val counts = Counts(
            accounts = snap.accounts.size,
            categories = snap.categories.size,
            merchants = snap.merchants.size,
            transactions = snap.transactions.size,
            receipts = snap.receipts.size,
            receiptItems = snap.receiptItems.size,
            attachments = attachmentCount
        )

        val manifest = BackupManifest(
            schemaVersion = SCHEMA_VERSION,
            createdAt = System.currentTimeMillis(),
            device = Build.MODEL ?: "",
            appVersion = appVersion(),
            mode = if (light) "LIGHT" else "FULL",
            counts = counts,
            checksums = checksums.toMap()
        )
        put("manifest.json", gson.toJson(manifest).toByteArray(Charsets.UTF_8))

        val checksumLines = checksums.entries.joinToString("") { "${it.value}  ${it.key}\n" }
        zos.putNextEntry(ZipEntry("checksums.sha256"))
        zos.write(checksumLines.toByteArray(Charsets.UTF_8))
        zos.closeEntry()

        zos.finish()
        zos.close()
        return counts
    }

    // ---------------- ИМПОРТ ----------------

    suspend fun import(input: InputStream, mode: ImportMode): ImportReport {
        // Первый проход: текстовые записи — в память, вложения — стримим на диск.
        val textEntries = mutableMapOf<String, ByteArray>()
        val staging = File(context.cacheDir, "import_staging").apply { deleteRecursively(); mkdirs() }
        val staged = mutableListOf<Pair<String, File>>()

        val zis = ZipInputStream(BufferedInputStream(input))
        var entry = zis.nextEntry
        while (entry != null) {
            if (!entry.isDirectory) {
                if (entry.name.startsWith(ATTACHMENTS_PREFIX)) {
                    val f = File(staging, entry.name)
                    f.parentFile?.mkdirs()
                    f.outputStream().use { zis.copyTo(it) }
                    staged.add(entry.name to f)
                } else {
                    textEntries[entry.name] = zis.readBytes()
                }
            }
            zis.closeEntry()
            entry = zis.nextEntry
        }
        zis.close()

        val manifestBytes = textEntries["manifest.json"]
            ?: return ImportReport(mode = mode.name, errors = 1, warnings = listOf("В архиве нет manifest.json"))

        val manifest = try {
            gson.fromJson(String(manifestBytes, Charsets.UTF_8), BackupManifest::class.java)
        } catch (e: Exception) {
            return ImportReport(mode = mode.name, errors = 1, warnings = listOf("Не удалось прочитать manifest.json"))
        }

        if (manifest.schemaVersion > SCHEMA_VERSION) {
            return ImportReport(
                mode = mode.name,
                errors = 1,
                warnings = listOf("Архив создан более новой версией (схема ${manifest.schemaVersion})")
            )
        }

        val warnings = mutableListOf<String>()
        for ((name, expected) in manifest.checksums ?: emptyMap()) {
            val actual: String? = when {
                name.startsWith(ATTACHMENTS_PREFIX) -> {
                    val f = staged.firstOrNull { it.first == name }?.second
                    if (f != null && f.exists()) Hash.sha256(f.readBytes()) else null
                }
                else -> textEntries[name]?.let { Hash.sha256(it) }
            }
            if (actual != null && actual != expected) {
                warnings.add("Контрольная сумма не совпала: $name")
            }
        }

        val snapshot = Snapshot(
            accounts = parseList<Account>(textEntries["data/accounts.jsonl"]),
            categories = parseList<Category>(textEntries["data/categories.jsonl"]),
            merchants = parseList<Merchant>(textEntries["data/merchants.jsonl"]),
            transactions = parseList<Transaction>(textEntries["data/transactions.jsonl"]),
            receipts = parseList<Receipt>(textEntries["data/receipts.jsonl"]),
            receiptItems = parseList<ReceiptItem>(textEntries["data/receipt_items.jsonl"])
        )

        var attachmentsImported = 0
        for ((name, src) in staged) {
            val dst = File(context.filesDir, name)
            dst.parentFile?.mkdirs()
            src.copyTo(dst, overwrite = true)
            attachmentsImported++
        }
        staging.deleteRecursively()

        val mergeResult = when (mode) {
            ImportMode.REPLACE -> {
                repo.replaceAll(snapshot)
                null
            }
            ImportMode.MERGE -> repo.merge(snapshot)
        }

        return ImportReport(
            mode = mode.name,
            accounts = snapshot.accounts.size,
            categories = snapshot.categories.size,
            merchants = snapshot.merchants.size,
            transactions = if (mode == ImportMode.REPLACE) snapshot.transactions.size
            else mergeResult?.importedTransactions ?: 0,
            receipts = if (mode == ImportMode.REPLACE) snapshot.receipts.size
            else mergeResult?.importedReceipts ?: 0,
            receiptItems = if (mode == ImportMode.REPLACE) snapshot.receiptItems.size
            else mergeResult?.importedItems ?: 0,
            attachments = attachmentsImported,
            duplicates = mergeResult?.duplicateTransactions ?: 0,
            conflicts = mergeResult?.conflictTransactions ?: 0,
            errors = 0,
            warnings = warnings
        )
    }

    private inline fun <reified T> parseList(bytes: ByteArray?): List<T> {
        if (bytes == null) return emptyList()
        val result = mutableListOf<T>()
        for (line in String(bytes, Charsets.UTF_8).lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            try {
                result.add(gson.fromJson(trimmed, T::class.java))
            } catch (e: Exception) {
                // пропускаем битую строку
            }
        }
        return result
    }
}
