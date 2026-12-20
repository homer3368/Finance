package com.homer3368.finance

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.homer3368.finance.databinding.ActivityMainBinding
import com.homer3368.finance.ui.AddTransactionActivity
import com.homer3368.finance.ui.AnalyticsActivity
import com.homer3368.finance.ui.BackupActivity
import com.homer3368.finance.ui.TransactionDetailActivity
import com.homer3368.finance.ui.TransactionsAdapter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: TransactionsAdapter
    private val repo by lazy { (application as App).repository }

    private var pendingPhotoFile: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        adapter = TransactionsAdapter { tx -> openDetail(tx.id) }
        binding.recycler.layoutManager = LinearLayoutManager(this)
        binding.recycler.adapter = adapter
        binding.fabAdd.setOnClickListener { showAddSheet() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    repo.categories.collect { list ->
                        adapter.setCategories(list.associate { it.id to it.name })
                    }
                }
                launch {
                    repo.transactions.collect { list ->
                        adapter.submitList(list)
                        binding.emptyView.visibility =
                            if (list.isEmpty()) View.VISIBLE else View.GONE
                    }
                }
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_analytics -> {
                startActivity(Intent(this, AnalyticsActivity::class.java))
                true
            }
            R.id.action_backup -> {
                startActivity(Intent(this, BackupActivity::class.java))
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun openDetail(id: String) {
        startActivity(
            Intent(this, TransactionDetailActivity::class.java)
                .putExtra(TransactionDetailActivity.EXTRA_ID, id)
        )
    }

    private fun showAddSheet() {
        val dialog = BottomSheetDialog(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val actions = listOf(
                getString(R.string.action_add_manual) to { startManual() },
                getString(R.string.action_add_photo) to { startPhoto() },
                getString(R.string.action_add_qr) to { startQr() }
            )
            for ((title, action) in actions) {
                addView(TextView(context).apply {
                    text = title
                    textSize = 18f
                    setTextColor(ContextCompat.getColor(context, android.R.color.black))
                    val pad = (16 * resources.displayMetrics.density).toInt()
                    setPadding(pad, pad, pad, pad)
                    setOnClickListener { dialog.dismiss(); action() }
                })
            }
        }
        dialog.setContentView(container)
        dialog.show()
    }

    private fun startManual() {
        startActivity(Intent(this, AddTransactionActivity::class.java))
    }

    private fun startPhoto() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        } else {
            launchCamera()
        }
    }

    private fun launchCamera() {
        val dir = File(filesDir, "attachments").apply { mkdirs() }
        val photoFile = File(dir, "photo_${System.currentTimeMillis()}.jpg")
        pendingPhotoFile = photoFile
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", photoFile)
        takePictureLauncher.launch(uri)
    }

    private fun startQr() {
        val options = ScanOptions().apply {
            setPrompt("Наведите на QR-код чека")
            setBeepEnabled(false)
        }
        qrLauncher.launch(options)
    }

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) launchCamera()
            else Toast.makeText(this, "Нужен доступ к камере", Toast.LENGTH_SHORT).show()
        }

    private val takePictureLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            val f = pendingPhotoFile
            if (success && f != null && f.exists()) {
                startActivity(
                    Intent(this, AddTransactionActivity::class.java)
                        .putExtra(AddTransactionActivity.EXTRA_PHOTO_PATH, f.absolutePath)
                )
            }
        }

    private val qrLauncher = registerForActivityResult(ScanContract()) { result ->
        val raw = result?.contents
        if (!raw.isNullOrEmpty()) {
            startActivity(
                Intent(this, AddTransactionActivity::class.java)
                    .putExtra(AddTransactionActivity.EXTRA_QR_DATA, raw)
            )
        }
    }
}
