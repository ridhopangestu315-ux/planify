package com.example.planify

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.databinding.AktivitasProfilBinding
import com.example.planify.data.autentikasi.AuthRepository
import com.example.planify.data.autentikasi.ProfileResult
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * AktivitasProfil mengelola tampilan halaman Profil Saya Planify dengan XML Layout dan ViewBinding.
 */
class AktivitasProfil : AppCompatActivity() {
    private lateinit var binding: AktivitasProfilBinding
    private lateinit var authRepository: AuthRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasProfilBinding.inflate(layoutInflater)
        setContentView(binding.root)
        authRepository = AuthRepository(SessionManager(this))

        ViewCompat.setOnApplyWindowInsetsListener(binding.mainProfil) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Tombol Kembali
        binding.tombolKembaliProfil.setOnClickListener {
            finish()
        }

        // Tombol Keluar / Logout
        binding.tombolKeluarProfil.setOnClickListener {
            binding.tombolKeluarProfil.isEnabled = false
            activityScope.launch {
                val serverLogoutSucceeded = authRepository.logout()
                Toast.makeText(
                    this@AktivitasProfil,
                    if (serverLogoutSucceeded) "Berhasil keluar" else "Sesi lokal diakhiri; server tidak dapat dijangkau",
                    Toast.LENGTH_LONG
                ).show()
                startActivity(Intent(this@AktivitasProfil, AktivitasMasuk::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                })
                finish()
            }
        }

        // Aksi klik kartu menu akun dan preferensi
        binding.kartuInformasiPribadi.setOnClickListener {
            val intent = Intent(this, AktivitasInformasiPribadi::class.java)
            startActivity(intent)
        }
        binding.kartuUbahPassword.setOnClickListener {
            Toast.makeText(this, "Ubah Password", Toast.LENGTH_SHORT).show()
        }
        binding.kartuNotifikasi.setOnClickListener {
            val intent = Intent(this, AktivitasPengaturanNotifikasi::class.java)
            startActivity(intent)
        }
        binding.kartuTampilan.setOnClickListener {
            val intent = Intent(this, AktivitasTampilan::class.java)
            startActivity(intent)
        }
        binding.kartuBahasa.setOnClickListener {
            val intent = Intent(this, AktivitasBahasa::class.java)
            startActivity(intent)
        }
        binding.kartuDemoPermission.setOnClickListener {
            startActivity(Intent(this, AktivitasDemoPermission::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        if (::authRepository.isInitialized) muatProfil()
    }

    private fun muatProfil() {
        activityScope.launch {
            when (val result = authRepository.getProfile()) {
                is ProfileResult.Success -> {
                    binding.profileName.text = result.user.nama
                    binding.profileEmail.text = "✉  ${result.user.email}"
                    binding.profileStatus.text = result.user.statusPengguna.orEmpty()
                }
                is ProfileResult.HttpFailure -> Toast.makeText(this@AktivitasProfil, "Profil gagal dimuat (HTTP ${result.status}).", Toast.LENGTH_LONG).show()
                ProfileResult.NetworkFailure -> Toast.makeText(this@AktivitasProfil, "Tidak dapat memuat profil. Periksa koneksi.", Toast.LENGTH_LONG).show()
                ProfileResult.InvalidResponse -> Toast.makeText(this@AktivitasProfil, "Respons profil tidak dapat diproses.", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }
}
