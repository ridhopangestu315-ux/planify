package com.example.planify

import android.os.Bundle
import android.view.View
import android.widget.PopupMenu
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
import com.example.planify.inti.jaringan.JadwalRequest
import com.example.planify.inti.sesi.SessionManager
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
    private var hariAktif = "Senin"
    private var waktuPengingatAktif = "10 menit sebelumnya"
    private var jadwalId: Long? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasFormTambahJadwalBinding.inflate(layoutInflater)
        setContentView(binding.root)
        repository = PlanifyRepository(SessionManager(this))
        jadwalId = intent.getLongExtra("jadwal_id", -1L).takeIf { it > 0L }
        hariAktif = intent.getStringExtra("hari") ?: "Senin"

        ViewCompat.setOnApplyWindowInsetsListener(binding.mainFormTambahJadwal) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        binding.tombolKembaliFormJadwal.setOnClickListener { finish() }
        aturPillsHari()
        binding.layoutJamMulai.setOnClickListener { bukaTimePicker { h, m -> setJam(binding.teksJamMulaiTerpilih, h, m) } }
        binding.layoutJamSelesai.setOnClickListener { bukaTimePicker { h, m -> setJam(binding.teksJamSelesaiTerpilih, h, m) } }
        binding.switchPengingatJadwal.setOnCheckedChangeListener { _, checked -> aturStatusPengingat(checked) }
        binding.kartuWaktuPengingat.setOnClickListener {
            if (binding.switchPengingatJadwal.isChecked) bukaMenuWaktuPengingat()
        }
        binding.tombolSimpanJadwal.setOnClickListener { simpanJadwal() }
        aturStatusPengingat(binding.switchPengingatJadwal.isChecked)
        jadwalId?.let(::muatJadwal)
    }

    private fun aturPillsHari() {
        val pills = listOf(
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
                hariAktif = day
                perbaruiTampilanHari(pills.map { it.first }, day)
            }
        }
        perbaruiTampilanHari(pills.map { it.first }, hariAktif)
    }

    private fun perbaruiTampilanHari(pills: List<Triple<View, android.widget.TextView, View>>, selected: String) {
        val names = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
        pills.forEachIndexed { index, triple ->
            val active = names[index] == selected
            triple.first.setBackgroundResource(if (active) R.drawable.latar_hari_jadwal_aktif else R.drawable.latar_hari_jadwal_normal)
            triple.second.setTextColor(android.graphics.Color.parseColor(if (active) "#3B82F6" else "#172443"))
            triple.third.visibility = if (active) View.VISIBLE else View.GONE
        }
    }

    private fun setJam(view: android.widget.TextView, hour: Int, minute: Int) {
        view.text = String.format(Locale.ROOT, "%02d:%02d", hour, minute)
        view.setTextColor(android.graphics.Color.parseColor("#172443"))
    }

    private fun bukaTimePicker(onSelect: (Int, Int) -> Unit) {
        val now = Calendar.getInstance()
        TimePickerDialog(this, { _: TimePicker, h: Int, m: Int -> onSelect(h, m) },
            now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true).show()
    }

    private fun aturStatusPengingat(aktif: Boolean) {
        binding.kartuWaktuPengingat.isEnabled = aktif
        binding.kartuWaktuPengingat.alpha = if (aktif) 1f else 0.4f
    }

    private fun bukaMenuWaktuPengingat() {
        val popup = PopupMenu(this, binding.kartuWaktuPengingat)
        listOf("5 menit sebelumnya", "10 menit sebelumnya", "30 menit sebelumnya", "1 jam sebelumnya").forEach(popup.menu::add)
        popup.setOnMenuItemClickListener { item ->
            waktuPengingatAktif = item.title.toString()
            binding.teksWaktuPengingatTerpilih.text = waktuPengingatAktif
            true
        }
        popup.show()
    }

    private fun muatJadwal(id: Long) {
        binding.tombolSimpanJadwal.isEnabled = false
        activityScope.launch {
            try {
                val item = repository.getJadwal(id)
                binding.etNamaJadwal.setText(item.namaJadwal)
                hariAktif = item.hari
                val pills = listOf(
                    Triple(binding.pillSen, binding.teksSen, binding.centangSen),
                    Triple(binding.pillSel, binding.teksSel, binding.centangSel),
                    Triple(binding.pillRab, binding.teksRab, binding.centangRab),
                    Triple(binding.pillKam, binding.teksKam, binding.centangKam),
                    Triple(binding.pillJum, binding.teksJum, binding.centangJum),
                    Triple(binding.pillSab, binding.teksSab, binding.centangSab),
                    Triple(binding.pillMin, binding.teksMin, binding.centangMin)
                )
                perbaruiTampilanHari(pills, hariAktif)
                setJam(binding.teksJamMulaiTerpilih, item.jamMulai.substring(0, 2).toInt(), item.jamMulai.substring(3, 5).toInt())
                item.jamSelesai?.let { setJam(binding.teksJamSelesaiTerpilih, it.substring(0, 2).toInt(), it.substring(3, 5).toInt()) }
                binding.switchPengingatJadwal.isChecked = item.pengingatAktif != 0
                waktuPengingatAktif = when (item.pengingatMenit) {
                    5 -> "5 menit sebelumnya"
                    30 -> "30 menit sebelumnya"
                    60 -> "1 jam sebelumnya"
                    else -> "10 menit sebelumnya"
                }
                binding.teksWaktuPengingatTerpilih.text = waktuPengingatAktif
                aturStatusPengingat(binding.switchPengingatJadwal.isChecked)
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
        val start = binding.teksJamMulaiTerpilih.text.toString()
        if (name.isEmpty()) {
            binding.etNamaJadwal.error = "Nama jadwal harus diisi"
            binding.etNamaJadwal.requestFocus()
            return
        }
        if (start == "Jam Mulai") {
            Toast.makeText(this, "Jam mulai harus dipilih", Toast.LENGTH_SHORT).show()
            return
        }
        val end = binding.teksJamSelesaiTerpilih.text.toString().takeIf { it != "Jam Selesai" }
        val minutes = when (waktuPengingatAktif) {
            "5 menit sebelumnya" -> 5
            "30 menit sebelumnya" -> 30
            "1 jam sebelumnya" -> 60
            else -> 10
        }
        val request = JadwalRequest(
            namaJadwal = name,
            hari = hariAktif,
            jamMulai = start,
            jamSelesai = end,
            pengingatAktif = binding.switchPengingatJadwal.isChecked,
            pengingatMenit = minutes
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
