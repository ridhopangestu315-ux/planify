package com.example.planify

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.planify.data.ApiHttpFailure
import com.example.planify.data.PlanifyRepository
import com.example.planify.databinding.AktivitasKegiatanBinding
import com.example.planify.inti.jaringan.KegiatanDto
import com.example.planify.inti.notifikasi.ReminderScheduler
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AktivitasKegiatan : AppCompatActivity() {
    private lateinit var binding: AktivitasKegiatanBinding
    private lateinit var adaptorKegiatan: AdaptorKegiatan
    private lateinit var repository: PlanifyRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var daftarKegiatan = emptyList<ModelKegiatan>()
    private var filterAktif = "Semua"
    private var sudahMemintaIzinNotifikasi = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasKegiatanBinding.inflate(layoutInflater)
        setContentView(binding.root)
        repository = PlanifyRepository(SessionManager(this))
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainKegiatan) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        aturRecyclerView()
        aturFilter()
        aturNavigasi()
        binding.tombolTambahKegiatan.setOnClickListener {
            startActivity(Intent(this, AktivitasFormTambahKegiatan::class.java))
        }
        binding.bingkaiProfilKegiatan.setOnClickListener { startActivity(Intent(this, AktivitasProfil::class.java)) }
        binding.bingkaiNotifikasiKegiatan.setOnClickListener { startActivity(Intent(this, AktivitasNotifikasiKegiatan::class.java)) }
    }

    override fun onResume() {
        super.onResume()
        muatKegiatan()
    }

    private fun aturRecyclerView() {
        adaptorKegiatan = AdaptorKegiatan(
            emptyList(),
            ketikaCheckboxDiubah = ::konfirmasiPerubahanStatus,
            ketikaItemDitekan = ::bukaDetail,
            ketikaMenuDitekan = ::tampilkanMenuKegiatan
        )
        binding.recyclerViewKegiatan.layoutManager = LinearLayoutManager(this)
        binding.recyclerViewKegiatan.adapter = adaptorKegiatan
    }

    private fun aturFilter() {
        binding.filterSemuaKegiatan.setOnClickListener { pilihFilter(0, "Semua") }
        binding.filterBelumSelesaiKegiatan.setOnClickListener { pilihFilter(1, "Belum Selesai") }
        binding.filterSelesaiKegiatan.setOnClickListener { pilihFilter(2, "Selesai") }
        aturTombolFilter(0)
    }

    private fun pilihFilter(index: Int, value: String) {
        filterAktif = value
        aturTombolFilter(index)
        terapkanFilter()
    }

    private fun aturTombolFilter(index: Int) {
        val buttons = listOf(binding.filterSemuaKegiatan, binding.filterBelumSelesaiKegiatan, binding.filterSelesaiKegiatan)
        buttons.forEachIndexed { i, button ->
            val selected = i == index
            button.setBackgroundResource(if (selected) R.drawable.latar_filter_aktif else R.drawable.latar_filter_tidak_aktif)
            button.setTextColor(if (selected) Color.WHITE else Color.parseColor("#71819A"))
        }
    }

    private fun muatKegiatan() {
        binding.tombolTambahKegiatan.isEnabled = false
        activityScope.launch {
            try {
                val apiActivities = repository.getKegiatan()
                val preferences = getSharedPreferences("PlanifyPrefs", MODE_PRIVATE)
                val remindersEnabled = preferences.getBoolean("notif_kegiatan_aktif", true)
                val minutesBefore = when (preferences.getString("notif_kegiatan_waktu", "10 menit sebelum")) {
                    "5 menit sebelum" -> 5
                    "30 menit sebelum" -> 30
                    "1 jam sebelum" -> 60
                    else -> 10
                }
                apiActivities.forEach { item ->
                    if (remindersEnabled && item.pengingatAktif != 0 && item.status == "Pending") {
                        ReminderScheduler.scheduleActivity(this@AktivitasKegiatan, item, minutesBefore)
                    } else {
                        ReminderScheduler.cancelActivity(this@AktivitasKegiatan, item.id)
                    }
                }
                if (remindersEnabled && apiActivities.any { it.pengingatAktif != 0 && it.status == "Pending" } &&
                    Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                    !sudahMemintaIzinNotifikasi
                ) {
                    sudahMemintaIzinNotifikasi = true
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 702)
                }
                daftarKegiatan = apiActivities.map(::keModel)
                terapkanFilter()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiHttpFailure) {
                tampilkanError("Kegiatan gagal dimuat (HTTP ${e.statusCode}).")
            } catch (_: Exception) {
                tampilkanError("Kegiatan tidak dapat dimuat. Periksa koneksi dan sesi akun.")
            } finally {
                binding.tombolTambahKegiatan.isEnabled = true
            }
        }
    }

    private fun keModel(dto: KegiatanDto): ModelKegiatan {
        val rawDate = dto.tanggal?.trim().orEmpty()
        val parsedDate = parseStrict(rawDate, "yyyy-MM-dd")
        val formattedDate = parsedDate?.let { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).format(it) }
            ?: rawDate.ifBlank { "Tanpa Deadline" }
        val statusSelesai = dto.status.equals("Selesai", ignoreCase = true) ||
            dto.status.equals("completed", ignoreCase = true)
        val deadline = rawDate.takeIf { parsedDate != null }?.let { deadlineMillis(it, dto.waktu) }
        val model = ModelKegiatan(
            idKegiatan = dto.id.toString(),
            namaKegiatan = dto.judul,
            deskripsiKegiatan = dto.deskripsi.orEmpty(),
            tanggalKegiatan = formattedDate,
            statusKegiatan = if (statusSelesai) "Selesai" else "Belum Selesai",
            sudahSelesai = statusSelesai,
            waktuKegiatan = dto.waktu.orEmpty().take(5),
            kategori = dto.kategori.orEmpty(),
            prioritas = dto.prioritas,
            jumlahLampiran = dto.jumlahLampiran,
            deadlineMillis = deadline,
            diperbaruiMillis = parseUpdatedAt(dto.updatedAt)
        )
        val now = System.currentTimeMillis()
        return model.copy(
            labelDeadline = labelDeadline(model, now),
            deadlineTerlambat = !model.sudahSelesai && model.deadlineMillis?.let { it < now } == true
        )
    }

    private fun parseStrict(value: String, pattern: String): Date? {
        if (value.isBlank()) return null
        val formatter = SimpleDateFormat(pattern, Locale.ROOT).apply { isLenient = false }
        val position = ParsePosition(0)
        val parsed = formatter.parse(value, position) ?: return null
        return parsed.takeIf { position.index == value.length }
    }

    private fun deadlineMillis(date: String, time: String?): Long? =
        DeadlineClassifier.parseDeadline(date, time)

    private fun parseUpdatedAt(value: String?): Long? {
        val raw = value?.trim()?.takeIf(String::isNotEmpty) ?: return null
        val patterns = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        return patterns.firstNotNullOfOrNull { pattern -> parseStrict(raw, pattern)?.time }
    }

    private fun labelDeadline(item: ModelKegiatan, nowMillis: Long): String =
        DeadlineClassifier.label(item.deadlineMillis, item.sudahSelesai, nowMillis)

    private fun urutkanKegiatan(items: List<ModelKegiatan>): List<ModelKegiatan> =
        DeadlineClassifier.sort(items, System.currentTimeMillis())

    private fun terapkanFilter() {
        val filtered = when (filterAktif) {
            "Belum Selesai" -> daftarKegiatan.filterNot { it.sudahSelesai }
            "Selesai" -> daftarKegiatan.filter { it.sudahSelesai }
            else -> daftarKegiatan
        }
        adaptorKegiatan.perbaruiData(urutkanKegiatan(filtered))
        binding.teksJumlahTugasAktif.text = "${filtered.size} kegiatan"
        binding.tataLetakKosongKegiatan.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        binding.recyclerViewKegiatan.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun konfirmasiPerubahanStatus(item: ModelKegiatan, selesai: Boolean) {
        val title = if (selesai) "Konfirmasi Penyelesaian" else "Konfirmasi Penyelesaian"
        val message = if (selesai) {
            "Apakah Anda sudah menyelesaikan kegiatan ini?"
        } else {
            "Kembalikan kegiatan ini ke status Pending?"
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton(if (selesai) "Belum, kembali" else "Batal", null)
            .setPositiveButton(if (selesai) "Ya, sudah selesai" else "Ya, kembalikan") { _, _ ->
                ubahStatus(item, selesai)
            }
            .show()
    }

    private fun ubahStatus(item: ModelKegiatan, selesai: Boolean) {
        activityScope.launch {
            try {
                repository.updateKegiatanStatus(item.idKegiatan.toLong(), if (selesai) "Selesai" else "Pending")
                if (selesai) ReminderScheduler.cancelActivity(this@AktivitasKegiatan, item.idKegiatan.toLong())
                muatKegiatan()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiHttpFailure) {
                tampilkanError("Status tidak dapat diperbarui (HTTP ${e.statusCode}).")
                muatKegiatan()
            } catch (_: Exception) {
                tampilkanError("Status tidak dapat diperbarui. Periksa koneksi.")
                muatKegiatan()
            }
        }
    }

    private fun tampilkanMenuKegiatan(item: ModelKegiatan, anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("Detail")
            menu.add("Edit")
            menu.add("Hapus")
            setOnMenuItemClickListener { selected ->
                when (selected.title.toString()) {
                    "Detail" -> bukaDetail(item)
                    "Edit" -> bukaForm(item)
                    "Hapus" -> konfirmasiHapus(item)
                }
                true
            }
            show()
        }
    }

    private fun bukaDetail(item: ModelKegiatan) {
        startActivity(Intent(this, AktivitasDetailKegiatan::class.java).putExtra("kegiatan_id", item.idKegiatan.toLong()))
    }

    private fun bukaForm(item: ModelKegiatan) {
        startActivity(Intent(this, AktivitasFormTambahKegiatan::class.java).putExtra("kegiatan_id", item.idKegiatan.toLong()))
    }

    private fun konfirmasiHapus(item: ModelKegiatan) {
        AlertDialog.Builder(this)
            .setTitle("Hapus kegiatan?")
            .setMessage("Apakah Anda yakin ingin menghapus kegiatan ini?")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus") { _, _ -> hapusKegiatan(item) }
            .show()
    }

    private fun hapusKegiatan(item: ModelKegiatan) {
        activityScope.launch {
            try {
                repository.deleteKegiatan(item.idKegiatan.toLong())
                ReminderScheduler.cancelActivity(this@AktivitasKegiatan, item.idKegiatan.toLong())
                Toast.makeText(this@AktivitasKegiatan, "Kegiatan dihapus.", Toast.LENGTH_SHORT).show()
                muatKegiatan()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiHttpFailure) {
                tampilkanError("Kegiatan gagal dihapus (HTTP ${e.statusCode}).")
            } catch (_: Exception) {
                tampilkanError("Kegiatan gagal dihapus. Periksa koneksi.")
            }
        }
    }

    private fun aturNavigasi() {
        binding.menuBerandaKegiatan.setOnClickListener { buka(AktivitasUtama::class.java) }
        binding.menuJadwalKegiatan.setOnClickListener { buka(AktivitasJadwal::class.java) }
        binding.menuCatatanKegiatan.setOnClickListener { buka(AktivitasCatatan::class.java) }
        binding.menuKegiatanKegiatan.setOnClickListener {}
        binding.menuKalenderKegiatan.setOnClickListener { buka(AktivitasKalender::class.java) }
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
