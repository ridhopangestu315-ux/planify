package com.example.planify

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.planify.data.ApiHttpFailure
import com.example.planify.data.PlanifyRepository
import com.example.planify.databinding.AktivitasJadwalBinding
import com.example.planify.inti.jaringan.JadwalDto
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AktivitasJadwal : AppCompatActivity() {
    private lateinit var binding: AktivitasJadwalBinding
    private lateinit var repository: PlanifyRepository
    private lateinit var adapter: AdaptorJadwal
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var hariTerpilih = SimpleDateFormat("EEEE", Locale("id", "ID")).format(Date())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.hasExtra("version") &&
            !com.example.planify.inti.notifikasi.ReminderScheduler.valid(this, intent)) return finish()
        enableEdgeToEdge()
        binding = AktivitasJadwalBinding.inflate(layoutInflater)
        setContentView(binding.root)
        repository = PlanifyRepository(SessionManager(this))
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainJadwal) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        adapter = AdaptorJadwal(emptyList(), ::bukaForm, ::konfirmasiHapus)
        binding.recyclerViewJadwal.layoutManager = LinearLayoutManager(this)
        binding.recyclerViewJadwal.adapter = adapter
        aturPemilihanHari()
        binding.tombolTambahJadwal.setOnClickListener {
            startActivity(Intent(this, AktivitasFormTambahJadwal::class.java).putExtra("hari", hariTerpilih))
        }
        binding.bingkaiProfilJadwal.setOnClickListener { startActivity(Intent(this, AktivitasProfil::class.java)) }
        binding.bingkaiNotifikasi.setOnClickListener { startActivity(Intent(this, AktivitasNotifikasiJadwal::class.java)) }
        aturNavigasiBawah()
    }

    override fun onResume() {
        super.onResume()
        intent.getStringExtra("hari")?.let { hariTerpilih = it; intent.removeExtra("hari") }
        binding.teksJudulJadwalHarian.text = "Jadwal Hari $hariTerpilih"
        tandaiHariTerpilih()
        if (::repository.isInitialized && ::adapter.isInitialized) muatJadwal()
    }

    private fun aturPemilihanHari() {
        val days = listOf(
            binding.kotakHariSenin to "Senin", binding.kotakHariSelasa to "Selasa",
            binding.kotakHariRabu to "Rabu", binding.kotakHariKamis to "Kamis",
            binding.kotakHariJumat to "Jumat", binding.kotakHariSabtu to "Sabtu",
            binding.kotakHariMinggu to "Minggu"
        )
        days.forEach { (view, day) -> view.setOnClickListener {
            hariTerpilih = day
            binding.teksJudulJadwalHarian.text = "Jadwal Hari $day"
            tandaiHariTerpilih()
            tampilkanJadwal()
        } }
    }

    private fun tandaiHariTerpilih() {
        val days = listOf(
            binding.kotakHariSenin to "Senin", binding.kotakHariSelasa to "Selasa",
            binding.kotakHariRabu to "Rabu", binding.kotakHariKamis to "Kamis",
            binding.kotakHariJumat to "Jumat", binding.kotakHariSabtu to "Sabtu",
            binding.kotakHariMinggu to "Minggu"
        )
        days.forEach { (view, day) -> view.setBackgroundResource(
            if (day == hariTerpilih) R.drawable.latar_hari_terpilih else R.drawable.latar_hari_tidak_terpilih
        ) }
        days.forEach { (view, day) ->
            view.setTextColor(if (day == hariTerpilih) android.graphics.Color.WHITE else android.graphics.Color.parseColor("#182B49"))
        }
    }

    private var semuaJadwal: List<JadwalDto> = emptyList()

    private fun tampilkanJadwal() {
        val rows = semuaJadwal.filter { hariTerpilih in it.hariAktif }
        adapter.update(rows) {
            val target = intent.getLongExtra("jadwal_id", -1)
            if (target > 0) {
                rows.indexOfFirst { it.id == target }.takeIf { it >= 0 }?.let {
                    binding.recyclerViewJadwal.scrollToPosition(it)
                }
                intent.removeExtra("jadwal_id")
            }
        }
        binding.badgeJumlahJadwal.text = "${rows.size} Jadwal"
        binding.tataLetakKosongJadwal.visibility = if (rows.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
        binding.recyclerViewJadwal.visibility = if (rows.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
    }

    private fun muatJadwal() {
        binding.tombolTambahJadwal.isEnabled = false
        activityScope.launch {
            try {
                semuaJadwal = repository.getJadwal()
                tampilkanJadwal()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiHttpFailure) {
                tampilkanError("Jadwal gagal dimuat (HTTP ${e.statusCode}).")
            } catch (_: Exception) {
                tampilkanError("Jadwal tidak dapat dimuat. Periksa koneksi dan sesi akun.")
            } finally {
                binding.tombolTambahJadwal.isEnabled = true
            }
        }
    }

    private fun bukaForm(item: JadwalDto) {
        startActivity(Intent(this, AktivitasFormTambahJadwal::class.java).putExtra("jadwal_id", item.id))
    }

    private fun konfirmasiHapus(item: JadwalDto) {
        AlertDialog.Builder(this)
            .setTitle("Hapus jadwal?")
            .setMessage("Jadwal ini akan dihapus dari akun Anda.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus") { _, _ ->
                activityScope.launch {
                    try {
                        repository.deleteJadwal(item.id)
                        Toast.makeText(this@AktivitasJadwal, "Jadwal dihapus.", Toast.LENGTH_SHORT).show()
                        semuaJadwal = semuaJadwal.filterNot { it.id == item.id }
                        tampilkanJadwal()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        tampilkanError("Jadwal gagal dihapus.")
                    }
                }
            }.show()
    }

    private fun aturNavigasiBawah() {
        binding.menuBerandaJadwal.setOnClickListener { buka(AktivitasUtama::class.java) }
        binding.menuJadwalJadwal.setOnClickListener {}
        binding.menuCatatanJadwal.setOnClickListener { buka(AktivitasCatatan::class.java) }
        binding.menuKegiatanJadwal.setOnClickListener { buka(AktivitasKegiatan::class.java) }
        binding.menuKalenderJadwal.setOnClickListener { buka(AktivitasKalender::class.java) }
    }

    private fun buka(activity: Class<*>) {
        startActivity(Intent(this, activity).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        overridePendingTransition(0, 0)
        finish()
        overridePendingTransition(0, 0)
    }

    private fun tampilkanError(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }
}
