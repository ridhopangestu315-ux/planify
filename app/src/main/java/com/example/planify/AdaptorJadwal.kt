package com.example.planify

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.planify.inti.jaringan.JadwalDto
import java.util.Locale

class AdaptorJadwal(
    private var items: List<JadwalDto>,
    private val onClick: (JadwalDto) -> Unit,
    private val onLongClick: (JadwalDto) -> Unit
) : RecyclerView.Adapter<AdaptorJadwal.JadwalViewHolder>() {
    class JadwalViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(android.R.id.text1)
        val subtitle: TextView = view.findViewById(android.R.id.text2)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): JadwalViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(android.R.layout.simple_list_item_2, parent, false)
        return JadwalViewHolder(view)
    }

    override fun onBindViewHolder(holder: JadwalViewHolder, position: Int) {
        val item = items[position]
        holder.title.text = item.namaJadwal
        val end = item.jamSelesai?.take(5)?.let { "– $it" }.orEmpty()
        val reminder = if (item.pengingatAktif != 0) " • pengingat ${item.pengingatMenit} menit" else ""
        holder.subtitle.text = "${item.jamMulai.take(5)} $end$reminder"
        holder.itemView.setOnClickListener { onClick(item) }
        holder.itemView.setOnLongClickListener { onLongClick(item); true }
    }

    override fun getItemCount(): Int = items.size

    fun update(items: List<JadwalDto>) {
        this.items = items
        notifyDataSetChanged()
    }
}
