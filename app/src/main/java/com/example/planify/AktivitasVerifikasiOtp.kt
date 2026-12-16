package com.example.planify

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.data.autentikasi.AuthRepository
import com.example.planify.data.autentikasi.RecoveryResult
import com.example.planify.databinding.AktivitasVerifikasiOtpBinding
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Memverifikasi OTP melalui backend. */
class AktivitasVerifikasiOtp : AppCompatActivity() {
    private lateinit var binding: AktivitasVerifikasiOtpBinding
    private lateinit var repository: AuthRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val email by lazy { intent.getStringExtra(AktivitasLupaKataSandi.EXTRA_EMAIL).orEmpty() }
    private val otpFields by lazy { listOf(binding.etOtp1, binding.etOtp2, binding.etOtp3, binding.etOtp4, binding.etOtp5, binding.etOtp6) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasVerifikasiOtpBinding.inflate(layoutInflater)
        setContentView(binding.root)
        repository = AuthRepository(SessionManager(this))
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainVerifikasiOtp) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        intent.getStringExtra(EXTRA_DEVELOPMENT_OTP)?.takeIf { it.length == 6 }?.let { code ->
            otpFields.forEachIndexed { index, field -> field.setText(code[index].toString()) }
        }
        binding.tombolKembaliOtp.setOnClickListener { finish() }
        binding.teksKirimUlang.setOnClickListener { kirimUlang() }
        binding.tombolLanjutkan.isEnabled = true
        binding.tombolLanjutkan.setOnClickListener { verifikasi() }
    }

    private fun kodeOtp() = otpFields.joinToString("") { it.text.toString() }

    private fun verifikasi() {
        val otp = kodeOtp()
        if (email.isBlank() || otp.length != 6 || otp.any { !it.isDigit() }) {
            Toast.makeText(this, "Masukkan enam digit OTP.", Toast.LENGTH_SHORT).show()
            return
        }
        setLoading(true)
        scope.launch {
            when (val result = repository.verifyResetOtp(email, otp)) {
                is RecoveryResult.Success -> startActivity(
                    Intent(this@AktivitasVerifikasiOtp, AktivitasAturUlangKataSandi::class.java)
                        .putExtra(AktivitasAturUlangKataSandi.EXTRA_VERIFICATION_TOKEN, result.value.verificationToken)
                )
                is RecoveryResult.HttpFailure -> Toast.makeText(
                    this@AktivitasVerifikasiOtp,
                    if (result.status == 429) "Batas percobaan OTP tercapai." else "OTP salah, kedaluwarsa, atau sudah digunakan.",
                    Toast.LENGTH_LONG
                ).show()
                RecoveryResult.NetworkFailure -> Toast.makeText(this@AktivitasVerifikasiOtp, "Server tidak dapat dijangkau.", Toast.LENGTH_LONG).show()
                RecoveryResult.InvalidResponse -> Toast.makeText(this@AktivitasVerifikasiOtp, "Respons server tidak valid.", Toast.LENGTH_LONG).show()
            }
            setLoading(false)
        }
    }

    private fun kirimUlang() {
        if (email.isBlank()) return
        setLoading(true)
        scope.launch {
            when (val result = repository.requestPasswordReset(email)) {
                is RecoveryResult.Success -> {
                    otpFields.forEach { it.setText("") }
                    result.value.developmentOtp?.let { code ->
                        otpFields.forEachIndexed { index, field -> field.setText(code[index].toString()) }
                        Toast.makeText(this@AktivitasVerifikasiOtp, "OTP lokal baru tersedia.", Toast.LENGTH_SHORT).show()
                    } ?: Toast.makeText(this@AktivitasVerifikasiOtp, result.value.message, Toast.LENGTH_LONG).show()
                }
                is RecoveryResult.HttpFailure -> Toast.makeText(this@AktivitasVerifikasiOtp, "Belum dapat mengirim ulang (HTTP ${result.status}).", Toast.LENGTH_LONG).show()
                RecoveryResult.NetworkFailure -> Toast.makeText(this@AktivitasVerifikasiOtp, "Server tidak dapat dijangkau.", Toast.LENGTH_LONG).show()
                RecoveryResult.InvalidResponse -> Toast.makeText(this@AktivitasVerifikasiOtp, "Respons server tidak valid.", Toast.LENGTH_LONG).show()
            }
            setLoading(false)
        }
    }

    private fun setLoading(loading: Boolean) {
        binding.tombolLanjutkan.isEnabled = !loading
        binding.teksKirimUlang.isEnabled = !loading
        binding.tombolLanjutkan.text = if (loading) "Memeriksa..." else "Lanjutkan"
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object { const val EXTRA_DEVELOPMENT_OTP = "com.example.planify.DEVELOPMENT_OTP" }
}
