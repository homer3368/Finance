package com.homer3368.finance.ui

import android.graphics.Color
import android.os.Bundle
import android.view.MenuItem
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.homer3368.finance.App
import com.homer3368.finance.R
import com.homer3368.finance.databinding.ActivityAnalyticsBinding
import com.homer3368.finance.util.Formatters
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AnalyticsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAnalyticsBinding
    private val repo by lazy { (application as App).repository }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAnalyticsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = getString(R.string.title_analytics)
        load()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun load() {
        lifecycleScope.launch {
            val txns = repo.transactionDao.getAllOnce()
            val categoryNames = repo.categoriesOnce().associate { it.id to it.name }

            val byCategory = linkedMapOf<String, Long>()
            for (t in txns) {
                val id = t.categoryId ?: continue
                byCategory[id] = (byCategory[id] ?: 0L) + t.amountCents
            }
            binding.categoriesContainer.removeAllViews()
            if (byCategory.isEmpty()) {
                binding.categoriesContainer.addView(makeEmpty())
            } else {
                for ((id, sum) in byCategory.entries.sortedByDescending { it.value }) {
                    binding.categoriesContainer.addView(
                        makeRow(categoryNames[id] ?: getString(R.string.unknown_merchant), sum)
                    )
                }
            }

            val monthFmt = SimpleDateFormat("yyyy-MM", Locale.getDefault())
            val byMonth = linkedMapOf<String, Long>()
            for (t in txns) {
                val key = monthFmt.format(Date(t.dateMillis))
                byMonth[key] = (byMonth[key] ?: 0L) + t.amountCents
            }
            binding.monthsContainer.removeAllViews()
            if (byMonth.isEmpty()) {
                binding.monthsContainer.addView(makeEmpty())
            } else {
                for ((key, sum) in byMonth.entries.sortedByDescending { it.key }) {
                    binding.monthsContainer.addView(makeRow(Formatters.monthLabel(key), sum))
                }
            }
        }
    }

    private fun makeRow(label: String, cents: Long): TextView = TextView(this).apply {
        text = "$label    ${Formatters.amount(cents)}"
        textSize = 15f
        setTextColor(Color.BLACK)
        val pad = (8 * resources.displayMetrics.density).toInt()
        setPadding(0, pad, 0, pad)
    }

    private fun makeEmpty(): TextView = TextView(this).apply {
        text = getString(R.string.analytics_no_data)
        textSize = 14f
        setTextColor(Color.GRAY)
    }
}
