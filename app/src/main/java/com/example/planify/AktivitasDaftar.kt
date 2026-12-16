package com.example.planify

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.data.autentikasi.AuthRepository
import com.example.planify.data.autentikasi.RegisterResult
import com.example.planify.databinding.AktivitasDaftarBinding
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Registrasi akun Planify melalui PHP REST API. */
class AktivitasDaftar : AppCompatActivity() {
    private lateinit var binding: AktivitasDaftarBinding
    private lateinit var authRepository: AuthRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var sandiTerlihat = false
    private var konfirmasiSandiTerlihat = false
    private var pendingRegistration: (() -> Unit)? = null
    private val localNetworkPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val pending = pendingRegistration
            pendingRegistration = null
            binding.btnDaftar.isEnabled = true
            if (granted) {
                pending?.invoke()
            } else if (pending != null) {
                tampilkanPesanKesalahan(
                    "Izin jaringan lokal diperlukan untuk terhubung ke server pengembangan."
                )
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasDaftarBinding.inflate(layoutInflater)
        setContentView(binding.root)
        authRepository = AuthRepository(SessionManager(this))

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        binding.btnTogglePasswordDaftar.setOnClickListener {
            sandiTerlihat = !sandiTerlihat
            binding.etPasswordDaftar.transformationMethod =
                if (sandiTerlihat) null else PasswordTransformationMethod.getInstance()
            binding.btnTogglePasswordDaftar.setImageResource(
                if (sandiTerlihat) R.drawable.ic_visibility else R.drawable.ic_visibility_off
            )
            binding.etPasswordDaftar.setSelection(binding.etPasswordDaftar.text.length)
        }
        binding.btnToggleConfirmPasswordDaftar.setOnClickListener {
            konfirmasiSandiTerlihat = !konfirmasiSandiTerlihat
            binding.etConfirmPasswordDaftar.transformationMethod =
                if (konfirmasiSandiTerlihat) null else PasswordTransformationMethod.getInstance()
            binding.btnToggleConfirmPasswordDaftar.setImageResource(
                if (konfirmasiSandiTerlihat) R.drawable.ic_visibility else R.drawable.ic_visibility_off
            )
            binding.etConfirmPasswordDaftar.setSelection(binding.etConfirmPasswordDaftar.text.length)
        }

        binding.btnDaftar.setOnClickListener {
            val nama = binding.etNamaLengkap.text.toString().trim()
            val email = binding.etEmailDaftar.text.toString().trim()
            val password = binding.etPasswordDaftar.text.toString()
            val konfirmasi = binding.etConfirmPasswordDaftar.text.toString()
            binding.teksPesanKesalahanDaftar.visibility = View.GONE
            binding.teksPesanBerhasilDaftar.visibility = View.GONE

            when {
                nama.isEmpty() -> tampilkanPesanKesalahan("Nama lengkap tidak boleh kosong")
                email.isEmpty() -> tampilkanPesanKesalahan("Email tidak boleh kosong")
                !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches() ->
                    tampilkanPesanKesalahan("Format email tidak valid")
                password.length < 8 -> tampilkanPesanKesalahan("Password minimal 8 karakter")
                password != konfirmasi -> tampilkanPesanKesalahan("Password dan konfirmasi password tidak sama")
                else -> daftar(nama, email, password)
            }
        }
        binding.tvMasukSekarang.setOnClickListener { finish() }
    }

    private fun daftar(nama: String, email: String, password: String) {
        if (!binding.btnDaftar.isEnabled) return
        if (BuildConfig.DEBUG &&
            Build.VERSION.SDK_INT >= 37 &&
            ContextCompat.checkSelfPermission(
                this,
                "android.permission.ACCESS_LOCAL_NETWORK"
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            pendingRegistration = { daftar(nama, email, password) }
            binding.btnDaftar.isEnabled = false
            localNetworkPermissionLauncher.launch("android.permission.ACCESS_LOCAL_NETWORK")
            return
        }
        aturStatusMemuat(true)
        activityScope.launch {
            when (val result = authRepository.register(nama, email, password)) {
                is RegisterResult.Success -> {
                    binding.teksPesanBerhasilDaftar.text = "Akun berhasil dibuat."
                    binding.teksPesanBerhasilDaftar.visibility = View.VISIBLE
                    Toast.makeText(this@AktivitasDaftar, "Registrasi berhasil", Toast.LENGTH_SHORT).show()
                    startActivity(Intent(this@AktivitasDaftar, AktivitasUtama::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    })
                    finish()
                }
                is RegisterResult.HttpFailure -> tampilkanPesanKesalahan(
                    when (result.code) {
                        "email_exists" -> "Email sudah terdaftar."
                        "validation_error" -> "Periksa kembali nama, email, dan password."
                        else -> "Registrasi gagal (HTTP ${result.status}). Coba lagi."
                    }
                )
                RegisterResult.NetworkFailure ->
                    tampilkanPesanKesalahan("Tidak dapat terhubung ke server. Periksa koneksi.")
                RegisterResult.InvalidResponse ->
                    tampilkanPesanKesalahan("Respons server tidak dapat diproses.")
            }
            aturStatusMemuat(false)
        }
    }

    private fun tampilkanPesanKesalahan(pesan: String) {
        binding.teksPesanKesalahanDaftar.text = pesan
        binding.teksPesanKesalahanDaftar.visibility = View.VISIBLE
    }

    private fun aturStatusMemuat(memuat: Boolean) {
        binding.btnDaftar.isEnabled = !memuat
        binding.btnDaftar.text = if (memuat) "" else "Daftar"
        binding.progressBarDaftar.visibility = if (memuat) View.VISIBLE else View.GONE
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }
}
