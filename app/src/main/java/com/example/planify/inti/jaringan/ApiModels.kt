package com.example.planify.inti.jaringan

import com.google.gson.annotations.SerializedName
import com.google.gson.JsonElement
import com.google.gson.JsonNull

data class RegisterRequest(
    @SerializedName("nama") val nama: String,
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String
)

data class LoginRequest(
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String
)

data class ProfileUpdateRequest(
    @SerializedName("nama") val nama: String? = null,
    @SerializedName("status_pengguna") val statusPengguna: String? = null,
    @SerializedName("foto_profil") val fotoProfil: String? = null
)

data class UserResponse(
    @SerializedName("id") val id: Long,
    @SerializedName("nama") val nama: String,
    @SerializedName("email") val email: String,
    @SerializedName("status_pengguna") val statusPengguna: String? = null,
    @SerializedName("foto_profil") val fotoProfil: String? = null
)

data class AuthData(
    @SerializedName("token") val token: String,
    @SerializedName("token_type") val tokenType: String,
    @SerializedName("expires_at") val expiresAt: String,
    @SerializedName("user") val user: UserResponse
)

data class CurrentUserData(@SerializedName("user") val user: UserResponse)

data class ForgotPasswordRequest(@SerializedName("email") val email: String)
data class ForgotPasswordData(
    @SerializedName("message") val message: String
)
data class VerifyOtpRequest(
    @SerializedName("email") val email: String,
    @SerializedName("otp") val otp: String
)
data class VerifyOtpData(
    @SerializedName("verification_token") val verificationToken: String,
    @SerializedName("expires_in_seconds") val expiresInSeconds: Int
)
data class ResetPasswordRequest(
    @SerializedName("verification_token") val verificationToken: String,
    @SerializedName("password") val password: String,
    @SerializedName("confirm_password") val confirmPassword: String
)
data class ResetPasswordData(@SerializedName("message") val message: String)

/** Endpoint logout backend mengirim {"message": "..."} tanpa wrapper data. */
data class LogoutResponse(@SerializedName("message") val message: String? = null)

data class CatatanDto(
    @SerializedName("id") val id: Long,
    @SerializedName("judul") val judul: String,
    @SerializedName("isi") val isi: String? = null,
    @SerializedName("kategori") val kategori: String? = null,
    @SerializedName("warna") val warna: String? = null,
    @SerializedName("penting") val penting: Int = 0,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null
)
data class CatatanListData(@SerializedName("catatan") val catatan: List<CatatanDto>)
data class CatatanData(@SerializedName("catatan") val catatan: CatatanDto)
data class CatatanRequest(
    @SerializedName("judul") val judul: String,
    @SerializedName("isi") val isi: String,
    @SerializedName("kategori") val kategori: String,
    @SerializedName("warna") val warna: String,
    @SerializedName("penting") val penting: Boolean
)

data class KegiatanDto(
    @SerializedName("id") val id: Long,
    @SerializedName("judul") val judul: String,
    @SerializedName("deskripsi") val deskripsi: String? = null,
    @SerializedName("tanggal") val tanggal: String? = null,
    @SerializedName("waktu") val waktu: String? = null,
    @SerializedName("kategori") val kategori: String? = null,
    @SerializedName("prioritas") val prioritas: String = "Sedang",
    @SerializedName("status") val status: String = "Pending",
    @SerializedName("pengingat_menit") val pengingatMenit: Int? = null,
    @SerializedName("pengingat_aktif") val pengingatAktif: Int = 1,
    @SerializedName("jumlah_lampiran") val jumlahLampiran: Int = 0,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null
)
data class KegiatanListData(@SerializedName("kegiatan") val kegiatan: List<KegiatanDto>)
data class KegiatanData(@SerializedName("kegiatan") val kegiatan: KegiatanDto)
data class KegiatanRequest(
    @SerializedName("judul") val judul: String,
    @SerializedName("deskripsi") val deskripsi: String,
    @SerializedName("tanggal") val tanggal: String,
    @SerializedName("waktu") val waktu: String? = null,
    @SerializedName("kategori") val kategori: String,
    @SerializedName("prioritas") val prioritas: String,
    @SerializedName("status") val status: String = "Pending",
    @SerializedName("pengingat_menit") val pengingatMenit: Int? = null,
    @SerializedName("pengingat_aktif") val pengingatAktif: Boolean = true
)

data class KegiatanLampiranDto(
    @SerializedName("id") val id: Long,
    @SerializedName("kegiatan_id") val kegiatanId: Long,
    @SerializedName("nama_file") val namaFile: String,
    @SerializedName("mime_type") val mimeType: String,
    @SerializedName("ukuran_file") val ukuranFile: Long
)
data class KegiatanLampiranListData(@SerializedName("lampiran") val lampiran: List<KegiatanLampiranDto>)
data class KegiatanLampiranData(@SerializedName("lampiran") val lampiran: KegiatanLampiranDto)

data class KegiatanStatusRequest(
    @SerializedName("status") val status: String
)

data class JadwalDto(
    @SerializedName("id") val id: Long,
    @SerializedName("nama_jadwal") val namaJadwal: String,
    @SerializedName("keterangan") val keterangan: String? = null,
    @SerializedName("hari") val hari: String,
    @SerializedName("hari_hari") val hariHari: List<String>? = null,
    @SerializedName("jam_mulai") val jamMulai: String,
    @SerializedName("jam_selesai") val jamSelesai: String? = null,
    @SerializedName("pengingat_aktif") val pengingatAktif: Int = 0,
    @SerializedName("pengingat_menit") val pengingatMenit: Int = 10
) {
    val hariAktif: List<String>
        get() {
            val canonical = daftarHariJadwal.filter { it in hariHari.orEmpty() }
            if (canonical.isNotEmpty()) return canonical
            return if (hari == "Setiap Hari") daftarHariJadwal else listOf(hari)
        }
}

val daftarHariJadwal = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
data class JadwalListData(@SerializedName("jadwal") val jadwal: List<JadwalDto>)
data class JadwalData(@SerializedName("jadwal") val jadwal: JadwalDto)
data class JadwalRequest(
    @SerializedName("nama_jadwal") val namaJadwal: String,
    @SerializedName("keterangan") val keterangan: String? = null,
    @SerializedName("hari") val hari: String,
    @SerializedName("hari_hari") val hariHari: List<String>? = null,
    @SerializedName("jam_mulai") val jamMulai: String,
    // JsonNull ensures PUT sends an explicit null so legacy end times are cleared.
    @SerializedName("jam_selesai") val jamSelesai: JsonElement = JsonNull.INSTANCE,
    @SerializedName("pengingat_aktif") val pengingatAktif: Boolean = false,
    @SerializedName("pengingat_menit") val pengingatMenit: Int = 10
)
