package com.example.planify

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.ImageButton
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.planify.inti.jaringan.JadwalDto
import java.util.Locale

class AdaptorJadwal(
    private var items: List<JadwalDto>,
    private val onClick: (JadwalDto) -> Unit,
    private val onLongClick: (JadwalDto) -> Unit
) : RecyclerView.Adapter<AdaptorJadwal.JadwalViewHolder>() {
    class JadwalViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.teksNamaJadwalItem)
        val subtitle: TextView = view.findViewById(R.id.teksInfoJadwalItem)
        val time: TextView = view.findViewById(R.id.teksInfoWaktuJadwalItem)
        val reminderRow: View = view.findViewById(R.id.barisPengingatJadwalItem)
        val edit: ImageButton = view.findViewById(R.id.tombolEditJadwalItem)
        val delete: ImageButton = view.findViewById(R.id.tombolHapusJadwalItem)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): JadwalViewHolder {
        val view = android.view.LayoutInflater.from(parent.context).inflate(R.layout.item_kartu_jadwal, parent, false)
        return JadwalViewHolder(view)
    }

    override fun onBindViewHolder(holder: JadwalViewHolder, position: Int) {
        val item = items[position]
        holder.title.text = item.namaJadwal
        val end = item.jamSelesai?.take(5)?.let { "– $it" }.orEmpty()
        holder.time.text = "${item.jamMulai.take(5)} $end"
        val keterangan = item.keterangan?.trim().orEmpty()
        holder.subtitle.text = keterangan
        holder.reminderRow.visibility = if (keterangan.isEmpty()) View.GONE else View.VISIBLE
        holder.title.setTextColor(ContextCompat.getColor(holder.itemView.context, R.color.dashboard_text_primary))
        holder.subtitle.setTextColor(ContextCompat.getColor(holder.itemView.context, R.color.dashboard_text_secondary))
        holder.itemView.setOnClickListener { onClick(item) }
        holder.edit.setOnClickListener { onClick(item) }
        holder.delete.setOnClickListener { onLongClick(item) }
    }

    override fun getItemCount(): Int = items.size

    fun update(items: List<JadwalDto>) {
        this.items = items
        notifyDataSetChanged()
    }
}
