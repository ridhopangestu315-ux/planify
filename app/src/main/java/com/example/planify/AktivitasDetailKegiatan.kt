package com.example.planify

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.data.ApiHttpFailure
import com.example.planify.data.PlanifyRepository
import com.example.planify.databinding.AktivitasDetailKegiatanBinding
import com.example.planify.inti.jaringan.KegiatanLampiranDto
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

class AktivitasDetailKegiatan : AppCompatActivity() {
    private lateinit var binding: AktivitasDetailKegiatanBinding
    private lateinit var repository: PlanifyRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var kegiatanId: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.hasExtra("version") &&
            !com.example.planify.inti.notifikasi.ReminderScheduler.valid(this, intent)) return finish()
        enableEdgeToEdge()
        binding = AktivitasDetailKegiatanBinding.inflate(layoutInflater)
        setContentView(binding.root)
        repository = PlanifyRepository(SessionManager(this))
        kegiatanId = intent.getLongExtra("kegiatan_id", -1L)
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainDetailKegiatan) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        binding.tombolKembaliDetailKegiatan.setOnClickListener { finish() }
        binding.tombolEditDetailKegiatan.setOnClickListener {
            startActivity(Intent(this, AktivitasFormTambahKegiatan::class.java).putExtra("kegiatan_id", kegiatanId))
        }
        binding.tombolHapusDetailKegiatan.setOnClickListener { konfirmasiHapus() }
    }

    override fun onResume() {
        super.onResume()
        muatDetail()
    }

    private fun muatDetail() {
        if (kegiatanId < 1L) {
            finish()
            return
        }
        activityScope.launch {
            try {
                val item = repository.getKegiatan(kegiatanId)
                binding.teksStatusDetailKegiatan.setOnClickListener {
                    val status = if (item.status == "Pending") "Selesai" else "Pending"
                    androidx.appcompat.app.AlertDialog.Builder(this@AktivitasDetailKegiatan)
                        .setMessage("Ubah status menjadi $status?")
                        .setNegativeButton("Batal", null)
                        .setPositiveButton("Ubah") { _, _ ->
                            activityScope.launch {
                                try {
                                    repository.updateKegiatanStatus(kegiatanId, status)
                                    muatDetail()
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    Toast.makeText(this@AktivitasDetailKegiatan, "Status gagal diubah.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }.show()
                }
                val attachments = repository.getLampiranKegiatan(kegiatanId)
                binding.teksNamaDetailKegiatan.text = item.judul
                binding.teksDeskripsiDetailKegiatan.text = item.deskripsi?.takeIf(String::isNotBlank) ?: "Tanpa deskripsi"
                val rawDate = item.tanggal?.takeIf(String::isNotBlank)
                val date = rawDate?.let { value ->
                    runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(value) }.getOrNull()
                }
                binding.teksTanggalDetailKegiatan.text = "Deadline: " + (date?.let { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).format(it) } ?: rawDate ?: "Tanpa Deadline")
                binding.teksWaktuDetailKegiatan.text = item.waktu?.take(5)?.let { "Waktu: $it" } ?: "Waktu: Tidak ditentukan"
                binding.teksPrioritasDetailKegiatan.text = "Prioritas: ${item.prioritas}"
                binding.teksKategoriDetailKegiatan.text = "Kategori: ${item.kategori ?: "Tanpa kategori"}"
                binding.teksStatusDetailKegiatan.text = "Status: ${item.status}"
                renderLampiran(attachments)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiHttpFailure) {
                Toast.makeText(this@AktivitasDetailKegiatan, "Detail gagal dimuat (HTTP ${e.statusCode}).", Toast.LENGTH_LONG).show()
                finish()
            } catch (_: Exception) {
                Toast.makeText(this@AktivitasDetailKegiatan, "Detail kegiatan gagal dimuat.", Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    private fun renderLampiran(items: List<KegiatanLampiranDto>) {
        binding.containerLampiranDetailKegiatan.removeAllViews()
        if (items.isEmpty()) {
            binding.containerLampiranDetailKegiatan.addView(TextView(this).apply {
                text = "Tidak ada lampiran"
                setTextColor(android.graphics.Color.parseColor("#71819A"))
            })
            return
        }
        items.forEach { item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(6), 0, dp(6))
            }
            val text = TextView(this).apply {
                this.text = "${item.namaFile}  •  ${android.text.format.Formatter.formatFileSize(this@AktivitasDetailKegiatan, item.ukuranFile)}"
                setTextColor(android.graphics.Color.parseColor("#172443"))
                textSize = 14f
                maxLines = 2
            }
            row.addView(text, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(ImageButton(this).apply {
                setImageResource(android.R.drawable.ic_menu_view)
                contentDescription = "Lihat lampiran"
                background = getDrawable(R.drawable.latar_kotak_ikon_biru)
                setOnClickListener { bukaLampiran(item) }
            })
            binding.containerLampiranDetailKegiatan.addView(row)
        }
    }

    private fun bukaLampiran(item: KegiatanLampiranDto) {
        activityScope.launch {
            var stage = "download"
            try {
                val bytes = repository.downloadLampiranKegiatan(kegiatanId, item.id)
                if (bytes.isEmpty()) {
                    Log.e(TAG_LAMPIRAN, "Download lampiran ${item.id} menghasilkan body kosong.")
                    Toast.makeText(this@AktivitasDetailKegiatan, "File lampiran kosong atau tidak tersedia.", Toast.LENGTH_LONG).show()
                    return@launch
                }

                stage = "cache"
                val file = withContext(Dispatchers.IO) {
                    val folder = File(cacheDir, "kegiatan").apply {
                        if (!exists() && !mkdirs()) throw java.io.IOException("Cache folder tidak dapat dibuat.")
                    }
                    val safeName = item.namaFile
                        .replace(Regex("[^A-Za-z0-9._-]"), "_")
                        .ifBlank { "lampiran_${item.id}" }
                    File(folder, "${item.id}_$safeName").apply {
                        outputStream().use { it.write(bytes) }
                    }
                }
                if (!file.isFile || file.length() <= 0L) {
                    throw java.io.IOException("File cache kosong setelah ditulis.")
                }
                if (item.ukuranFile > 0L && file.length() != item.ukuranFile) {
                    Log.w(TAG_LAMPIRAN, "Ukuran lampiran ${item.id} berbeda: metadata=${item.ukuranFile}, download=${file.length()}.")
                }

                stage = "FileProvider"
                val uri = FileProvider.getUriForFile(this@AktivitasDetailKegiatan, "${packageName}.fileprovider", file)
                val mimeType = item.mimeType.takeIf { it.contains('/') && it != "application/octet-stream" }
                    ?: android.webkit.MimeTypeMap.getSingleton()
                        .getMimeTypeFromExtension(file.extension.lowercase(Locale.ROOT))
                    ?: "application/octet-stream"
                val viewIntent = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mimeType)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                viewIntent.clipData = android.content.ClipData.newUri(contentResolver, file.name, uri)

                stage = "open-intent"
                startActivity(viewIntent)
                Log.i(TAG_LAMPIRAN, "Lampiran ${item.id} siap dibuka; bytes=${file.length()}, MIME=$mimeType.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiHttpFailure) {
                Log.e(TAG_LAMPIRAN, "Download lampiran ${item.id} ditolak: HTTP ${e.statusCode}.")
                val message = when (e.statusCode) {
                    401 -> "Sesi berakhir. Silakan masuk kembali."
                    403 -> "Anda tidak memiliki akses ke lampiran ini."
                    404 -> "Lampiran tidak ditemukan di server."
                    else -> "Download lampiran gagal (HTTP ${e.statusCode})."
                }
                Toast.makeText(this@AktivitasDetailKegiatan, message, Toast.LENGTH_LONG).show()
            } catch (e: java.io.IOException) {
                Log.e(TAG_LAMPIRAN, "Lampiran ${item.id} gagal pada tahap $stage.", e)
                Toast.makeText(this@AktivitasDetailKegiatan, "File lampiran gagal diunduh atau disimpan.", Toast.LENGTH_LONG).show()
            } catch (e: android.content.ActivityNotFoundException) {
                Log.e(TAG_LAMPIRAN, "Tidak ada aplikasi untuk membuka lampiran ${item.id}.", e)
                Toast.makeText(this@AktivitasDetailKegiatan, "Tidak ada aplikasi yang dapat membuka file ini.", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Log.e(TAG_LAMPIRAN, "Lampiran ${item.id} gagal pada tahap $stage.", e)
                Toast.makeText(this@AktivitasDetailKegiatan, "Lampiran berhasil diunduh, tetapi tidak dapat dibuka.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun konfirmasiHapus() {
        AlertDialog.Builder(this)
            .setTitle("Hapus kegiatan?")
            .setMessage("Apakah Anda yakin ingin menghapus kegiatan ini?")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus") { _, _ -> hapusKegiatan() }
            .show()
    }

    private fun hapusKegiatan() {
        binding.tombolHapusDetailKegiatan.isEnabled = false
        activityScope.launch {
            try {
                repository.deleteKegiatan(kegiatanId)
                Toast.makeText(this@AktivitasDetailKegiatan, "Kegiatan dihapus.", Toast.LENGTH_SHORT).show()
                finish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiHttpFailure) {
                Toast.makeText(this@AktivitasDetailKegiatan, "Hapus kegiatan gagal (HTTP ${e.statusCode}).", Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                Toast.makeText(this@AktivitasDetailKegiatan, "Kegiatan gagal dihapus.", Toast.LENGTH_LONG).show()
            } finally {
                if (!isFinishing) binding.tombolHapusDetailKegiatan.isEnabled = true
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val TAG_LAMPIRAN = "PlanifyLampiran"
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }
}
