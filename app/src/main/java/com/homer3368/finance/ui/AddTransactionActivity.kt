package com.homer3368.finance.ui

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.homer3368.finance.App
import com.homer3368.finance.R
import com.homer3368.finance.data.ImportSource
import com.homer3368.finance.data.Receipt
import com.homer3368.finance.data.ReceiptItem
import com.homer3368.finance.data.Transaction
import com.homer3368.finance.databinding.ActivityAddTransactionBinding
import com.homer3368.finance.databinding.DialogItemEditBinding
import com.homer3368.finance.databinding.ItemReceiptItemBinding
import com.homer3368.finance.ocr.OcrEngine
import com.homer3368.finance.parser.QrParser
import com.homer3368.finance.parser.ReceiptParser
import com.homer3368.finance.util.BitmapLoader
import com.homer3368.finance.util.Dedup
import com.homer3368.finance.util.Formatters
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar
import java.util.Locale

class AddTransactionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAddTransactionBinding
    private val repo by lazy { (application as App).repository }

    private var categoryIds = listOf<String>()
    private var accountIds = listOf<String>()

    private var editTransaction: Transaction? = null
    private var photoPath: String? = null
    private var qrData: String? = null
    private var ocrText: String? = null

    private val items = mutableListOf<ReceiptItem>()
    private var dateMillis: Long = System.currentTimeMillis()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddTransactionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val editId = intent.getStringExtra(EXTRA_TRANSACTION_ID)
        supportActionBar?.title = if (editId != null)
            getString(R.string.title_edit_transaction)
        else
            getString(R.string.title_add_transaction)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        binding.btnDate.setOnClickListener { showDatePicker() }
        binding.btnAddItem.setOnClickListener { showItemDialog() }
        binding.btnSave.setOnClickListener { save() }
        updateDateLabel()

        lifecycleScope.launch { loadData() }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private suspend fun loadData() {
        val cats = repo.categoriesOnce()
        categoryIds = cats.map { it.id }
        binding.spinnerCategory.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, cats.map { it.name }
        )

        val accs = repo.accounts()
        accountIds = accs.map { it.id }
        binding.spinnerAccount.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, accs.map { it.name }
        )

        initialize()
    }

    private suspend fun initialize() {
        val editId = intent.getStringExtra(EXTRA_TRANSACTION_ID)
        photoPath = intent.getStringExtra(EXTRA_PHOTO_PATH)
        qrData = intent.getStringExtra(EXTRA_QR_DATA)

        when {
            editId != null -> loadEdit(editId)
            photoPath != null -> setupPhoto()
            qrData != null -> setupQr()
            else -> setupManual()
        }
    }

    private fun showDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
        DatePickerDialog(
            this,
            { _, y, m, d ->
                cal.set(y, m, d)
                dateMillis = cal.timeInMillis
                updateDateLabel()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun updateDateLabel() {
        binding.btnDate.text = Formatters.date(dateMillis)
    }

    private fun setupManual() {
        binding.textSource.text = getString(R.string.source_manual)
    }

    private suspend fun setupQr() {
        binding.textSource.text = getString(R.string.source_qr)
        val data = QrParser.parse(qrData!!)
        if (data == null) {
            Toast.makeText(this, "Не удалось разобрать QR-код", Toast.LENGTH_LONG).show()
            return
        }
        data.totalCents?.let { binding.inputAmount.setText(centsToInput(it)) }
        data.dateMillis?.let { dateMillis = it; updateDateLabel() }
    }

    private suspend fun setupPhoto() {
        binding.textSource.text = getString(R.string.source_photo)
        val path = photoPath ?: return
        try {
            val (bmp, rotation) = BitmapLoader.decode(path)
            val rotated = rotate(bmp, rotation)
            binding.imageReceipt.setImageBitmap(rotated)
            binding.imageReceipt.visibility = View.VISIBLE

            val text = OcrEngine.recognize(rotated)
            ocrText = text
            if (text.isBlank()) {
                Toast.makeText(this, R.string.ocr_failed, Toast.LENGTH_LONG).show()
                return
            }
            val parsed = ReceiptParser.parse(text)
            parsed.totalCents?.let { binding.inputAmount.setText(centsToInput(it)) }
            parsed.dateMillis?.let { dateMillis = it; updateDateLabel() }
            parsed.merchantName?.let {
                if (binding.inputMerchant.text.isNullOrBlank()) binding.inputMerchant.setText(it)
            }
            for (p in parsed.items) {
                val unit = if (p.quantity > 0) Math.round(p.totalCents / p.quantity) else p.totalCents
                items.add(
                    ReceiptItem(
                        id = repo.newId(),
                        name = p.name,
                        quantity = p.quantity,
                        unitPriceCents = unit,
                        totalCents = p.totalCents
                    )
                )
            }
            renderItems()
        } catch (e: Exception) {
            Toast.makeText(this, R.string.ocr_failed, Toast.LENGTH_LONG).show()
        }
    }

    private suspend fun loadEdit(id: String) {
        val txn = repo.transactionById(id) ?: return
        editTransaction = txn
        binding.textSource.text = sourceLabel(txn.source)
        binding.inputAmount.setText(centsToInput(txn.amountCents))
        binding.inputMerchant.setText(txn.merchantName)
        binding.inputComment.setText(txn.comment)
        dateMillis = txn.dateMillis
        updateDateLabel()

        categoryIds.indexOf(txn.categoryId ?: "").takeIf { it >= 0 }
            ?.let { binding.spinnerCategory.setSelection(it) }
        accountIds.indexOf(txn.accountId ?: "").takeIf { it >= 0 }
            ?.let { binding.spinnerAccount.setSelection(it) }

        items.clear()
        items.addAll(repo.itemsForTransaction(id))
        renderItems()

        val receipt = txn.receiptId?.let { repo.receiptById(it) }
        val rel = receipt?.relativePath
        if (rel != null) {
            val f = File(filesDir, rel)
            if (f.exists()) {
                val (bmp, rotation) = BitmapLoader.decode(f.absolutePath)
                binding.imageReceipt.setImageBitmap(rotate(bmp, rotation))
                binding.imageReceipt.visibility = View.VISIBLE
            }
        }
    }

    private fun rotate(bmp: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bmp
        val m = Matrix()
        m.postRotate(degrees.toFloat())
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    private fun renderItems() {
        binding.itemsContainer.removeAllViews()
        for (item in items) {
            val row = ItemReceiptItemBinding.inflate(layoutInflater, binding.itemsContainer, false)
            row.textItemName.text = item.name
            row.textItemDetails.text =
                if (item.quantity != 1.0)
                    "${formatQty(item.quantity)} × ${Formatters.amount(item.unitPriceCents)}"
                else
                    Formatters.amount(item.unitPriceCents)
            row.textItemTotal.text = Formatters.amount(item.totalCents)
            row.btnRemove.setOnClickListener {
                items.removeAll { it.id == item.id }
                renderItems()
            }
            binding.itemsContainer.addView(row.root)
        }
    }

    private fun showItemDialog() {
        val dialogView = DialogItemEditBinding.inflate(layoutInflater)
        AlertDialog.Builder(this)
            .setTitle(R.string.item_edit_title)
            .setView(dialogView.root)
            .setPositiveButton(R.string.action_save) { _, _ ->
                val name = dialogView.editName.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton
                val qty = dialogView.editQty.text.toString().replace(",", ".").toDoubleOrNull() ?: 1.0
                val unitCents = parseAmountInput(dialogView.editPrice.text.toString()) ?: 0L
                val total = Math.round(qty * unitCents)
                items.add(
                    ReceiptItem(
                        id = repo.newId(),
                        name = name,
                        quantity = qty,
                        unitPriceCents = unitCents,
                        totalCents = total
                    )
                )
                renderItems()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun save() {
        val amountCents = parseAmountInput(binding.inputAmount.text.toString())
        if (amountCents == null || amountCents == 0L) {
            binding.inputAmountLayout.error = getString(R.string.error_amount)
            return
        }
        binding.inputAmountLayout.error = null

        val merchantName = binding.inputMerchant.text.toString().trim()
        val categoryId = categoryIds.getOrNull(binding.spinnerCategory.selectedItemPosition)
        val accountId = accountIds.getOrNull(binding.spinnerAccount.selectedItemPosition)
        val comment = binding.inputComment.text.toString().trim()

        lifecycleScope.launch {
            val now = System.currentTimeMillis()
            val isEdit = editTransaction != null
            val txnId = editTransaction?.id ?: repo.newId()

            var receiptId = editTransaction?.receiptId
            val receipt = buildReceipt(txnId, now)
            if (receipt != null) {
                repo.receiptDao.insert(receipt)
                receiptId = receipt.id
            }

            val source = when {
                qrData != null -> ImportSource.QR
                photoPath != null -> ImportSource.PHOTO
                editTransaction != null -> editTransaction!!.source
                else -> ImportSource.MANUAL
            }

            val fingerprint = if (qrData != null) Dedup.qrFingerprint(qrData!!)
            else Dedup.fingerprint(amountCents, dateMillis, merchantName, source)

            val txn = Transaction(
                id = txnId,
                amountCents = amountCents,
                dateMillis = dateMillis,
                merchantId = null,
                merchantName = merchantName,
                categoryId = categoryId,
                accountId = accountId,
                comment = comment,
                source = source,
                receiptId = receiptId,
                fingerprint = fingerprint,
                createdAt = editTransaction?.createdAt ?: now,
                updatedAt = now
            )

            val finalItems = items.map { it.copy(transactionId = txnId, receiptId = receiptId) }

            if (isEdit) repo.updateTransaction(txn, finalItems)
            else repo.addTransaction(txn, finalItems)

            finish()
        }
    }

    private fun buildReceipt(txnId: String, now: Long): Receipt? {
        return when {
            photoPath != null -> {
                val src = File(photoPath!!)
                val ext = src.extension.ifEmpty { "jpg" }
                val fileName = "receipt_$txnId.$ext"
                val rel = "attachments/$fileName"
                val dst = File(filesDir, rel)
                dst.parentFile?.mkdirs()
                if (src.absolutePath != dst.absolutePath && src.exists()) {
                    src.copyTo(dst, overwrite = true)
                    src.delete()
                }
                Receipt(
                    id = repo.newId(),
                    transactionId = txnId,
                    sourceType = ImportSource.PHOTO,
                    fileName = fileName,
                    relativePath = rel,
                    ocrText = ocrText,
                    totalCents = parseAmountInput(binding.inputAmount.text.toString()),
                    status = "CONFIRMED",
                    createdAt = now
                )
            }
            qrData != null -> Receipt(
                id = repo.newId(),
                transactionId = txnId,
                sourceType = ImportSource.QR,
                qrData = qrData,
                fnsData = qrData,
                totalCents = parseAmountInput(binding.inputAmount.text.toString()),
                status = "CONFIRMED",
                createdAt = now
            )
            else -> null
        }
    }

    private fun centsToInput(cents: Long): String {
        val sign = if (cents < 0) "-" else ""
        val whole = Math.abs(cents) / 100
        val frac = Math.abs(cents) % 100
        return "$sign$whole,${frac.toString().padStart(2, '0')}"
    }

    private fun parseAmountInput(text: String): Long? {
        val cleaned = text.trim().replace(" ", "").replace(",", ".")
        val d = cleaned.toDoubleOrNull() ?: return null
        return Math.round(d * 100)
    }

    private fun sourceLabel(source: String): String = when (source) {
        ImportSource.PHOTO -> getString(R.string.source_photo)
        ImportSource.QR -> getString(R.string.source_qr)
        ImportSource.SCAN -> getString(R.string.source_scan)
        ImportSource.EMAIL -> getString(R.string.source_email)
        else -> getString(R.string.source_manual)
    }

    private fun formatQty(q: Double): String =
        if (q == q.toLong().toDouble()) q.toLong().toString()
        else String.format(Locale.getDefault(), "%.2f", q).trimEnd('0').trimEnd('.')

    companion object {
        const val EXTRA_TRANSACTION_ID = "extra_transaction_id"
        const val EXTRA_PHOTO_PATH = "extra_photo_path"
        const val EXTRA_QR_DATA = "extra_qr_data"
    }
}
