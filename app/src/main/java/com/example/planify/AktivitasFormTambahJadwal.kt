package com.example.planify

import android.os.Bundle
import android.view.View
import android.widget.TimePicker
import android.widget.Toast
import android.app.TimePickerDialog
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.data.ApiHttpFailure
import com.example.planify.data.PlanifyRepository
import com.example.planify.databinding.AktivitasFormTambahJadwalBinding
import com.example.planify.inti.jaringan.daftarHariJadwal
import com.example.planify.inti.jaringan.JadwalRequest
import com.example.planify.inti.sesi.SessionManager
import com.google.gson.JsonNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

class AktivitasFormTambahJadwal : AppCompatActivity() {
    private lateinit var binding: AktivitasFormTambahJadwalBinding
    private lateinit var repository: PlanifyRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val hariDipilih = linkedSetOf<String>()
    private var jadwalId: Long? = null

    private var jamSelesai: String? = null
    private var menit = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasFormTambahJadwalBinding.inflate(layoutInflater)
        setContentView(binding.root)
        menit = com.example.planify.inti.notifikasi.ReminderScheduler.minutes(this, true)
        binding.pilihMenit.bindMinutes(menit) { menit = it }
        binding.switchIngatkanSaya.isChecked = true
        repository = PlanifyRepository(SessionManager(this))
        jadwalId = intent.getLongExtra("jadwal_id", -1L).takeIf { it > 0L }
        val hariAwal = intent.getStringExtra("hari") ?: "Senin"
        hariDipilih.clear()
        hariDipilih.addAll(if (hariAwal == "Setiap Hari") daftarHariJadwal else listOf(hariAwal).filter { it in daftarHariJadwal })
        if (hariDipilih.isEmpty()) hariDipilih.add("Senin")
        binding.teksJudulFormJadwal.text = if (jadwalId == null) "Tambah Jadwal" else "Edit Jadwal"

        ViewCompat.setOnApplyWindowInsetsListener(binding.mainFormTambahJadwal) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        binding.tombolKembaliFormJadwal.setOnClickListener { finish() }
        aturPillsHari()
        binding.layoutWaktuAlarm.setOnClickListener {
            bukaTimePicker { h, m -> setJam(binding.teksWaktuAlarmTerpilih, h, m) }
        }
        binding.tombolSimpanJadwal.setOnClickListener { simpanJadwal() }
        jadwalId?.let(::muatJadwal)
    }

    private fun aturPillsHari() {
        val pills = listOf(
            Triple(binding.pillSetiapHari, binding.teksSetiapHari, binding.centangSetiapHari) to "Setiap Hari",
            Triple(binding.pillSen, binding.teksSen, binding.centangSen) to "Senin",
            Triple(binding.pillSel, binding.teksSel, binding.centangSel) to "Selasa",
            Triple(binding.pillRab, binding.teksRab, binding.centangRab) to "Rabu",
            Triple(binding.pillKam, binding.teksKam, binding.centangKam) to "Kamis",
            Triple(binding.pillJum, binding.teksJum, binding.centangJum) to "Jumat",
            Triple(binding.pillSab, binding.teksSab, binding.centangSab) to "Sabtu",
            Triple(binding.pillMin, binding.teksMin, binding.centangMin) to "Minggu"
        )
        pills.forEach { (views, day) ->
            views.first.setOnClickListener {
                if (day == "Setiap Hari") {
                    if (hariDipilih.containsAll(daftarHariJadwal)) {
                        hariDipilih.clear()
                    } else {
                        hariDipilih.clear()
                        hariDipilih.addAll(daftarHariJadwal)
                    }
                } else if (!hariDipilih.add(day)) {
                    hariDipilih.remove(day)
                }
                perbaruiTampilanHari(pills)
            }
        }
        perbaruiTampilanHari(pills)
    }

    private fun perbaruiTampilanHari(
        pills: List<Pair<Triple<View, android.widget.TextView, View>, String>>
    ) {
        pills.forEach { (triple, day) ->
            val active = if (day == "Setiap Hari") {
                hariDipilih.containsAll(daftarHariJadwal)
            } else day in hariDipilih
            triple.first.setBackgroundResource(
                if (active) R.drawable.latar_hari_form_terpilih else R.drawable.latar_hari_form_tidak_terpilih
            )
            triple.second.setTextColor(android.graphics.Color.parseColor(if (active) "#FFFFFF" else "#172443"))
            (triple.third as? android.widget.ImageView)?.imageTintList = android.content.res.ColorStateList.valueOf(
                android.graphics.Color.parseColor(if (active) "#FFFFFF" else "#172443")
            )
            triple.third.visibility = if (active) View.VISIBLE else View.GONE
        }
    }

    private fun setJam(view: android.widget.TextView, hour: Int, minute: Int) {
        view.text = String.format(Locale.ROOT, "%02d:%02d", hour, minute)
        view.setTextColor(android.graphics.Color.parseColor("#172443"))
    }

    private fun bukaTimePicker(onSelect: (Int, Int) -> Unit) {
        val now = Calendar.getInstance()
        val current = binding.teksWaktuAlarmTerpilih.text.toString().split(':')
        val hour = current.getOrNull(0)?.toIntOrNull() ?: now.get(Calendar.HOUR_OF_DAY)
        val minute = current.getOrNull(1)?.toIntOrNull() ?: now.get(Calendar.MINUTE)
        TimePickerDialog(this, { _: TimePicker, h: Int, m: Int -> onSelect(h, m) },
            hour, minute, true).show()
    }

    private fun muatJadwal(id: Long) {
        binding.tombolSimpanJadwal.isEnabled = false
        activityScope.launch {
            try {
                val item = repository.getJadwal(id)
                jamSelesai = item.jamSelesai
                menit = item.pengingatMenit
                binding.pilihMenit.bindMinutes(menit) { menit = it }
                binding.switchIngatkanSaya.isChecked = item.pengingatAktif != 0
                binding.etNamaJadwal.setText(item.namaJadwal)
                binding.etKeteranganJadwal.setText(item.keterangan.orEmpty())
                hariDipilih.clear()
                hariDipilih.addAll(item.hariAktif.filter { it in daftarHariJadwal })
                val pills = listOf(
                    Triple(binding.pillSetiapHari, binding.teksSetiapHari, binding.centangSetiapHari) to "Setiap Hari",
                    Triple(binding.pillSen, binding.teksSen, binding.centangSen) to "Senin",
                    Triple(binding.pillSel, binding.teksSel, binding.centangSel) to "Selasa",
                    Triple(binding.pillRab, binding.teksRab, binding.centangRab) to "Rabu",
                    Triple(binding.pillKam, binding.teksKam, binding.centangKam) to "Kamis",
                    Triple(binding.pillJum, binding.teksJum, binding.centangJum) to "Jumat",
                    Triple(binding.pillSab, binding.teksSab, binding.centangSab) to "Sabtu",
                    Triple(binding.pillMin, binding.teksMin, binding.centangMin) to "Minggu"
                )
                perbaruiTampilanHari(pills)
                val alarmTime = item.jamMulai.take(5)
                val timeParts = alarmTime.split(':')
                if (timeParts.size == 2) {
                    setJam(binding.teksWaktuAlarmTerpilih, timeParts[0].toInt(), timeParts[1].toInt())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(this@AktivitasFormTambahJadwal, "Jadwal gagal dimuat.", Toast.LENGTH_LONG).show()
                finish()
            } finally {
                binding.tombolSimpanJadwal.isEnabled = true
            }
        }
    }

    private fun simpanJadwal() {
        val name = binding.etNamaJadwal.text.toString().trim()
        val alarmTime = binding.teksWaktuAlarmTerpilih.text.toString()
        if (name.isEmpty()) {
            binding.etNamaJadwal.error = "Nama jadwal harus diisi"
            binding.etNamaJadwal.requestFocus()
            return
        }
        if (!Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(alarmTime)) {
            Toast.makeText(this, "Waktu alarm harus dipilih", Toast.LENGTH_SHORT).show()
            return
        }
        if (hariDipilih.isEmpty()) {
            Toast.makeText(this, "Pilih minimal satu hari alarm.", Toast.LENGTH_SHORT).show()
            return
        }
        val hariTerurut = daftarHariJadwal.filter { it in hariDipilih }
        val hariLegacy = if (hariTerurut.size == daftarHariJadwal.size) "Setiap Hari" else hariTerurut.first()
        val request = JadwalRequest(
            namaJadwal = name,
            keterangan = binding.etKeteranganJadwal.text.toString().trim(),
            hari = hariLegacy,
            hariHari = hariTerurut,
            jamMulai = alarmTime,
            jamSelesai = jamSelesai?.let { com.google.gson.JsonPrimitive(it) } ?: JsonNull.INSTANCE,
            pengingatAktif = binding.switchIngatkanSaya.isChecked,
            pengingatMenit = menit
        )
        binding.tombolSimpanJadwal.isEnabled = false
        binding.tombolSimpanJadwal.text = "Menyimpan..."
        activityScope.launch {
            try {
                val id = jadwalId
                if (id == null) repository.createJadwal(request) else repository.updateJadwal(id, request)
                Toast.makeText(this@AktivitasFormTambahJadwal, "Jadwal tersimpan.", Toast.LENGTH_SHORT).show()
                finish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiHttpFailure) {
                Toast.makeText(this@AktivitasFormTambahJadwal, "Simpan jadwal gagal (HTTP ${e.statusCode}).", Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                Toast.makeText(this@AktivitasFormTambahJadwal, "Jadwal gagal disimpan. Periksa koneksi.", Toast.LENGTH_LONG).show()
            } finally {
                if (!isFinishing) {
                    binding.tombolSimpanJadwal.isEnabled = true
                    binding.tombolSimpanJadwal.text = "Simpan Jadwal"
                }
            }
        }
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }
}
