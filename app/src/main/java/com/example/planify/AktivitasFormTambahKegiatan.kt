package com.example.planify

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.data.ApiHttpFailure
import com.example.planify.data.PlanifyRepository
import com.example.planify.databinding.AktivitasFormTambahKegiatanBinding
import com.example.planify.inti.jaringan.KegiatanRequest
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

class AktivitasFormTambahKegiatan : AppCompatActivity() {
    private lateinit var binding: AktivitasFormTambahKegiatanBinding
    private lateinit var repository: PlanifyRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var prioritasAktif = "Sedang"
    private var kategoriAktif = "Akademik"
    private var statusAktif = "Pending"
    private var kegiatanId: Long? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasFormTambahKegiatanBinding.inflate(layoutInflater)
        setContentView(binding.root)
        repository = PlanifyRepository(SessionManager(this))
        kegiatanId = intent.getLongExtra("kegiatan_id", -1L).takeIf { it > 0L }
        intent.getStringExtra("tanggal")?.let { isoDate ->
            runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(isoDate) }.getOrNull()?.let { date ->
                binding.teksTanggalTerpilih.text = SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(date)
                binding.teksTanggalTerpilih.setTextColor(android.graphics.Color.parseColor("#172443"))
            }
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.mainFormTambahKegiatan) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        binding.tombolKembaliFormKegiatan.setOnClickListener { finish() }
        binding.layoutPilihTanggal.setOnClickListener { bukaDatePicker() }
        binding.layoutPilihWaktu.setOnClickListener { bukaTimePicker() }
        binding.pillRendah.setOnClickListener { aturPrioritas("Rendah") }
        binding.pillSedang.setOnClickListener { aturPrioritas("Sedang") }
        binding.pillTinggi.setOnClickListener { aturPrioritas("Tinggi") }
        binding.layoutDropdownKategori.setOnClickListener { bukaMenuKategori() }
        binding.tombolSimpanKegiatan.setOnClickListener { simpanKegiatan() }
        kegiatanId?.let(::muatKegiatan)
    }

    private fun bukaDatePicker() {
        val calendar = Calendar.getInstance()
        DatePickerDialog(
            this,
            { _, year, month, day ->
                binding.teksTanggalTerpilih.text = String.format(Locale.ROOT, "%02d/%02d/%04d", day, month + 1, year)
                binding.teksTanggalTerpilih.setTextColor(android.graphics.Color.parseColor("#172443"))
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun bukaTimePicker() {
        val calendar = Calendar.getInstance()
        TimePickerDialog(this, { _, hour, minute ->
            binding.teksWaktuTerpilih.text = String.format(Locale.ROOT, "%02d:%02d", hour, minute)
            binding.teksWaktuTerpilih.setTextColor(android.graphics.Color.parseColor("#172443"))
        }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true).show()
    }

    private fun aturPrioritas(value: String) {
        prioritasAktif = value
        binding.pillRendah.setBackgroundResource(R.drawable.latar_prioritas_tidak_aktif)
        binding.pillSedang.setBackgroundResource(R.drawable.latar_prioritas_tidak_aktif)
        binding.pillTinggi.setBackgroundResource(R.drawable.latar_prioritas_tidak_aktif)
        when (value) {
            "Rendah" -> binding.pillRendah.setBackgroundResource(R.drawable.latar_prioritas_rendah)
            "Sedang" -> binding.pillSedang.setBackgroundResource(R.drawable.latar_prioritas_sedang)
            "Tinggi" -> binding.pillTinggi.setBackgroundResource(R.drawable.latar_prioritas_tinggi)
        }
    }

    private fun bukaMenuKategori() {
        val popup = PopupMenu(this, binding.layoutDropdownKategori)
        listOf("Akademik", "Tugas", "Pribadi", "Lainnya").forEach(popup.menu::add)
        popup.setOnMenuItemClickListener { item ->
            kategoriAktif = item.title.toString()
            binding.teksKategoriTerpilih.text = kategoriAktif
            binding.teksKategoriTerpilih.setTextColor(android.graphics.Color.parseColor("#172443"))
            true
        }
        popup.show()
    }

    private fun muatKegiatan(id: Long) {
        binding.tombolSimpanKegiatan.isEnabled = false
        activityScope.launch {
            try {
                val item = repository.getKegiatan(id)
                binding.etJudulKegiatan.setText(item.judul)
                binding.etDeskripsiKegiatan.setText(item.deskripsi.orEmpty())
                val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(item.tanggal)
                if (date != null) {
                    binding.teksTanggalTerpilih.text = SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(date)
                    binding.teksTanggalTerpilih.setTextColor(android.graphics.Color.parseColor("#172443"))
                }
                item.waktu?.take(5)?.let {
                    binding.teksWaktuTerpilih.text = it
                    binding.teksWaktuTerpilih.setTextColor(android.graphics.Color.parseColor("#172443"))
                }
                kategoriAktif = item.kategori ?: "Akademik"
                binding.teksKategoriTerpilih.text = kategoriAktif
                prioritasAktif = item.prioritas
                aturPrioritas(prioritasAktif)
                statusAktif = item.status
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(this@AktivitasFormTambahKegiatan, "Kegiatan gagal dimuat.", Toast.LENGTH_LONG).show()
                finish()
            } finally {
                binding.tombolSimpanKegiatan.isEnabled = true
            }
        }
    }

    private fun simpanKegiatan() {
        val title = binding.etJudulKegiatan.text.toString().trim()
        val displayDate = binding.teksTanggalTerpilih.text.toString()
        if (title.isEmpty()) {
            binding.etJudulKegiatan.error = "Judul kegiatan harus diisi"
            binding.etJudulKegiatan.requestFocus()
            return
        }
        if (displayDate == "Pilih tanggal") {
            Toast.makeText(this, "Tanggal deadline harus dipilih", Toast.LENGTH_SHORT).show()
            return
        }
        val parsedDate = runCatching { SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).apply { isLenient = false }.parse(displayDate) }.getOrNull()
        if (parsedDate == null) {
            Toast.makeText(this, "Tanggal tidak valid.", Toast.LENGTH_SHORT).show()
            return
        }
        val isoDate = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(parsedDate)
        val displayedTime = binding.teksWaktuTerpilih.text.toString()
        val request = KegiatanRequest(
            judul = title,
            deskripsi = binding.etDeskripsiKegiatan.text.toString().trim(),
            tanggal = isoDate,
            waktu = displayedTime.takeIf { it != "Pilih waktu" },
            kategori = kategoriAktif,
            prioritas = prioritasAktif,
            status = statusAktif
        )
        binding.tombolSimpanKegiatan.isEnabled = false
        binding.tombolSimpanKegiatan.text = "Menyimpan..."
        activityScope.launch {
            try {
                val id = kegiatanId
                if (id == null) repository.createKegiatan(request) else repository.updateKegiatan(id, request)
                Toast.makeText(this@AktivitasFormTambahKegiatan, "Kegiatan tersimpan.", Toast.LENGTH_SHORT).show()
                finish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiHttpFailure) {
                Toast.makeText(this@AktivitasFormTambahKegiatan, "Simpan kegiatan gagal (HTTP ${e.statusCode}).", Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                Toast.makeText(this@AktivitasFormTambahKegiatan, "Kegiatan gagal disimpan. Periksa koneksi.", Toast.LENGTH_LONG).show()
            } finally {
                if (!isFinishing) {
                    binding.tombolSimpanKegiatan.isEnabled = true
                    binding.tombolSimpanKegiatan.text = "Simpan Kegiatan"
                }
            }
        }
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }
}
