package com.aegis.scan

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import java.io.File

data class ThreatItem(val path: String) {
    val name: String get() = File(path).name
}

class ThreatAdapter(
    private val onQuarantine: (ThreatItem) -> Unit,
    private val onDelete: (ThreatItem) -> Unit
) : ListAdapter<ThreatItem, ThreatAdapter.VH>(DIFF) {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val tvName: TextView = v.findViewById(R.id.tvThreatName)
        val tvPath: TextView = v.findViewById(R.id.tvThreatPath)
        val btnQuarantine: MaterialButton = v.findViewById(R.id.btnQuarantine)
        val btnDelete: MaterialButton = v.findViewById(R.id.btnDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_threat, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        holder.tvName.text = "⚠ ${item.name}"
        holder.tvPath.text = item.path
        holder.btnQuarantine.setOnClickListener { onQuarantine(item) }
        holder.btnDelete.setOnClickListener { onDelete(item) }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<ThreatItem>() {
            override fun areItemsTheSame(a: ThreatItem, b: ThreatItem) = a.path == b.path
            override fun areContentsTheSame(a: ThreatItem, b: ThreatItem) = a == b
        }
    }
}
