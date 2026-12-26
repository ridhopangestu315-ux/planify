package com.example.planify

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.toColorInt
import androidx.recyclerview.widget.RecyclerView
import com.example.planify.databinding.ItemKartuKegiatanBinding

class AdaptorKegiatan(
    private var daftarKegiatan: List<ModelKegiatan>,
    private val ketikaCheckboxDiubah: (ModelKegiatan, Boolean) -> Unit,
    private val ketikaItemDitekan: (ModelKegiatan) -> Unit = {},
    private val ketikaMenuDitekan: (ModelKegiatan, View) -> Unit = { _, _ -> }
) : RecyclerView.Adapter<AdaptorKegiatan.ViewHolderKegiatan>() {
    inner class ViewHolderKegiatan(val binding: ItemKartuKegiatanBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolderKegiatan {
        val binding = ItemKartuKegiatanBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolderKegiatan(binding)
    }

    override fun onBindViewHolder(holder: ViewHolderKegiatan, position: Int) {
        val kegiatan = daftarKegiatan[position]
        val binding = holder.binding
        binding.teksNamaItemKegiatan.text = kegiatan.namaKegiatan
        binding.teksNamaItemKegiatan.paintFlags = if (kegiatan.sudahSelesai) {
            binding.teksNamaItemKegiatan.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        } else {
            binding.teksNamaItemKegiatan.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        }
        binding.teksDeskripsiItemKegiatan.text = kegiatan.deskripsiKegiatan.ifBlank { "Tanpa deskripsi" }
        binding.teksTanggalKegiatan.text = kegiatan.tanggalKegiatan
        binding.teksWaktuKegiatan.text = kegiatan.waktuKegiatan
        binding.teksWaktuKegiatan.visibility = if (kegiatan.waktuKegiatan.isBlank()) View.GONE else View.VISIBLE
        binding.teksLampiranKegiatan.text = "${kegiatan.jumlahLampiran} file"
        binding.teksLampiranKegiatan.visibility = if (kegiatan.jumlahLampiran > 0) View.VISIBLE else View.GONE
        val priorityColor = when (kegiatan.prioritas) {
            "Rendah" -> "#16A34A"
            "Tinggi" -> "#EF4444"
            else -> "#2563EB"
        }
        binding.viewAksenKegiatan.setBackgroundColor(priorityColor.toColorInt())
        binding.teksPrioritasKegiatan.text = if (kegiatan.sudahSelesai) "Selesai" else kegiatan.prioritas
        binding.teksPrioritasKegiatan.setTextColor((if (kegiatan.sudahSelesai) "#15803D" else priorityColor).toColorInt())
        binding.teksPrioritasKegiatan.setBackgroundResource(
            if (kegiatan.sudahSelesai) R.drawable.latar_prioritas_rendah
            else when (kegiatan.prioritas) {
                "Rendah" -> R.drawable.latar_prioritas_rendah
                "Tinggi" -> R.drawable.latar_prioritas_tinggi
                else -> R.drawable.latar_prioritas_sedang
            }
        )
        binding.checkboxSelesai.setOnCheckedChangeListener(null)
        binding.checkboxSelesai.isChecked = kegiatan.sudahSelesai
        binding.checkboxSelesai.setOnCheckedChangeListener { button, checked ->
            if (checked != kegiatan.sudahSelesai) {
                button.setOnCheckedChangeListener(null)
                button.isChecked = kegiatan.sudahSelesai
                button.setOnCheckedChangeListener { _, newValue ->
                    if (newValue != kegiatan.sudahSelesai) ketikaCheckboxDiubah(kegiatan, newValue)
                }
                ketikaCheckboxDiubah(kegiatan, checked)
            }
        }
        binding.tombolMenuKegiatan.setOnClickListener { ketikaMenuDitekan(kegiatan, it) }
        binding.root.setOnClickListener { ketikaItemDitekan(kegiatan) }
    }

    override fun getItemCount(): Int = daftarKegiatan.size

    fun perbaruiData(dataBaru: List<ModelKegiatan>) {
        daftarKegiatan = dataBaru
        notifyDataSetChanged()
    }
}
