package com.example.planify

import android.content.Intent
import android.os.Bundle
import android.text.method.PasswordTransformationMethod
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.data.autentikasi.AuthRepository
import com.example.planify.data.autentikasi.RecoveryResult
import com.example.planify.databinding.AktivitasAturUlangKataSandiBinding
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Mengubah password memakai token reset sekali pakai dari server. */
class AktivitasAturUlangKataSandi : AppCompatActivity() {
    private lateinit var binding: AktivitasAturUlangKataSandiBinding
    private lateinit var repository: AuthRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var sandiBaruTerlihat = false
    private var konfirmasiSandiTerlihat = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasAturUlangKataSandiBinding.inflate(layoutInflater)
        setContentView(binding.root)
        repository = AuthRepository(SessionManager(this))
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainAturUlangSandi) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        binding.tombolKembaliAturUlang.setOnClickListener { finish() }
        binding.btnToggleSandiBaru.setOnClickListener {
            sandiBaruTerlihat = !sandiBaruTerlihat
            binding.etKataSandiBaru.transformationMethod =
                if (sandiBaruTerlihat) null else PasswordTransformationMethod.getInstance()
            binding.etKataSandiBaru.setSelection(binding.etKataSandiBaru.text.length)
        }
        binding.btnToggleKonfirmasiSandi.setOnClickListener {
            konfirmasiSandiTerlihat = !konfirmasiSandiTerlihat
            binding.etKonfirmasiSandi.transformationMethod =
                if (konfirmasiSandiTerlihat) null else PasswordTransformationMethod.getInstance()
            binding.etKonfirmasiSandi.setSelection(binding.etKonfirmasiSandi.text.length)
        }
        binding.tombolSimpanKataSandi.setOnClickListener { simpanPassword() }
    }

    private fun simpanPassword() {
        val password = binding.etKataSandiBaru.text.toString()
        val confirmation = binding.etKonfirmasiSandi.text.toString()
        val token = intent.getStringExtra(EXTRA_VERIFICATION_TOKEN).orEmpty()
        when {
            token.isBlank() -> tampilkanError("Token reset tidak tersedia. Minta OTP kembali.")
            password.length < 8 -> tampilkanError("Password minimal 8 karakter.")
            password.toByteArray(Charsets.UTF_8).size > 72 -> tampilkanError("Password terlalu panjang.")
            password != confirmation -> tampilkanError("Konfirmasi password tidak cocok.")
            else -> kirimReset(token, password, confirmation)
        }
    }

    private fun kirimReset(token: String, password: String, confirmation: String) {
        binding.tombolSimpanKataSandi.isEnabled = false
        binding.tombolSimpanKataSandi.text = "Menyimpan..."
        scope.launch {
            when (val result = repository.resetPassword(token, password, confirmation)) {
                is RecoveryResult.Success -> {
                    Toast.makeText(this@AktivitasAturUlangKataSandi, "Password berhasil diperbarui. Silakan login.", Toast.LENGTH_LONG).show()
                    startActivity(Intent(this@AktivitasAturUlangKataSandi, AktivitasMasuk::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    })
                    finish()
                }
                is RecoveryResult.HttpFailure -> tampilkanError(
                    when (result.code) {
                        "validation_error" -> "Password baru atau konfirmasi password tidak valid."
                        "reset_token_invalid" -> "Kode verifikasi kedaluwarsa. Minta OTP kembali."
                        else -> "Reset password gagal. Coba lagi nanti."
                    }
                )
                RecoveryResult.NetworkFailure -> tampilkanError("Tidak dapat terhubung ke server.")
                RecoveryResult.InvalidResponse -> tampilkanError("Respons server tidak dapat diproses.")
            }
            binding.tombolSimpanKataSandi.isEnabled = true
            binding.tombolSimpanKataSandi.text = "Simpan Kata Sandi"
        }
    }

    private fun tampilkanError(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object { const val EXTRA_VERIFICATION_TOKEN = "com.example.planify.VERIFICATION_TOKEN" }
}
