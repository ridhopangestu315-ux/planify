package com.example.planify

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.data.autentikasi.AuthRepository
import com.example.planify.data.autentikasi.SessionCheckResult
import com.example.planify.databinding.AktivitasPembukaBinding
import com.example.planify.inti.jaringan.LocalNetworkAccess
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Memulihkan sesi dan menampilkan kemajuan dari tahapan startup yang benar-benar selesai. */
class AktivitasPembuka : AppCompatActivity() {
    private lateinit var binding: AktivitasPembukaBinding
    private lateinit var authRepository: AuthRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var completedWeight = 0
    private var navigationStarted = false

    private val localNetworkPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) pulihkanSesi()
            else bukaLogin("Izin jaringan lokal diperlukan untuk memeriksa sesi pada server pengembangan.")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasPembukaBinding.inflate(layoutInflater)
        setContentView(binding.root)
        authRepository = AuthRepository(SessionManager(this))

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        laporkanTahap("Menyiapkan konfigurasi...", 10)
        laporkanTahapSelesai(10)

        laporkanTahap("Memeriksa sesi tersimpan...", 15)
        val token = SessionManager(this).getToken()
        laporkanTahapSelesai(15)

        if (token.isNullOrBlank()) {
            bukaLogin()
        } else if (LocalNetworkAccess.permissionRequired(this)) {
            laporkanTahap("Menunggu izin jaringan lokal...", null)
            localNetworkPermissionLauncher.launch(LocalNetworkAccess.PERMISSION)
        } else {
            pulihkanSesi()
        }
    }

    private fun pulihkanSesi() {
        if (navigationStarted || isFinishing || isDestroyed) return
        laporkanTahap("Menghubungkan ke server...", null)
        activityScope.launch {
            val sessionResult = authRepository.restoreSession()
            when (sessionResult) {
                is SessionCheckResult.Authenticated -> {
                    laporkanTahapSelesai(75)
                    laporkanTahap("Menyiapkan navigasi...", 10)
                    laporkanTahapSelesai(10)
                    bukaBeranda()
                }
                SessionCheckResult.Unauthorized -> {
                    authRepository.clearSession()
                    laporkanTahapSelesai(75)
                    bukaLogin()
                }
                SessionCheckResult.Unavailable -> bukaLogin(
                    "Koneksi ke server gagal. Sesi tetap tersimpan; setelah koneksi pulih, buka ulang Planify untuk mencoba lagi."
                )
                is SessionCheckResult.ServerFailure -> bukaLogin(
                    "Server mengembalikan HTTP ${sessionResult.status} saat memeriksa sesi. Sesi tetap tersimpan; coba lagi nanti."
                )
                SessionCheckResult.InvalidResponse -> bukaLogin(
                    "Respons server untuk sesi tidak valid. Sesi tetap tersimpan; coba lagi setelah memeriksa API."
                )
            }
        }
    }

    private fun laporkanTahap(status: String, weight: Int?) {
        binding.teksStatusSplash.text = status
        binding.progressBarSplash.isIndeterminate = weight == null
    }

    private fun laporkanTahapSelesai(weight: Int) {
        completedWeight = (completedWeight + weight).coerceAtMost(100)
        binding.progressBarSplash.isIndeterminate = false
        binding.progressBarSplash.progress = completedWeight
        binding.teksPersentase.text = "$completedWeight%"
    }

    private fun bukaBeranda() {
        if (navigationStarted) return
        navigationStarted = true
        startActivity(Intent(this, AktivitasUtama::class.java))
        finish()
    }

    private fun bukaLogin(message: String? = null) {
        if (navigationStarted) return
        navigationStarted = true
        val intent = Intent(this, AktivitasMasuk::class.java)
        if (message != null) intent.putExtra(AktivitasMasuk.EXTRA_SESSION_MESSAGE, message)
        startActivity(intent)
        finish()
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }
}
