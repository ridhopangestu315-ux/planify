package com.example.planify

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.planify.data.ApiHttpFailure
import com.example.planify.data.PlanifyRepository
import com.example.planify.databinding.AktivitasFormTambahKegiatanBinding
import com.example.planify.inti.jaringan.KegiatanLampiranDto
import com.example.planify.inti.jaringan.KegiatanRequest
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class AktivitasFormTambahKegiatan : AppCompatActivity() {
    private data class PendingAttachment(
        val uri: Uri,
        val name: String,
        val size: Long,
        val mimeType: String,
        val temporaryCameraFile: File? = null
    )

    private lateinit var binding: AktivitasFormTambahKegiatanBinding
    private lateinit var repository: PlanifyRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val existingAttachments = mutableListOf<KegiatanLampiranDto>()
    private val pendingUploads = mutableListOf<PendingAttachment>()
    private val pendingDeletes = linkedSetOf<Long>()
    private var prioritasAktif = "Sedang"
    private var kategoriAktif = "Akademik"
    private var statusAktif = "Pending"
    private var kegiatanId: Long? = null
    private var cameraCaptureFile: File? = null

    private val launcherLampiran = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach(::tambahLampiranLokal)
    }

    private val permissionKameraLampiran = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) bukaKameraDenganIzin()
        else Toast.makeText(this, "Izin kamera ditolak. Lampiran tetap dapat dipilih melalui File Manager.", Toast.LENGTH_LONG).show()
    }

    private val launcherKamera = registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val file = cameraCaptureFile ?: return@registerForActivityResult
        cameraCaptureFile = null
        if (!saved) {
            file.delete()
            return@registerForActivityResult
        }
        val size = file.length()
        if (size !in 1..MAX_ATTACHMENT_BYTES) {
            file.delete()
            Toast.makeText(this, "Foto kosong atau ukuran file melebihi 10 MB.", Toast.LENGTH_LONG).show()
            return@registerForActivityResult
        }
        pendingUploads += PendingAttachment(
            uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file),
            name = file.name,
            size = size,
            mimeType = "image/jpeg",
            temporaryCameraFile = file
        )
        renderLampiran()
    }

    private var menit = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasFormTambahKegiatanBinding.inflate(layoutInflater)
        setContentView(binding.root)
        menit = com.example.planify.inti.notifikasi.ReminderScheduler.minutes(this, false)
        binding.pilihMenit.bindMinutes(menit) { menit = it }

        cameraCaptureFile = savedInstanceState?.getString(STATE_CAMERA_CAPTURE_FILE)
            ?.let(::File)
            ?.takeIf(File::exists)
        repository = PlanifyRepository(SessionManager(this))
        kegiatanId = intent.getLongExtra("kegiatan_id", -1L).takeIf { it > 0L }
        intent.getStringExtra("tanggal")?.let { isoDate ->
            runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(isoDate) }.getOrNull()?.let { date ->
                binding.teksTanggalTerpilih.text = SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(date)
                binding.teksTanggalTerpilih.setTextColor(android.graphics.Color.parseColor("#172443"))
            }
        }
        binding.teksJudulFormKegiatan.text = if (kegiatanId == null) "Tambah Kegiatan" else "Edit Kegiatan"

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
        binding.tombolTambahLampiran.setOnClickListener { tampilkanPilihanLampiran() }
        binding.tombolSimpanKegiatan.setOnClickListener { simpanKegiatan() }
        renderLampiran()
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

    private fun tampilkanPilihanLampiran() {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Tambah Lampiran")
            .setItems(arrayOf("File Manager", "Kamera")) { _, which ->
                if (which == 0) bukaFileManager() else bukaKamera()
            }
            .show()
    }

    private fun bukaFileManager() {
        launcherLampiran.launch(arrayOf(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "image/jpeg",
            "image/png"
        ))
    }

    private fun bukaKamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            bukaKameraDenganIzin()
        } else {
            permissionKameraLampiran.launch(Manifest.permission.CAMERA)
        }
    }

    private fun bukaKameraDenganIzin() {
        try {
            val directory = File(cacheDir, "kegiatan").apply { mkdirs() }
            val file = File(directory, "foto_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            cameraCaptureFile = file
            launcherKamera.launch(uri)
        } catch (_: Exception) {
            cameraCaptureFile?.delete()
            cameraCaptureFile = null
            Toast.makeText(this, "Kamera tidak dapat dibuka.", Toast.LENGTH_LONG).show()
        }
    }

    private fun muatKegiatan(id: Long) {
        binding.tombolSimpanKegiatan.isEnabled = false
        activityScope.launch {
            try {
                val item = repository.getKegiatan(id)
                menit = item.pengingatMenit ?: menit
                binding.pilihMenit.bindMinutes(menit) { menit = it }
                binding.etJudulKegiatan.setText(item.judul)
                binding.etDeskripsiKegiatan.setText(item.deskripsi.orEmpty())
                val date = item.tanggal?.let { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(it) }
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
                binding.switchIngatkanSaya.isChecked = item.pengingatAktif != 0
                existingAttachments.clear()
                existingAttachments.addAll(repository.getLampiranKegiatan(id))
                renderLampiran()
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

    private fun tambahLampiranLokal(uri: Uri) {
        val name = queryNamaFile(uri) ?: "Lampiran"
        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension !in ALLOWED_EXTENSIONS) {
            Toast.makeText(this, "Jenis file tidak didukung.", Toast.LENGTH_SHORT).show()
            return
        }
        val size = queryUkuranFile(uri)
        if (size > MAX_ATTACHMENT_BYTES) {
            Toast.makeText(this, "Ukuran file maksimal 10 MB.", Toast.LENGTH_SHORT).show()
            return
        }
        if (pendingUploads.any { it.uri == uri }) return
        runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        pendingUploads += PendingAttachment(uri, name, size, contentResolver.getType(uri) ?: mimeForExtension(extension))
        renderLampiran()
    }

    private fun queryNamaFile(uri: Uri): String? = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }

    private fun queryUkuranFile(uri: Uri): Long = contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
    } ?: 0L

    private fun renderLampiran() {
        val container = binding.containerLampiranKegiatan
        container.removeAllViews()
        existingAttachments.filterNot { it.id in pendingDeletes }.forEach { attachment ->
            container.addView(barisLampiran(attachment.namaFile, attachment.ukuranFile, {
                bukaLampiranRemote(attachment)
            }, {
                pendingDeletes += attachment.id
                renderLampiran()
            }))
        }
        pendingUploads.forEach { attachment ->
            container.addView(barisLampiran(attachment.name, attachment.size, {
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(attachment.uri, attachment.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }.onFailure { Toast.makeText(this, "Tidak ada aplikasi untuk membuka file ini.", Toast.LENGTH_LONG).show() }
            }, {
                pendingUploads.remove(attachment)
                attachment.temporaryCameraFile?.delete()
                renderLampiran()
            }))
        }
        container.visibility = if (container.childCount == 0) View.GONE else View.VISIBLE
    }

    private fun barisLampiran(name: String, size: Long, open: () -> Unit, remove: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val nameView = TextView(this).apply {
            text = name
            setTextColor(android.graphics.Color.parseColor("#172443"))
            textSize = 14f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val sizeView = TextView(this).apply {
            text = if (size > 0) android.text.format.Formatter.formatFileSize(this@AktivitasFormTambahKegiatan, size) else "Ukuran diperiksa saat unggah"
            setTextColor(android.graphics.Color.parseColor("#71819A"))
            textSize = 12f
        }
        info.addView(nameView)
        info.addView(sizeView)
        val extensionLabel = TextView(this).apply {
            text = name.substringAfterLast('.', "FILE").uppercase(Locale.ROOT)
            setTextColor(android.graphics.Color.WHITE)
            textSize = 9f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            maxLines = 1
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(when (text.toString()) {
                    "PDF" -> android.graphics.Color.parseColor("#E24A4A")
                    "JPG", "JPEG", "PNG" -> android.graphics.Color.parseColor("#3478D4")
                    else -> android.graphics.Color.parseColor("#4C6F9D")
                })
                cornerRadius = dp(6).toFloat()
            }
        }
        row.addView(extensionLabel, LinearLayout.LayoutParams(dp(42), dp(40)).apply { marginEnd = dp(10) })
        row.addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(aksiLampiran(android.R.drawable.ic_menu_view, "Lihat lampiran", open))
        row.addView(aksiLampiran(android.R.drawable.ic_menu_delete, "Hapus lampiran", remove))
        return row
    }

    private fun aksiLampiran(icon: Int, description: String, action: () -> Unit): ImageButton =
        ImageButton(this).apply {
            setImageResource(icon)
            contentDescription = description
            background = getDrawable(R.drawable.latar_kotak_ikon_biru)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { action() }
        }

    private fun bukaLampiranRemote(attachment: KegiatanLampiranDto) {
        val id = kegiatanId ?: return
        activityScope.launch {
            try {
                val bytes = repository.downloadLampiranKegiatan(id, attachment.id)
                val file = withContext(Dispatchers.IO) {
                    val folder = File(cacheDir, "kegiatan").apply { mkdirs() }
                    val safeName = attachment.namaFile.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    File(folder, "${attachment.id}_$safeName").apply { writeBytes(bytes) }
                }
                val uri = FileProvider.getUriForFile(this@AktivitasFormTambahKegiatan, "${packageName}.fileprovider", file)
                startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, attachment.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            } catch (_: Exception) {
                Toast.makeText(this@AktivitasFormTambahKegiatan, "Lampiran tidak dapat dibuka.", Toast.LENGTH_LONG).show()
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
        if (binding.switchIngatkanSaya.isChecked && !displayedTime.matches(Regex("[0-9]{2}:[0-9]{2}"))) {
            Toast.makeText(this, "Pilih jam kegiatan untuk mengaktifkan pengingat.", Toast.LENGTH_LONG).show()
            return
        }
        val request = KegiatanRequest(
            pengingatMenit = menit,
            judul = title,
            deskripsi = binding.etDeskripsiKegiatan.text.toString().trim(),
            tanggal = isoDate,
            waktu = displayedTime.takeIf { it != "Pilih waktu" },
            kategori = kategoriAktif,
            prioritas = prioritasAktif,
            status = statusAktif,
            pengingatAktif = binding.switchIngatkanSaya.isChecked
        )
        binding.tombolSimpanKegiatan.isEnabled = false
        binding.tombolSimpanKegiatan.text = "Menyimpan..."
        activityScope.launch {
            try {
                val saved = kegiatanId?.let { repository.updateKegiatan(it, request) } ?: repository.createKegiatan(request)
                kegiatanId = saved.id
                uploadLampiranTertunda(saved.id)
                for (attachmentId in pendingDeletes.toList()) {
                    repository.deleteLampiranKegiatan(saved.id, attachmentId)
                    pendingDeletes.remove(attachmentId)
                }
                Toast.makeText(this@AktivitasFormTambahKegiatan, "Kegiatan tersimpan.", Toast.LENGTH_SHORT).show()
                finish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiHttpFailure) {
                Toast.makeText(this@AktivitasFormTambahKegiatan, "Simpan kegiatan gagal (HTTP ${e.statusCode}).", Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                Toast.makeText(this@AktivitasFormTambahKegiatan, "Kegiatan tersimpan sebagian atau gagal. Periksa lampiran dan koneksi.", Toast.LENGTH_LONG).show()
            } finally {
                if (!isFinishing) {
                    binding.tombolSimpanKegiatan.isEnabled = true
                    binding.tombolSimpanKegiatan.text = "Simpan Kegiatan"
                }
            }
        }
    }

    private suspend fun uploadLampiranTertunda(id: Long) {
        for (attachment in pendingUploads.toList()) {
            val tempFile = withContext(Dispatchers.IO) { salinLampiranKeCache(attachment) }
            try {
                val body = tempFile.asRequestBody(attachment.mimeType.toMediaTypeOrNull())
                val part = MultipartBody.Part.createFormData("file", attachment.name, body)
                repository.uploadLampiranKegiatan(id, part)
                pendingUploads.remove(attachment)
                attachment.temporaryCameraFile?.delete()
                renderLampiran()
            } finally {
                tempFile.delete()
            }
        }
    }

    private fun salinLampiranKeCache(attachment: PendingAttachment): File {
        val file = File(cacheDir, "upload_${System.nanoTime()}_${attachment.name.replace(Regex("[^A-Za-z0-9._-]"), "_")}")
        try {
            val input = contentResolver.openInputStream(attachment.uri) ?: error("File tidak tersedia.")
            input.use { source ->
                FileOutputStream(file).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var copied = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        copied += count
                        require(copied <= MAX_ATTACHMENT_BYTES) { "Ukuran file maksimal 10 MB." }
                        output.write(buffer, 0, count)
                    }
                    require(copied > 0) { "File kosong." }
                }
            }
            return file
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    private fun mimeForExtension(extension: String): String = when (extension) {
        "pdf" -> "application/pdf"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "jpg", "jpeg" -> "image/jpeg"
        else -> "image/png"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        if (isFinishing) {
            cameraCaptureFile?.delete()
            pendingUploads.forEach { it.temporaryCameraFile?.delete() }
        }
        activityScope.cancel()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        cameraCaptureFile?.let { outState.putString(STATE_CAMERA_CAPTURE_FILE, it.absolutePath) }
        super.onSaveInstanceState(outState)
    }

    companion object {
        private const val STATE_CAMERA_CAPTURE_FILE = "camera_capture_file"
        private const val MAX_ATTACHMENT_BYTES = 10L * 1024L * 1024L
        private val ALLOWED_EXTENSIONS = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "jpg", "jpeg", "png")
    }
}
