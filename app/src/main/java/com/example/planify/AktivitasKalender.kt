package com.example.planify

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import com.example.planify.data.PlanifyRepository
import com.example.planify.databinding.AktivitasKalenderBinding
import com.example.planify.inti.jaringan.KegiatanDto
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class AktivitasKalender : AppCompatActivity() {
    private lateinit var binding: AktivitasKalenderBinding
    private lateinit var adaptorKalender: AdaptorKalender
    private lateinit var repository: PlanifyRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val calendarAktif: Calendar = Calendar.getInstance()
    private var tanggalTerpilih: Calendar = Calendar.getInstance()
    private var kegiatan = emptyList<KegiatanDto>()
    private val formatTanggal = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasKalenderBinding.inflate(layoutInflater)
        setContentView(binding.root)
        repository = PlanifyRepository(SessionManager(this))
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainKalender) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        aturKalenderGrid()
        aturNavigasiBulan()
        binding.tombolTambahKalender.setOnClickListener {
            startActivity(Intent(this, AktivitasFormTambahKegiatan::class.java)
                .putExtra("tanggal", formatTanggal.format(tanggalTerpilih.time)))
        }
        binding.bingkaiProfilKalender.setOnClickListener { startActivity(Intent(this, AktivitasProfil::class.java)) }
        aturNavigasiBawah()
    }

    override fun onResume() {
        super.onResume()
        muatKegiatan()
    }

    private fun muatKegiatan() {
        activityScope.launch {
            try {
                kegiatan = repository.getKegiatan()
                perbaruiTampilanKalender()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(this@AktivitasKalender, "Kegiatan kalender gagal dimuat.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun aturKalenderGrid() {
        adaptorKalender = AdaptorKalender(emptyList()) { model ->
            model.tanggalCalendar?.let {
                tanggalTerpilih = it
                perbaruiTampilanKalender()
                tampilkanKegiatanTanggalTerpilih()
            }
        }
        binding.recyclerViewGridKalender.layoutManager = GridLayoutManager(this, 7)
        binding.recyclerViewGridKalender.adapter = adaptorKalender
        perbaruiTampilanKalender()
    }

    private fun perbaruiTampilanKalender() {
        binding.teksBulanTahun.text = SimpleDateFormat("MMMM yyyy", Locale("id", "ID")).format(calendarAktif.time)
        val dateLabel = SimpleDateFormat("d MMMM", Locale("id", "ID")).format(tanggalTerpilih.time)
        val selectedKey = formatTanggal.format(tanggalTerpilih.time)
        val count = kegiatan.count { it.tanggal == selectedKey }
        binding.teksJudulInfoTanggal.text = if (count == 0) "Kegiatan • $dateLabel" else "Kegiatan • $dateLabel ($count)"
        adaptorKalender.perbaruiData(buatDaftarTanggalBulanan(calendarAktif))
    }

    private fun buatDaftarTanggalBulanan(calendar: Calendar): List<ModelTanggal> {
        val result = mutableListOf<ModelTanggal>()
        val temp = calendar.clone() as Calendar
        temp.set(Calendar.DAY_OF_MONTH, 1)
        val offset = temp.get(Calendar.DAY_OF_WEEK) - 1
        val maxDay = temp.getActualMaximum(Calendar.DAY_OF_MONTH)
        repeat(offset) { result.add(ModelTanggal(null, "", false, false, false)) }
        for (day in 1..maxDay) {
            val dayCal = calendar.clone() as Calendar
            dayCal.set(Calendar.DAY_OF_MONTH, day)
            val key = formatTanggal.format(dayCal.time)
            val selected = sameDay(dayCal, tanggalTerpilih)
            val hasActivity = kegiatan.any { it.tanggal == key }
            result.add(ModelTanggal(dayCal, day.toString(), true, selected, hasActivity))
        }
        return result
    }

    private fun sameDay(first: Calendar, second: Calendar) =
        first.get(Calendar.YEAR) == second.get(Calendar.YEAR) &&
            first.get(Calendar.DAY_OF_YEAR) == second.get(Calendar.DAY_OF_YEAR)

    private fun tampilkanKegiatanTanggalTerpilih() {
        val key = formatTanggal.format(tanggalTerpilih.time)
        val events = kegiatan.filter { it.tanggal == key }
        if (events.isEmpty()) return
        val rows = events.map { event ->
            val time = event.waktu?.take(5)?.let { "$it • " }.orEmpty()
            "$time${event.judul} — ${event.status}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(SimpleDateFormat("d MMMM yyyy", Locale("id", "ID")).format(tanggalTerpilih.time))
            .setItems(rows, null)
            .setPositiveButton("Tutup", null)
            .show()
    }

    private fun aturNavigasiBulan() {
        binding.tombolBulanSebelumnya.setOnClickListener {
            calendarAktif.add(Calendar.MONTH, -1)
            perbaruiTampilanKalender()
        }
        binding.tombolBulanBerikutnya.setOnClickListener {
            calendarAktif.add(Calendar.MONTH, 1)
            perbaruiTampilanKalender()
        }
    }

    private fun aturNavigasiBawah() {
        binding.menuBerandaKalender.setOnClickListener { buka(AktivitasUtama::class.java) }
        binding.menuJadwalKalender.setOnClickListener { buka(AktivitasJadwal::class.java) }
        binding.menuCatatanKalender.setOnClickListener { buka(AktivitasCatatan::class.java) }
        binding.menuKegiatanKalender.setOnClickListener { buka(AktivitasKegiatan::class.java) }
        binding.menuKalenderKalender.setOnClickListener {}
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
