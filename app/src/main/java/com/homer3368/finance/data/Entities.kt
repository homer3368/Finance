package com.homer3368.finance.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Источники поступления транзакции (см. ImportSource в ТЗ). */
object ImportSource {
    const val MANUAL = "MANUAL"
    const val PHOTO = "PHOTO"
    const val SCAN = "SCAN"
    const val QR = "QR"
    const val EMAIL = "EMAIL"
}

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey val id: String,
    val name: String,
    val color: Int? = null,
    val sortOrder: Int = 0
)

@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey val id: String,
    val name: String,
    val type: String = "CARD", // CASH | CARD | OTHER
    val currency: String = "RUB"
)

@Entity(tableName = "merchants")
data class Merchant(
    @PrimaryKey val id: String,
    val name: String,
    val normalizedName: String = ""
)

@Entity(tableName = "transactions")
data class Transaction(
    @PrimaryKey val id: String,
    val amountCents: Long,
    val currency: String = "RUB",
    val dateMillis: Long,
    val merchantId: String? = null,
    val merchantName: String = "",
    val categoryId: String? = null,
    val accountId: String? = null,
    val comment: String = "",
    val source: String = ImportSource.MANUAL,
    val receiptId: String? = null,
    val fingerprint: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@Entity(tableName = "receipts")
data class Receipt(
    @PrimaryKey val id: String,
    val transactionId: String? = null,
    val sourceType: String = ImportSource.PHOTO,
    val fileName: String? = null,
    val relativePath: String? = null,
    val qrData: String? = null,
    val fnsData: String? = null,
    val ocrText: String? = null,
    val totalCents: Long? = null,
    val status: String = "DRAFT",
    val createdAt: Long = 0L
)

@Entity(tableName = "receipt_items")
data class ReceiptItem(
    @PrimaryKey val id: String,
    val transactionId: String? = null,
    val receiptId: String? = null,
    val name: String,
    val quantity: Double = 1.0,
    val unitPriceCents: Long = 0,
    val discountCents: Long = 0,
    val totalCents: Long = 0,
    val ndsPercent: Double = 0.0
)
