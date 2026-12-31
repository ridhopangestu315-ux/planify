package com.example.planify

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.toColorInt
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import com.example.planify.databinding.ItemKartuKegiatanBinding

class AdaptorKegiatan(
    daftarKegiatan: List<ModelKegiatan>,
    private val ketikaCheckboxDiubah: (ModelKegiatan, Boolean) -> Unit,
    private val ketikaItemDitekan: (ModelKegiatan) -> Unit = {},
    private val ketikaMenuDitekan: (ModelKegiatan, View) -> Unit = { _, _ -> }
) : ListAdapter<ModelKegiatan, AdaptorKegiatan.ViewHolderKegiatan>(object : DiffUtil.ItemCallback<ModelKegiatan>() {
    override fun areItemsTheSame(oldItem: ModelKegiatan, newItem: ModelKegiatan) = oldItem.idKegiatan == newItem.idKegiatan
    override fun areContentsTheSame(oldItem: ModelKegiatan, newItem: ModelKegiatan) = oldItem == newItem
}) {
    init { submitList(daftarKegiatan) }

    inner class ViewHolderKegiatan(val binding: ItemKartuKegiatanBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolderKegiatan {
        val binding = ItemKartuKegiatanBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolderKegiatan(binding)
    }

    override fun onBindViewHolder(holder: ViewHolderKegiatan, position: Int) {
        val kegiatan = getItem(position)
        val binding = holder.binding
        binding.teksNamaItemKegiatan.text = kegiatan.namaKegiatan
        binding.teksNamaItemKegiatan.paintFlags = if (kegiatan.sudahSelesai) {
            binding.teksNamaItemKegiatan.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        } else {
            binding.teksNamaItemKegiatan.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        }
        val category = kegiatan.kategori.trim()
        val description = kegiatan.deskripsiKegiatan.trim()
        binding.teksDeskripsiItemKegiatan.text = when {
            category.isNotEmpty() && description.isNotEmpty() -> "$category • $description"
            category.isNotEmpty() -> category
            description.isNotEmpty() -> "Tanpa kategori • $description"
            else -> "Tanpa deskripsi"
        }
        binding.teksTanggalKegiatan.text = kegiatan.tanggalKegiatan
        binding.teksTanggalKegiatan.setTextColor(
            (if (kegiatan.deadlineTerlambat) "#B91C1C" else "#34445F").toColorInt()
        )
        binding.teksDeadlineKegiatan.text = kegiatan.labelDeadline
        binding.teksDeadlineKegiatan.visibility =
            if (kegiatan.labelDeadline.isBlank()) View.GONE else View.VISIBLE
        val (deadlineTextColor, deadlineBackground) = when (kegiatan.labelDeadline) {
            "Terlambat" -> "#B91C1C" to "#FEE2E2"
            "Hari ini" -> "#1D4ED8" to "#DBEAFE"
            "Besok" -> "#B45309" to "#FEF3C7"
            "2 Hari Lagi" -> "#15803D" to "#DCFCE7"
            else -> if (kegiatan.labelDeadline.endsWith(" Hari Lagi")) {
                "#0369A1" to "#E0F2FE"
            } else {
                "#64748B" to "#F1F5F9"
            }
        }
        binding.teksDeadlineKegiatan.setTextColor(deadlineTextColor.toColorInt())
        binding.teksDeadlineKegiatan.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadius = 18f
            setColor(deadlineBackground.toColorInt())
        }
        binding.teksWaktuKegiatan.text = kegiatan.waktuKegiatan
        binding.teksWaktuKegiatan.visibility = if (kegiatan.waktuKegiatan.isBlank()) View.GONE else View.VISIBLE
        binding.teksLampiranKegiatan.text = "${kegiatan.jumlahLampiran} file"
        val lampiranVisibility = if (kegiatan.jumlahLampiran > 0) View.VISIBLE else View.GONE
        binding.iconLampiranKegiatan.visibility = lampiranVisibility
        binding.teksLampiranKegiatan.visibility = lampiranVisibility
        val priorityColor = when (kegiatan.prioritas) {
            "Rendah" -> "#16A34A"
            "Tinggi" -> "#EF4444"
            else -> "#2563EB"
        }
        binding.viewAksenKegiatan.setBackgroundColor(
            (if (kegiatan.sudahSelesai) "#16A34A" else priorityColor).toColorInt()
        )
        binding.teksStatusKegiatan.text = if (kegiatan.sudahSelesai) "Selesai" else "Belum Selesai"
        val statusColor = if (kegiatan.sudahSelesai) "#15803D" else "#1D4ED8"
        binding.teksStatusKegiatan.setTextColor(statusColor.toColorInt())
        binding.teksStatusKegiatan.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadius = 18f
            setColor(if (kegiatan.sudahSelesai) "#DCFCE7".toColorInt() else "#EFF6FF".toColorInt())
            setStroke(1, statusColor.toColorInt())
        }
        binding.checkboxSelesai.setOnCheckedChangeListener(null)
        binding.checkboxSelesai.isChecked = kegiatan.sudahSelesai
        binding.checkboxSelesai.setOnCheckedChangeListener { button, checked ->
            if (checked != kegiatan.sudahSelesai) {
                button.isChecked = kegiatan.sudahSelesai
                ketikaCheckboxDiubah(kegiatan, checked)
            }
        }
        binding.tombolMenuKegiatan.setOnClickListener { ketikaMenuDitekan(kegiatan, it) }
        binding.root.setOnClickListener { ketikaItemDitekan(kegiatan) }
    }

    fun perbaruiData(dataBaru: List<ModelKegiatan>) {
        submitList(dataBaru)
    }
}
