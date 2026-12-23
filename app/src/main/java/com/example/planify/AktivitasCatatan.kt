package com.example.planify

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.planify.data.ApiHttpFailure
import com.example.planify.data.ApiInvalidResponse
import com.example.planify.data.PlanifyRepository
import com.example.planify.databinding.AktivitasCatatanBinding
import com.example.planify.inti.jaringan.CatatanDto
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

class AktivitasCatatan : AppCompatActivity() {
    private lateinit var binding: AktivitasCatatanBinding
    private lateinit var adaptorCatatan: AdaptorCatatan
    private lateinit var repository: PlanifyRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var daftarCatatan = emptyList<ModelCatatan>()
    private var hanyaTerbaru = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasCatatanBinding.inflate(layoutInflater)
        setContentView(binding.root)
        repository = PlanifyRepository(SessionManager(this))

        ViewCompat.setOnApplyWindowInsetsListener(binding.mainCatatan) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        aturRecyclerView()
        aturPencarianDanFilter()
        aturNavigasi()
        binding.tombolTambahCatatan.setOnClickListener {
            startActivity(Intent(this, AktivitasFormTambahCatatan::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        muatCatatan()
    }

    private fun aturRecyclerView() {
        adaptorCatatan = AdaptorCatatan(
            emptyList(),
            ketikaItemDitekan = { bukaForm(it) },
            ketikaItemDitekanLama = { konfirmasiHapus(it) }
        )
        binding.recyclerViewCatatan.layoutManager = LinearLayoutManager(this)
        binding.recyclerViewCatatan.adapter = adaptorCatatan
    }

    private fun aturPencarianDanFilter() {
        binding.filterSemua.setOnClickListener {
            hanyaTerbaru = false
            aturTombolFilter()
            terapkanFilter()
        }
        binding.filterTerkini.setOnClickListener {
            hanyaTerbaru = true
            aturTombolFilter()
            terapkanFilter()
        }
        binding.etCariCatatan.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = terapkanFilter()
            override fun afterTextChanged(s: Editable?) = Unit
        })
        aturTombolFilter()
    }

    private fun aturTombolFilter() {
        binding.filterSemua.setBackgroundResource(if (hanyaTerbaru) R.drawable.latar_filter_tidak_aktif else R.drawable.latar_filter_aktif)
        binding.filterTerkini.setBackgroundResource(if (hanyaTerbaru) R.drawable.latar_filter_aktif else R.drawable.latar_filter_tidak_aktif)
        binding.filterSemua.setTextColor(if (hanyaTerbaru) android.graphics.Color.parseColor("#182B49") else android.graphics.Color.WHITE)
        binding.filterTerkini.setTextColor(if (hanyaTerbaru) android.graphics.Color.WHITE else android.graphics.Color.parseColor("#182B49"))
    }

    private fun muatCatatan() {
        binding.tombolTambahCatatan.isEnabled = false
        activityScope.launch {
            try {
                daftarCatatan = repository.getCatatan().map(::keModel)
                terapkanFilter()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiHttpFailure) {
                tampilkanError("Catatan gagal dimuat (HTTP ${e.statusCode}).")
            } catch (_: Exception) {
                tampilkanError("Catatan tidak dapat dimuat. Periksa koneksi dan sesi akun.")
            } finally {
                binding.tombolTambahCatatan.isEnabled = true
            }
        }
    }

    private fun keModel(dto: CatatanDto) = ModelCatatan(
        idCatatan = dto.id.toString(),
        judulCatatan = dto.judul,
        isiCatatan = dto.isi.orEmpty(),
        tanggalDibuat = dto.createdAt?.take(10).orEmpty(),
        tanggalDiperbarui = dto.updatedAt?.take(10).orEmpty(),
        kategori = dto.kategori.orEmpty(),
        warna = dto.warna.orEmpty(),
        penting = dto.penting != 0
    )

    private fun terapkanFilter() {
        val query = binding.etCariCatatan.text?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val sumber = if (hanyaTerbaru) daftarCatatan.sortedByDescending { it.tanggalDiperbarui } else daftarCatatan
        val hasil = sumber.filter {
            it.judulCatatan.lowercase(Locale.ROOT).contains(query) ||
                it.isiCatatan.lowercase(Locale.ROOT).contains(query)
        }
        adaptorCatatan.perbaruiData(hasil)
        binding.tataLetakKosongCatatan.visibility = if (hasil.isEmpty()) View.VISIBLE else View.GONE
        binding.recyclerViewCatatan.visibility = if (hasil.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun bukaForm(catatan: ModelCatatan) {
        startActivity(Intent(this, AktivitasFormTambahCatatan::class.java).putExtra("catatan_id", catatan.idCatatan.toLong()))
    }

    private fun konfirmasiHapus(catatan: ModelCatatan) {
        AlertDialog.Builder(this)
            .setTitle("Hapus catatan?")
            .setMessage("Catatan ini akan dihapus dari akun Anda.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus") { _, _ -> hapusCatatan(catatan) }
            .show()
    }

    private fun hapusCatatan(catatan: ModelCatatan) {
        activityScope.launch {
            try {
                repository.deleteCatatan(catatan.idCatatan.toLong())
                Toast.makeText(this@AktivitasCatatan, "Catatan dihapus.", Toast.LENGTH_SHORT).show()
                muatCatatan()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiHttpFailure) {
                tampilkanError("Catatan gagal dihapus (HTTP ${e.statusCode}).")
            } catch (_: Exception) {
                tampilkanError("Catatan gagal dihapus. Periksa koneksi.")
            }
        }
    }

    private fun aturNavigasi() {
        binding.menuBerandaCatatan.setOnClickListener { buka(AktivitasUtama::class.java) }
        binding.menuJadwalCatatan.setOnClickListener { buka(AktivitasJadwal::class.java) }
        binding.menuCatatanCatatan.setOnClickListener {}
        binding.menuKegiatanCatatan.setOnClickListener { buka(AktivitasKegiatan::class.java) }
        binding.menuKalenderCatatan.setOnClickListener { buka(AktivitasKalender::class.java) }
    }

    private fun buka(activity: Class<*>) {
        startActivity(Intent(this, activity).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        overridePendingTransition(0, 0)
        finish()
        overridePendingTransition(0, 0)
    }

    private fun tampilkanError(pesan: String) {
        Toast.makeText(this, pesan, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }
}
