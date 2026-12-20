package com.homer3368.finance.data

import kotlinx.coroutines.flow.Flow
import java.util.UUID

/**
 * Снимок всей истории для экспорта/импорта.
 * Аналитика не переносится как данные — она пересчитывается после импорта.
 */
data class Snapshot(
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val merchants: List<Merchant> = emptyList(),
    val transactions: List<Transaction> = emptyList(),
    val receipts: List<Receipt> = emptyList(),
    val receiptItems: List<ReceiptItem> = emptyList()
)

data class MergeResult(
    val importedTransactions: Int = 0,
    val duplicateTransactions: Int = 0,
    val conflictTransactions: Int = 0,
    val importedReceipts: Int = 0,
    val importedItems: Int = 0
)

class FinanceRepository(private val db: AppDatabase) {

    val transactionDao = db.transactionDao()
    val receiptDao = db.receiptDao()
    val receiptItemDao = db.receiptItemDao()
    val categoryDao = db.categoryDao()
    val accountDao = db.accountDao()
    val merchantDao = db.merchantDao()

    val transactions: Flow<List<Transaction>> = transactionDao.getAll()
    val categories: Flow<List<Category>> = categoryDao.getAll()

    fun newId(): String = UUID.randomUUID().toString()

    /** Стартовые справочники при первом запуске. */
    suspend fun seedDefaultsIfEmpty() {
        if (categoryDao.getAllOnce().isEmpty()) {
            categoryDao.insertAll(
                listOf(
                    Category(newId(), "Продукты", null, 0),
                    Category(newId(), "Транспорт", null, 1),
                    Category(newId(), "Кафе и рестораны", null, 2),
                    Category(newId(), "ЖКХ", null, 3),
                    Category(newId(), "Здоровье", null, 4),
                    Category(newId(), "Развлечения", null, 5),
                    Category(newId(), "Одежда", null, 6),
                    Category(newId(), "Дом", null, 7),
                    Category(newId(), "Прочее", null, 8)
                )
            )
        }
        if (accountDao.getAll().isEmpty()) {
            accountDao.insertAll(
                listOf(
                    Account(newId(), "Наличные", "CASH"),
                    Account(newId(), "Карта", "CARD")
                )
            )
        }
    }

    suspend fun addTransaction(t: Transaction, items: List<ReceiptItem>) {
        transactionDao.insert(t)
        if (items.isNotEmpty()) receiptItemDao.insertAll(items)
    }

    suspend fun updateTransaction(t: Transaction, items: List<ReceiptItem>) {
        transactionDao.insert(t)
        receiptItemDao.deleteByTransaction(t.id)
        if (items.isNotEmpty()) receiptItemDao.insertAll(items)
    }

    suspend fun deleteTransaction(t: Transaction) {
        transactionDao.delete(t)
        receiptItemDao.deleteByTransaction(t.id)
    }

    suspend fun categoriesOnce(): List<Category> = categoryDao.getAllOnce()
    suspend fun accounts(): List<Account> = accountDao.getAll()
    suspend fun merchants(): List<Merchant> = merchantDao.getAll()
    suspend fun itemsForTransaction(id: String): List<ReceiptItem> = receiptItemDao.getByTransaction(id)
    suspend fun transactionById(id: String): Transaction? = transactionDao.getById(id)
    suspend fun receiptById(id: String): Receipt? = receiptDao.getById(id)

    suspend fun upsertCategory(c: Category) = categoryDao.insert(c)
    suspend fun upsertAccount(a: Account) = accountDao.insert(a)
    suspend fun upsertMerchant(m: Merchant) = merchantDao.insert(m)

    suspend fun snapshot(): Snapshot = Snapshot(
        accounts = accountDao.getAll(),
        categories = categoryDao.getAllOnce(),
        merchants = merchantDao.getAll(),
        transactions = transactionDao.getAllOnce(),
        receipts = receiptDao.getAll(),
        receiptItems = receiptItemDao.getAll()
    )

    /** Режим «Заменить всё». */
    suspend fun replaceAll(s: Snapshot) {
        db.clearAllTables()
        accountDao.insertAll(s.accounts)
        categoryDao.insertAll(s.categories)
        merchantDao.insertAll(s.merchants)
        transactionDao.insertAll(s.transactions)
        receiptDao.insertAll(s.receipts)
        receiptItemDao.insertAll(s.receiptItems)
    }

    /**
     * Режим «Объединить». Дедупликация по стабильному ID и отпечатку:
     * одинаковый ID + одинаковое содержимое = дубль (пропуск);
     * одинаковый ID + разное содержимое = конфликт (оставляем текущее).
     */
    suspend fun merge(s: Snapshot): MergeResult {
        var importedTx = 0
        var dupTx = 0
        var conflictTx = 0
        var importedReceipts = 0
        var importedItems = 0

        // Справочники: upsert по ID (REPLACE).
        accountDao.insertAll(s.accounts)
        categoryDao.insertAll(s.categories)
        merchantDao.insertAll(s.merchants)

        for (r in s.receipts) {
            if (receiptDao.getById(r.id) == null) {
                receiptDao.insert(r)
                importedReceipts++
            }
        }

        val importedTxnIds = mutableSetOf<String>()
        for (t in s.transactions) {
            val existing = transactionDao.getById(t.id)
            when {
                existing != null && existing == t -> dupTx++
                existing != null -> conflictTx++
                t.fingerprint.isNotEmpty() && transactionDao.findByFingerprint(t.fingerprint) != null -> dupTx++
                else -> {
                    transactionDao.insert(t)
                    importedTx++
                    importedTxnIds.add(t.id)
                }
            }
        }

        for (item in s.receiptItems) {
            if (item.transactionId in importedTxnIds) {
                receiptItemDao.insert(item)
                importedItems++
            }
        }

        return MergeResult(importedTx, dupTx, conflictTx, importedReceipts, importedItems)
    }
}
