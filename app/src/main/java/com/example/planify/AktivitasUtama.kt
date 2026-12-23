package com.example.planify

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.data.PlanifyRepository
import com.example.planify.databinding.BottomSheetTambahBaruBinding
import com.example.planify.inti.sesi.SessionManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.floatingactionbutton.FloatingActionButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AktivitasUtama : AppCompatActivity() {
    private lateinit var repository: PlanifyRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.aktivitas_beranda)
        repository = PlanifyRepository(SessionManager(this))
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        findViewById<FrameLayout>(R.id.bingkaiProfil).setOnClickListener {
            startActivity(Intent(this, AktivitasProfil::class.java))
        }
        findViewById<FloatingActionButton>(R.id.tombolTambah).setOnClickListener {
            tampilkanBottomSheetTambahBaru()
        }
        findViewById<TextView>(R.id.teksLihatSemua).setOnClickListener { buka(AktivitasKegiatan::class.java) }
        findViewById<LinearLayout>(R.id.menuBeranda).setOnClickListener {}
        findViewById<LinearLayout>(R.id.menuJadwal).setOnClickListener { buka(AktivitasJadwal::class.java) }
        findViewById<LinearLayout>(R.id.menuCatatan).setOnClickListener { buka(AktivitasCatatan::class.java) }
        findViewById<LinearLayout>(R.id.menuKegiatan).setOnClickListener { buka(AktivitasKegiatan::class.java) }
        findViewById<LinearLayout>(R.id.menuKalender).setOnClickListener { buka(AktivitasKalender::class.java) }
    }

    override fun onResume() {
        super.onResume()
        if (::repository.isInitialized) muatRingkasan()
    }

    private fun muatRingkasan() {
        activityScope.launch {
            try {
                val activities = repository.getKegiatan()
                findViewById<TextView>(R.id.teksJumlahKegiatan).text = "${activities.size} Kegiatan"
                findViewById<View>(R.id.tataLetakKegiatanKosong).visibility =
                    if (activities.isEmpty()) View.VISIBLE else View.GONE
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(this@AktivitasUtama, "Ringkasan kegiatan gagal dimuat.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun tampilkanBottomSheetTambahBaru() {
        val dialog = BottomSheetDialog(this)
        val viewBinding = BottomSheetTambahBaruBinding.inflate(layoutInflater)
        dialog.setContentView(viewBinding.root)
        viewBinding.tombolTutupBottomSheet.setOnClickListener { dialog.dismiss() }
        viewBinding.kartuTambahKegiatan.setOnClickListener {
            dialog.dismiss()
            startActivity(Intent(this, AktivitasFormTambahKegiatan::class.java))
        }
        viewBinding.kartuTambahJadwal.setOnClickListener {
            dialog.dismiss()
            startActivity(Intent(this, AktivitasFormTambahJadwal::class.java))
        }
        viewBinding.kartuBuatCatatan.setOnClickListener {
            dialog.dismiss()
            startActivity(Intent(this, AktivitasFormTambahCatatan::class.java))
        }
        dialog.show()
    }

    private fun buka(activity: Class<*>) {
        startActivity(Intent(this, activity).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        overridePendingTransition(0, 0)
        finish()
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }
}
