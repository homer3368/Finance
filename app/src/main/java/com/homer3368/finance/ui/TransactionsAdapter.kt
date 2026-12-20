package com.homer3368.finance.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.homer3368.finance.R
import com.homer3368.finance.data.Transaction
import com.homer3368.finance.databinding.ItemTransactionBinding
import com.homer3368.finance.util.Formatters

class TransactionsAdapter(
    private val onClick: (Transaction) -> Unit
) : ListAdapter<Transaction, TransactionsAdapter.VH>(Diff) {

    private var categoryNames: Map<String, String> = emptyMap()

    fun setCategories(map: Map<String, String>) {
        categoryNames = map
        notifyDataSetChanged()
    }

    class VH(val binding: ItemTransactionBinding) : RecyclerView.ViewHolder(binding.root)

    object Diff : DiffUtil.ItemCallback<Transaction>() {
        override fun areItemsTheSame(oldItem: Transaction, newItem: Transaction) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Transaction, newItem: Transaction) = oldItem == newItem
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemTransactionBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val t = getItem(position)
        val ctx = holder.binding.root.context
        holder.binding.textMerchant.text =
            t.merchantName.ifBlank { ctx.getString(R.string.unknown_merchant) }
        holder.binding.textAmount.text = Formatters.amount(t.amountCents, t.currency)
        holder.binding.textMeta.text = buildString {
            val cat = categoryNames[t.categoryId]
            if (!cat.isNullOrBlank()) {
                append(cat)
                append(" • ")
            }
            append(Formatters.date(t.dateMillis))
        }
        holder.binding.root.setOnClickListener { onClick(t) }
    }
}
