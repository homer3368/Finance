package com.homer3368.finance.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY dateMillis DESC")
    fun getAll(): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions ORDER BY dateMillis DESC")
    suspend fun getAllOnce(): List<Transaction>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): Transaction?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(t: Transaction)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<Transaction>)

    @Delete
    suspend fun delete(t: Transaction)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    @Query("SELECT * FROM transactions WHERE fingerprint != '' AND fingerprint = :fp LIMIT 1")
    suspend fun findByFingerprint(fp: String): Transaction?

    @Query("SELECT * FROM transactions WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<Transaction>
}

@Dao
interface ReceiptDao {
    @Query("SELECT * FROM receipts ORDER BY createdAt DESC")
    suspend fun getAll(): List<Receipt>

    @Query("SELECT * FROM receipts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): Receipt?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(r: Receipt)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<Receipt>)

    @Query("DELETE FROM receipts")
    suspend fun deleteAll()
}

@Dao
interface ReceiptItemDao {
    @Query("SELECT * FROM receipt_items WHERE transactionId = :transactionId ORDER BY rowid")
    suspend fun getByTransaction(transactionId: String): List<ReceiptItem>

    @Query("SELECT * FROM receipt_items")
    suspend fun getAll(): List<ReceiptItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ReceiptItem)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<ReceiptItem>)

    @Query("DELETE FROM receipt_items")
    suspend fun deleteAll()

    @Query("DELETE FROM receipt_items WHERE transactionId = :transactionId")
    suspend fun deleteByTransaction(transactionId: String)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder, name")
    fun getAll(): Flow<List<Category>>

    @Query("SELECT * FROM categories ORDER BY sortOrder, name")
    suspend fun getAllOnce(): List<Category>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): Category?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(c: Category)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<Category>)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY name")
    suspend fun getAll(): List<Account>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): Account?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(a: Account)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<Account>)

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()
}

@Dao
interface MerchantDao {
    @Query("SELECT * FROM merchants ORDER BY normalizedName")
    suspend fun getAll(): List<Merchant>

    @Query("SELECT * FROM merchants WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): Merchant?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(m: Merchant)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<Merchant>)

    @Query("DELETE FROM merchants")
    suspend fun deleteAll()
}
