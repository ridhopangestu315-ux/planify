package com.example.planify

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.databinding.AktivitasInformasiPribadiBinding
import com.example.planify.data.autentikasi.AuthRepository
import com.example.planify.data.autentikasi.ProfileResult
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * AktivitasInformasiPribadi mengelola halaman Informasi Pribadi Planify dengan pilihan status interaktif.
 */
class AktivitasInformasiPribadi : AppCompatActivity() {
    private lateinit var binding: AktivitasInformasiPribadiBinding
    private var statusTerbuka = false
    private var statusPilihanAktif: String? = null
    private lateinit var authRepository: AuthRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasInformasiPribadiBinding.inflate(layoutInflater)
        setContentView(binding.root)
        authRepository = AuthRepository(SessionManager(this))
        muatProfil()

        ViewCompat.setOnApplyWindowInsetsListener(binding.mainInformasiPribadi) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Tombol Kembali
        binding.tombolKembaliInformasi.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        // Tombol Kamera Profil
        binding.tombolKameraProfil.setOnClickListener {
            Toast.makeText(this, "Ubah foto profil", Toast.LENGTH_SHORT).show()
        }

        // Kotak Dropdown Status
        binding.layoutDropdownStatus.setOnClickListener {
            toggleStatusDropdown()
        }

        // Pilihan Status
        binding.opsiPelajar.setOnClickListener { pilihStatus("Pelajar") }
        binding.opsiPekerja.setOnClickListener { pilihStatus("Pekerja") }
        binding.opsiIrt.setOnClickListener { pilihStatus("Ibu Rumah Tangga") }
        binding.opsiLainnya.setOnClickListener { pilihStatus("Lainnya") }

        // Tombol Simpan Perubahan
        binding.tombolSimpanPerubahan.setOnClickListener {
            val nama = binding.etNamaLengkap.text.toString().trim()
            if (nama.isEmpty()) {
                binding.etNamaLengkap.error = "Nama lengkap harus diisi"
                binding.etNamaLengkap.requestFocus()
            } else {
                simpanProfil(nama)
            }
        }
    }

    private fun muatProfil() {
        binding.tombolSimpanPerubahan.isEnabled = false
        activityScope.launch {
            when (val result = authRepository.getProfile()) {
                is ProfileResult.Success -> {
                    binding.etNamaLengkap.setText(result.user.nama)
                    binding.etEmail.setText(result.user.email)
                    result.user.statusPengguna?.let {
                        statusPilihanAktif = it
                        binding.teksStatusTerpilih.text = it
                        binding.teksStatusTerpilih.setTextColor(android.graphics.Color.parseColor("#172443"))
                        perbaruiStatusOpsi()
                    }
                }
                is ProfileResult.HttpFailure -> tampilkanErrorProfil("Profil tidak dapat dimuat (HTTP ${result.status}).")
                ProfileResult.NetworkFailure -> tampilkanErrorProfil("Tidak dapat terhubung ke server.")
                ProfileResult.InvalidResponse -> tampilkanErrorProfil("Respons profil tidak dapat diproses.")
            }
            binding.tombolSimpanPerubahan.isEnabled = true
        }
    }

    private fun simpanProfil(nama: String) {
        binding.tombolSimpanPerubahan.isEnabled = false
        binding.tombolSimpanPerubahan.text = "Menyimpan..."
        activityScope.launch {
            when (val result = authRepository.updateProfile(nama, statusPilihanAktif)) {
                is ProfileResult.Success -> {
                    binding.etNamaLengkap.setText(result.user.nama)
                    binding.etEmail.setText(result.user.email)
                    Toast.makeText(this@AktivitasInformasiPribadi, "Profil berhasil diperbarui.", Toast.LENGTH_SHORT).show()
                    finish()
                }
                is ProfileResult.HttpFailure -> tampilkanErrorProfil("Profil gagal diperbarui (HTTP ${result.status}).")
                ProfileResult.NetworkFailure -> tampilkanErrorProfil("Tidak dapat terhubung ke server.")
                ProfileResult.InvalidResponse -> tampilkanErrorProfil("Respons profil tidak dapat diproses.")
            }
            binding.tombolSimpanPerubahan.isEnabled = true
            binding.tombolSimpanPerubahan.text = "Simpan Perubahan"
        }
    }

    private fun tampilkanErrorProfil(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun toggleStatusDropdown() {
        statusTerbuka = !statusTerbuka
        if (statusTerbuka) {
            binding.kartuDaftarStatus.visibility = View.VISIBLE
            binding.layoutDropdownStatus.setBackgroundResource(R.drawable.latar_kotak_input_aktif)
            binding.ikonPanahStatus.setImageResource(R.drawable.ic_chevron_up)
        } else {
            tutupStatusDropdown()
        }
    }

    private fun tutupStatusDropdown() {
        statusTerbuka = false
        binding.kartuDaftarStatus.visibility = View.GONE
        binding.layoutDropdownStatus.setBackgroundResource(R.drawable.latar_kotak_input)
        binding.ikonPanahStatus.setImageResource(R.drawable.ic_chevron_down)
    }

    private fun pilihStatus(namaStatus: String) {
        statusPilihanAktif = namaStatus
        binding.teksStatusTerpilih.text = namaStatus
        binding.teksStatusTerpilih.setTextColor(android.graphics.Color.parseColor("#172443"))

        // Perbarui tampilan centang pada opsi
        perbaruiStatusOpsi()
        tutupStatusDropdown()
    }

    private fun perbaruiStatusOpsi() {
        val opsi = listOf(
            Triple(binding.opsiPelajar, binding.centangPelajar, "Pelajar"),
            Triple(binding.opsiPekerja, binding.centangPekerja, "Pekerja"),
            Triple(binding.opsiIrt, binding.centangIrt, "Ibu Rumah Tangga"),
            Triple(binding.opsiLainnya, binding.centangLainnya, "Lainnya")
        )

        for ((layout, centang, nama) in opsi) {
            if (nama == statusPilihanAktif) {
                layout.setBackgroundResource(R.drawable.latar_opsi_terpilih)
                centang.visibility = View.VISIBLE
            } else {
                layout.setBackgroundResource(R.drawable.latar_opsi_normal)
                centang.visibility = View.GONE
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (statusTerbuka) {
            tutupStatusDropdown()
        } else {
            super.onBackPressed()
        }
    }
}
