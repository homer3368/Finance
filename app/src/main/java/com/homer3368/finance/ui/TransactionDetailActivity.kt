package com.homer3368.finance.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.homer3368.finance.App
import com.homer3368.finance.R
import com.homer3368.finance.data.ImportSource
import com.homer3368.finance.databinding.ActivityTransactionDetailBinding
import com.homer3368.finance.databinding.ItemReceiptItemBinding
import com.homer3368.finance.util.BitmapLoader
import com.homer3368.finance.util.Formatters
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

class TransactionDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTransactionDetailBinding
    private val repo by lazy { (application as App).repository }
    private var txnId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTransactionDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = getString(R.string.title_detail)

        txnId = intent.getStringExtra(EXTRA_ID)
        if (txnId == null) {
            finish()
            return
        }
        load()
    }

    private fun load() {
        lifecycleScope.launch {
            val txn = repo.transactionById(txnId!!)
            if (txn == null) {
                finish()
                return@launch
            }
            val items = repo.itemsForTransaction(txn.id)
            val categories = repo.categoriesOnce()
            val accounts = repo.accounts()

            binding.textAmount.text = Formatters.amount(txn.amountCents, txn.currency)
            binding.textMerchant.text = txn.merchantName.ifBlank { getString(R.string.unknown_merchant) }

            val categoryName = categories.firstOrNull { it.id == txn.categoryId }?.name ?: ""
            val accountName = accounts.firstOrNull { it.id == txn.accountId }?.name ?: ""
            binding.textMeta.text = buildString {
                append(Formatters.date(txn.dateMillis))
                if (categoryName.isNotBlank()) { append(" • "); append(categoryName) }
                if (accountName.isNotBlank()) { append(" • "); append(accountName) }
            }
            binding.textSource.text = sourceLabel(txn.source)

            if (txn.comment.isNotBlank()) {
                binding.textComment.text = txn.comment
                binding.textComment.visibility = View.VISIBLE
            }

            if (items.isNotEmpty()) {
                binding.itemsHeader.visibility = View.VISIBLE
                for (item in items) {
                    val row = ItemReceiptItemBinding.inflate(layoutInflater, binding.itemsContainer, false)
                    row.textItemName.text = item.name
                    row.textItemDetails.text =
                        if (item.quantity != 1.0)
                            "${formatQty(item.quantity)} × ${Formatters.amount(item.unitPriceCents)}"
                        else
                            Formatters.amount(item.unitPriceCents)
                    row.textItemTotal.text = Formatters.amount(item.totalCents)
                    row.btnRemove.visibility = View.GONE
                    binding.itemsContainer.addView(row.root)
                }
            }

            val receipt = txn.receiptId?.let { repo.receiptById(it) }
            val rel = receipt?.relativePath
            if (rel != null) {
                val f = File(filesDir, rel)
                if (f.exists()) {
                    val (bmp, rotation) = BitmapLoader.decode(f.absolutePath, 1200)
                    binding.imageReceipt.setImageBitmap(rotate(bmp, rotation))
                    binding.imageReceipt.visibility = View.VISIBLE
                }
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, MENU_EDIT, 0, R.string.action_edit).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        menu.add(0, MENU_DELETE, 0, R.string.action_delete).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> { finish(); true }
            MENU_EDIT -> { edit(); true }
            MENU_DELETE -> { confirmDelete(); true }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun edit() {
        startActivity(
            Intent(this, AddTransactionActivity::class.java)
                .putExtra(AddTransactionActivity.EXTRA_TRANSACTION_ID, txnId)
        )
    }

    private fun confirmDelete() {
        AlertDialog.Builder(this)
            .setTitle(R.string.confirm_delete_title)
            .setMessage(R.string.confirm_delete_message)
            .setPositiveButton(R.string.action_delete) { _, _ -> delete() }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun delete() {
        lifecycleScope.launch {
            val txn = repo.transactionById(txnId!!)
            if (txn != null) repo.deleteTransaction(txn)
            finish()
        }
    }

    private fun rotate(bmp: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bmp
        val m = Matrix()
        m.postRotate(degrees.toFloat())
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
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
        const val EXTRA_ID = "extra_id"
        private const val MENU_EDIT = 1
        private const val MENU_DELETE = 2
    }
}
