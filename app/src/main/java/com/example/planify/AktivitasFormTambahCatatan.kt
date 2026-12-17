package com.example.planify

import android.os.Bundle
import android.view.View
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.data.ApiHttpFailure
import com.example.planify.data.PlanifyRepository
import com.example.planify.databinding.AktivitasFormTambahCatatanBinding
import com.example.planify.inti.jaringan.CatatanRequest
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AktivitasFormTambahCatatan : AppCompatActivity() {
    private lateinit var binding: AktivitasFormTambahCatatanBinding
    private lateinit var repository: PlanifyRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val warnaPilihan = listOf("#3B82F6", "#8B5CF6", "#22C55E", "#F59E0B", "#EF4444", "#64748B")
    private var kategoriAktif = "Akademik"
    private var indeksWarnaAktif = 0
    private var catatanId: Long? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasFormTambahCatatanBinding.inflate(layoutInflater)
        setContentView(binding.root)
        repository = PlanifyRepository(SessionManager(this))
        catatanId = intent.getLongExtra("catatan_id", -1L).takeIf { it > 0L }

        ViewCompat.setOnApplyWindowInsetsListener(binding.mainFormTambahCatatan) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        binding.tombolKembaliFormCatatan.setOnClickListener { finish() }
        binding.layoutDropdownKategoriCatatan.setOnClickListener { bukaMenuKategori() }

        val colorBoxes = listOf(
            binding.kotakWarna1 to binding.centangWarna1,
            binding.kotakWarna2 to binding.centangWarna2,
            binding.kotakWarna3 to binding.centangWarna3,
            binding.kotakWarna4 to binding.centangWarna4,
            binding.kotakWarna5 to binding.centangWarna5,
            binding.kotakWarna6 to binding.centangWarna6
        )
        colorBoxes.forEachIndexed { index, pair ->
            pair.first.setOnClickListener {
                indeksWarnaAktif = index
                perbaruiTampilanWarna(colorBoxes)
            }
        }
        perbaruiTampilanWarna(colorBoxes)
        binding.tombolSimpanCatatan.setOnClickListener { simpanCatatan() }
        catatanId?.let(::muatCatatan)
    }

    private fun bukaMenuKategori() {
        val popup = PopupMenu(this, binding.layoutDropdownKategoriCatatan)
        listOf("Akademik", "Tugas", "Pribadi", "Lainnya").forEach(popup.menu::add)
        popup.setOnMenuItemClickListener { item ->
            kategoriAktif = item.title.toString()
            binding.teksKategoriCatatanTerpilih.text = kategoriAktif
            binding.teksKategoriCatatanTerpilih.setTextColor(android.graphics.Color.parseColor("#172443"))
            true
        }
        popup.show()
    }

    private fun perbaruiTampilanWarna(daftar: List<Pair<View, View>>) {
        daftar.forEachIndexed { index, pair ->
            val selected = index == indeksWarnaAktif
            pair.first.setBackgroundResource(if (selected) R.drawable.latar_opsi_terpilih else R.drawable.latar_kotak_input)
            pair.second.visibility = if (selected) View.VISIBLE else View.GONE
        }
    }

    private fun muatCatatan(id: Long) {
        binding.tombolSimpanCatatan.isEnabled = false
        activityScope.launch {
            try {
                val note = repository.getCatatan(id)
                binding.etJudulCatatan.setText(note.judul)
                binding.etIsiCatatan.setText(note.isi.orEmpty())
                kategoriAktif = note.kategori ?: "Akademik"
                binding.teksKategoriCatatanTerpilih.text = kategoriAktif
                indeksWarnaAktif = warnaPilihan.indexOf(note.warna).coerceAtLeast(0)
                binding.switchCatatanPenting.isChecked = note.penting != 0
                val boxes = listOf(
                    binding.kotakWarna1 to binding.centangWarna1,
                    binding.kotakWarna2 to binding.centangWarna2,
                    binding.kotakWarna3 to binding.centangWarna3,
                    binding.kotakWarna4 to binding.centangWarna4,
                    binding.kotakWarna5 to binding.centangWarna5,
                    binding.kotakWarna6 to binding.centangWarna6
                )
                perbaruiTampilanWarna(boxes)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(this@AktivitasFormTambahCatatan, "Catatan gagal dimuat.", Toast.LENGTH_LONG).show()
                finish()
            } finally {
                binding.tombolSimpanCatatan.isEnabled = true
            }
        }
    }

    private fun simpanCatatan() {
        val title = binding.etJudulCatatan.text.toString().trim()
        if (title.isEmpty()) {
            binding.etJudulCatatan.error = "Judul catatan harus diisi"
            binding.etJudulCatatan.requestFocus()
            return
        }
        val request = CatatanRequest(
            judul = title,
            isi = binding.etIsiCatatan.text.toString().trim(),
            kategori = kategoriAktif,
            warna = warnaPilihan[indeksWarnaAktif],
            penting = binding.switchCatatanPenting.isChecked
        )
        binding.tombolSimpanCatatan.isEnabled = false
        binding.tombolSimpanCatatan.text = "Menyimpan..."
        activityScope.launch {
            try {
                val id = catatanId
                if (id == null) repository.createCatatan(request) else repository.updateCatatan(id, request)
                Toast.makeText(this@AktivitasFormTambahCatatan, "Catatan tersimpan.", Toast.LENGTH_SHORT).show()
                finish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiHttpFailure) {
                Toast.makeText(this@AktivitasFormTambahCatatan, "Simpan catatan gagal (HTTP ${e.statusCode}).", Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                Toast.makeText(this@AktivitasFormTambahCatatan, "Catatan gagal disimpan. Periksa koneksi.", Toast.LENGTH_LONG).show()
            } finally {
                if (!isFinishing) {
                    binding.tombolSimpanCatatan.isEnabled = true
                    binding.tombolSimpanCatatan.text = "Simpan Catatan"
                }
            }
        }
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }
}
