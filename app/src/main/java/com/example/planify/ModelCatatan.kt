package com.example.planify

data class ModelCatatan(
    val idCatatan: String,
    val judulCatatan: String,
    val isiCatatan: String,
    val tanggalDibuat: String,
    val tanggalDiperbarui: String,
    val kategori: String = "",
    val warna: String = "",
    val penting: Boolean = false
)
