package com.example.planify

data class ModelKegiatan(
    val idKegiatan: String,
    val namaKegiatan: String,
    val deskripsiKegiatan: String,
    val tanggalKegiatan: String,
    var statusKegiatan: String,
    var sudahSelesai: Boolean,
    val waktuKegiatan: String = "",
    val kategori: String = "",
    val prioritas: String = "Sedang",
    val jumlahLampiran: Int = 0,
    val deadlineMillis: Long? = null,
    val diperbaruiMillis: Long? = null,
    val labelDeadline: String = "",
    val deadlineTerlambat: Boolean = false
)
