package com.example.planify

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.databinding.AktivitasPembukaBinding
import com.example.planify.data.autentikasi.AuthRepository
import com.example.planify.data.autentikasi.SessionCheckResult
import com.example.planify.inti.jaringan.LocalNetworkAccess
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Splash screen yang memulihkan sesi API sebelum membuka halaman utama. */
class AktivitasPembuka : AppCompatActivity() {
    private lateinit var binding: AktivitasPembukaBinding
    private lateinit var authRepository: AuthRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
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

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        binding.teksPersentase.text = "70%"
        handler.postDelayed({
            if (SessionManager(this).getToken().isNullOrBlank()) {
                bukaLogin()
            } else if (LocalNetworkAccess.permissionRequired(this)) {
                localNetworkPermissionLauncher.launch(LocalNetworkAccess.PERMISSION)
            } else {
                pulihkanSesi()
            }
        }, SPLASH_DELAY_MS)
    }

    private fun pulihkanSesi() {
        activityScope.launch {
            val sessionResult = authRepository.restoreSession()
            when (sessionResult) {
                is SessionCheckResult.Authenticated -> {
                    startActivity(Intent(this@AktivitasPembuka, AktivitasUtama::class.java))
                    finish()
                }
                SessionCheckResult.Unauthorized -> {
                    authRepository.clearSession()
                    bukaLogin()
                }
                SessionCheckResult.Unavailable -> {
                    // Jaringan gagal tidak membatalkan sesi lokal. Membuka ulang aplikasi akan mencoba kembali.
                    bukaLogin("Koneksi ke server gagal. Sesi tetap tersimpan; setelah koneksi pulih, buka ulang Planify untuk mencoba lagi.")
                }
                is SessionCheckResult.ServerFailure -> {
                    // HTTP non-401 bukan bukti token dicabut.
                    bukaLogin("Server mengembalikan HTTP ${sessionResult.status} saat memeriksa sesi. Sesi tetap tersimpan; coba lagi nanti.")
                }
                SessionCheckResult.InvalidResponse -> {
                    // Respons tidak cocok dengan kontrak sesi, tetapi bukan bukti token dicabut.
                    bukaLogin("Respons server untuk sesi tidak valid. Sesi tetap tersimpan; coba lagi setelah memeriksa API.")
                }
            }
        }
    }

    private fun bukaLogin(message: String? = null) {
        val intent = Intent(this, AktivitasMasuk::class.java)
        if (message != null) intent.putExtra(AktivitasMasuk.EXTRA_SESSION_MESSAGE, message)
        startActivity(intent)
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        activityScope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val SPLASH_DELAY_MS = 1200L
    }
}
