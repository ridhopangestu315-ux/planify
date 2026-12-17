package com.example.planify

import android.content.Intent
import android.os.Bundle
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.databinding.AktivitasMasukBinding
import com.example.planify.data.autentikasi.AuthRepository
import com.example.planify.data.autentikasi.LoginResult
import com.example.planify.inti.jaringan.LocalNetworkAccess
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Layar login Planify yang mengautentikasi pengguna melalui PHP REST API. */
class AktivitasMasuk : AppCompatActivity() {
    private lateinit var binding: AktivitasMasukBinding
    private lateinit var authRepository: AuthRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var sandiTerlihat = false
    private var pendingLogin: (() -> Unit)? = null
    private val localNetworkPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val pending = pendingLogin
            pendingLogin = null
            binding.btnMasuk.isEnabled = true
            if (granted) pending?.invoke()
            else if (pending != null) tampilkanPesanKesalahan("Izin jaringan lokal diperlukan untuk terhubung ke server pengembangan.")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasMasukBinding.inflate(layoutInflater)
        setContentView(binding.root)
        authRepository = AuthRepository(SessionManager(this))

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        intent.getStringExtra(EXTRA_SESSION_MESSAGE)?.let(::tampilkanPesanKesalahan)

        binding.btnTogglePasswordMasuk.setOnClickListener {
            sandiTerlihat = !sandiTerlihat
            if (sandiTerlihat) {
                binding.etPasswordMasuk.transformationMethod = null
                binding.btnTogglePasswordMasuk.setImageResource(R.drawable.ic_visibility)
            } else {
                binding.etPasswordMasuk.transformationMethod = PasswordTransformationMethod.getInstance()
                binding.btnTogglePasswordMasuk.setImageResource(R.drawable.ic_visibility_off)
            }
            binding.etPasswordMasuk.setSelection(binding.etPasswordMasuk.text.length)
        }

        binding.btnMasuk.setOnClickListener {
            val alamatEmail = binding.etEmailMasuk.text.toString().trim()
            val kataSandi = binding.etPasswordMasuk.text.toString()
            binding.teksPesanKesalahanMasuk.visibility = View.GONE

            when {
                alamatEmail.isEmpty() -> tampilkanPesanKesalahan("Email tidak boleh kosong")
                !android.util.Patterns.EMAIL_ADDRESS.matcher(alamatEmail).matches() ->
                    tampilkanPesanKesalahan("Format email tidak valid")
                kataSandi.isEmpty() -> tampilkanPesanKesalahan("Password tidak boleh kosong")
                else -> mulaiLogin(alamatEmail, kataSandi)
            }
        }

        binding.tvLupaPassword.setOnClickListener {
            startActivity(Intent(this, AktivitasLupaKataSandi::class.java))
        }

        binding.tvDaftarSekarang.setOnClickListener {
            startActivity(Intent(this, AktivitasDaftar::class.java))
        }
    }

    private fun mulaiLogin(email: String, password: String) {
        if (LocalNetworkAccess.permissionRequired(this)) {
            pendingLogin = { mulaiLogin(email, password) }
            binding.btnMasuk.isEnabled = false
            localNetworkPermissionLauncher.launch(LocalNetworkAccess.PERMISSION)
            return
        }
        binding.btnMasuk.isEnabled = false
        activityScope.launch {
            val result = authRepository.login(email, password)
            binding.btnMasuk.isEnabled = true
            when (result) {
                is LoginResult.Success -> {
                    Toast.makeText(this@AktivitasMasuk, "Berhasil masuk!", Toast.LENGTH_SHORT).show()
                    startActivity(Intent(this@AktivitasMasuk, AktivitasUtama::class.java))
                    finish()
                }
                is LoginResult.HttpFailure -> tampilkanPesanKesalahan(
                    when (result.status) {
                        401 -> "Email atau password salah."
                        422 -> "Periksa kembali email dan password."
                        else -> "Login belum dapat diproses. Silakan coba lagi."
                    }
                )
                LoginResult.NetworkFailure ->
                    tampilkanPesanKesalahan("Tidak dapat terhubung ke server. Periksa koneksi lokal.")
                LoginResult.InvalidResponse ->
                    tampilkanPesanKesalahan("Respons server tidak dapat diproses. Silakan coba lagi.")
            }
        }
    }

    private fun tampilkanPesanKesalahan(pesan: String) {
        binding.teksPesanKesalahanMasuk.text = pesan
        binding.teksPesanKesalahanMasuk.visibility = View.VISIBLE
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_SESSION_MESSAGE = "com.example.planify.EXTRA_SESSION_MESSAGE"
    }
}
