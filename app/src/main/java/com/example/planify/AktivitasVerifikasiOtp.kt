package com.example.planify

import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.os.SystemClock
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
    private var resendCooldownTimer: CountDownTimer? = null
    private var resendCooldownUntilElapsed = 0L
    private var resendCooldownActive = false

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
        binding.tombolKembaliOtp.setOnClickListener { finish() }
        binding.teksKirimUlang.setOnClickListener { kirimUlang() }
        resendCooldownUntilElapsed = savedInstanceState?.getLong(STATE_RESEND_COOLDOWN_UNTIL)
            ?.takeIf { it > 0L }
            ?: (SystemClock.elapsedRealtime() + RESEND_COOLDOWN_MS)
        mulaiCooldownKirimUlang(resendCooldownUntilElapsed)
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
        if (email.isBlank() || resendCooldownActive) return
        setLoading(true)
        mulaiCooldownKirimUlang(SystemClock.elapsedRealtime() + RESEND_COOLDOWN_MS)
        scope.launch {
            when (val result = repository.requestPasswordReset(email)) {
                is RecoveryResult.Success -> {
                    otpFields.forEach { it.setText("") }
                    Toast.makeText(this@AktivitasVerifikasiOtp, result.value.message, Toast.LENGTH_LONG).show()
                }
                is RecoveryResult.HttpFailure -> Toast.makeText(
                    this@AktivitasVerifikasiOtp,
                    if (result.status == 429) "Terlalu banyak permintaan. Tunggu sebelum mencoba lagi."
                    else "Belum dapat mengirim ulang (HTTP ${result.status}).",
                    Toast.LENGTH_LONG
                ).show()
                RecoveryResult.NetworkFailure -> Toast.makeText(this@AktivitasVerifikasiOtp, "Server tidak dapat dijangkau.", Toast.LENGTH_LONG).show()
                RecoveryResult.InvalidResponse -> Toast.makeText(this@AktivitasVerifikasiOtp, "Respons server tidak valid.", Toast.LENGTH_LONG).show()
            }
            setLoading(false)
        }
    }

    private fun mulaiCooldownKirimUlang(untilElapsed: Long) {
        resendCooldownTimer?.cancel()
        resendCooldownUntilElapsed = untilElapsed
        val remaining = untilElapsed - SystemClock.elapsedRealtime()
        if (remaining <= 0L) {
            resendCooldownActive = false
            binding.teksKirimUlang.text = "Kirim ulang kode"
            binding.teksKirimUlang.isEnabled = true
            return
        }

        resendCooldownActive = true
        binding.teksKirimUlang.isEnabled = false
        resendCooldownTimer = object : CountDownTimer(remaining, 1_000L) {
            override fun onTick(millisUntilFinished: Long) {
                val seconds = (millisUntilFinished + 999L) / 1_000L
                binding.teksKirimUlang.text = "Kirim ulang kode (${seconds} dtk)"
            }

            override fun onFinish() {
                resendCooldownActive = false
                resendCooldownUntilElapsed = 0L
                binding.teksKirimUlang.text = "Kirim ulang kode"
                binding.teksKirimUlang.isEnabled = true
            }
        }.start()
    }

    private fun setLoading(loading: Boolean) {
        binding.tombolLanjutkan.isEnabled = !loading
        binding.teksKirimUlang.isEnabled = !loading && !resendCooldownActive
        binding.tombolLanjutkan.text = if (loading) "Memeriksa..." else "Lanjutkan"
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong(STATE_RESEND_COOLDOWN_UNTIL, resendCooldownUntilElapsed)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        resendCooldownTimer?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val RESEND_COOLDOWN_MS = 60_000L
        private const val STATE_RESEND_COOLDOWN_UNTIL = "resend_cooldown_until_elapsed"
    }
}
