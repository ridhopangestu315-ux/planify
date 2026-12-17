package com.example.planify

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.data.autentikasi.AuthRepository
import com.example.planify.data.autentikasi.RecoveryResult
import com.example.planify.databinding.AktivitasLupaKataSandiBinding
import com.example.planify.inti.jaringan.LocalNetworkAccess
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Meminta kode pemulihan melalui PHP API. */
class AktivitasLupaKataSandi : AppCompatActivity() {
    private lateinit var binding: AktivitasLupaKataSandiBinding
    private lateinit var repository: AuthRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var pendingEmail: String? = null
    private val localNetworkPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val email = pendingEmail
            pendingEmail = null
            binding.tombolKirimKode.isEnabled = true
            if (granted && email != null) mintaOtp(email)
            else if (email != null) tampilkanPesan("Izin jaringan lokal diperlukan untuk menghubungi server pengembangan.", true)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasLupaKataSandiBinding.inflate(layoutInflater)
        setContentView(binding.root)
        repository = AuthRepository(SessionManager(this))
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainLupaSandi) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        binding.tombolKembali.setOnClickListener { finish() }
        binding.tombolKirimKode.setOnClickListener {
            val email = binding.etEmailLupaSandi.text.toString().trim()
            binding.teksPesanLupaSandi.visibility = View.GONE
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                tampilkanPesan("Masukkan email yang valid.", true)
            } else {
                mintaOtp(email)
            }
        }
    }

    private fun mintaOtp(email: String) {
        if (!binding.tombolKirimKode.isEnabled) return
        if (LocalNetworkAccess.permissionRequired(this)) {
            pendingEmail = email
            binding.tombolKirimKode.isEnabled = false
            localNetworkPermissionLauncher.launch(LocalNetworkAccess.PERMISSION)
            return
        }
        aturLoading(true)
        scope.launch {
            when (val result = repository.requestPasswordReset(email)) {
                is RecoveryResult.Success -> {
                    val intent = Intent(this@AktivitasLupaKataSandi, AktivitasVerifikasiOtp::class.java)
                        .putExtra(EXTRA_EMAIL, email)
                        .putExtra(AktivitasVerifikasiOtp.EXTRA_DEVELOPMENT_OTP, result.value.developmentOtp)
                    startActivity(intent)
                    if (result.value.developmentOtp != null) {
                        Toast.makeText(this@AktivitasLupaKataSandi, "OTP lokal: ${result.value.developmentOtp}", Toast.LENGTH_LONG).show()
                    }
                }
                is RecoveryResult.HttpFailure -> tampilkanPesan(
                    if (result.status == 429) "Terlalu banyak permintaan. Tunggu sebelum mencoba lagi."
                    else "Permintaan pemulihan gagal (HTTP ${result.status}).", true
                )
                RecoveryResult.NetworkFailure -> tampilkanPesan("Tidak dapat terhubung ke server.", true)
                RecoveryResult.InvalidResponse -> tampilkanPesan("Respons server tidak dapat diproses.", true)
            }
            aturLoading(false)
        }
    }

    private fun tampilkanPesan(text: String, error: Boolean) {
        binding.teksPesanLupaSandi.text = text
        binding.teksPesanLupaSandi.setTextColor(
            if (error) android.graphics.Color.parseColor("#DC2626")
            else android.graphics.Color.parseColor("#16A34A")
        )
        binding.teksPesanLupaSandi.visibility = View.VISIBLE
    }

    private fun aturLoading(loading: Boolean) {
        binding.tombolKirimKode.isEnabled = !loading
        binding.tombolKirimKode.text = if (loading) "Memproses..." else "Kirim Tautan Reset"
        binding.progressBarLupaSandi.visibility = if (loading) View.VISIBLE else View.GONE
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object { const val EXTRA_EMAIL = "com.example.planify.RESET_EMAIL" }
}
