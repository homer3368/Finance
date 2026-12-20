package com.homer3368.finance.util

import java.security.MessageDigest
import java.util.Locale

object Hash {
    fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}

object Dedup {
    fun normalizeMerchant(name: String): String =
        name.trim().lowercase(Locale.getDefault()).replace(Regex("\\s+"), " ")

    /** Отпечаток для транзакций без QR/ФНС: сумма + день + магазин + источник. */
    fun fingerprint(amountCents: Long, dateMillis: Long, merchantName: String, source: String): String =
        Hash.sha256("$amountCents|${dateMillis / 86_400_000L}|${normalizeMerchant(merchantName)}|$source")

    /** Отпечаток по QR/ФНС-данным чека. */
    fun qrFingerprint(qrData: String): String = Hash.sha256(qrData.trim())
}
