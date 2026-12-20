package com.homer3368.finance.ui

import android.net.Uri
import android.os.Bundle
import android.view.MenuItem
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.homer3368.finance.App
import com.homer3368.finance.R
import com.homer3368.finance.backup.BackupManager
import com.homer3368.finance.backup.ImportMode
import com.homer3368.finance.databinding.ActivityBackupBinding
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BackupActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBackupBinding
    private val repo by lazy { (application as App).repository }
    private val backupManager by lazy { BackupManager(this, repo) }

    private var pendingExportLight = false
    private var pendingImportUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBackupBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = getString(R.string.title_backup)

        binding.btnExportFull.setOnClickListener { exportZip(light = false) }
        binding.btnExportLight.setOnClickListener { exportZip(light = true) }
        binding.btnExportCsv.setOnClickListener { exportCsv() }
        binding.btnImport.setOnClickListener { chooseImport() }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun exportZip(light: Boolean) {
        pendingExportLight = light
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        exportZipLauncher.launch("finance-backup-$date.zip")
    }

    private val exportZipLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri == null) return@registerForActivityResult
            val light = pendingExportLight
            lifecycleScope.launch {
                try {
                    val out = contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Не удалось открыть файл")
                    val counts = out.use { backupManager.export(it, light) }
                    binding.textStatus.text = getString(R.string.backup_exported) +
                        ": ${counts.transactions} операций, ${counts.attachments} вложений"
                    Toast.makeText(this@BackupActivity, R.string.backup_exported, Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    binding.textStatus.text = "Ошибка: ${e.message ?: "?"}"
                }
            }
        }

    private fun exportCsv() {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        csvLauncher.launch("finance-export-$date.csv")
    }

    private val csvLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri == null) return@registerForActivityResult
            lifecycleScope.launch {
                try {
                    val txns = repo.transactionDao.getAllOnce()
                    val cats = repo.categoriesOnce().associate { it.id to it.name }
                    val sb = StringBuilder()
                    sb.append("date;merchant;category;amount;source;comment\n")
                    for (t in txns) {
                        sb.append(SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(t.dateMillis)))
                            .append(';').append(csv(t.merchantName))
                            .append(';').append(csv(cats[t.categoryId] ?: ""))
                            .append(';').append(formatCsvAmount(t.amountCents))
                            .append(';').append(csv(t.source))
                            .append(';').append(csv(t.comment))
                            .append('\n')
                    }
                    val out = contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Не удалось открыть файл")
                    out.use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) }
                    Toast.makeText(this@BackupActivity, "CSV сохранён", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    binding.textStatus.text = "Ошибка: ${e.message ?: "?"}"
                }
            }
        }

    private fun csv(s: String): String = "\"" + s.replace("\"", "\"\"") + "\""

    private fun formatCsvAmount(cents: Long): String {
        val sign = if (cents < 0) "-" else ""
        val whole = Math.abs(cents) / 100
        val frac = Math.abs(cents) % 100
        return "$sign$whole.${frac.toString().padStart(2, '0')}"
    }

    private fun chooseImport() {
        importLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
    }

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            pendingImportUri = uri
            val modes = arrayOf(
                getString(R.string.import_mode_replace),
                getString(R.string.import_mode_merge)
            )
            AlertDialog.Builder(this)
                .setTitle(R.string.backup_import)
                .setMessage(R.string.backup_before_import)
                .setItems(modes) { _, which ->
                    runImport(if (which == 0) ImportMode.REPLACE else ImportMode.MERGE)
                }
                .setNegativeButton(R.string.action_cancel, null)
                .show()
        }

    private fun runImport(mode: ImportMode) {
        val uri = pendingImportUri ?: return
        lifecycleScope.launch {
            try {
                val input = contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Не удалось открыть файл")
                val report = input.use { backupManager.import(it, mode) }
                binding.textStatus.text = report.summary()
                Toast.makeText(this@BackupActivity, R.string.backup_imported, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                binding.textStatus.text = "Ошибка: ${e.message ?: "?"}"
            }
        }
    }
}
