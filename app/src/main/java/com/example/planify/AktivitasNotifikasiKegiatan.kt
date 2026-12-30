package com.example.planify

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.data.PlanifyRepository
import com.example.planify.databinding.AktivitasNotifikasiKegiatanBinding
import com.example.planify.inti.notifikasi.ActivityToneSettings
import com.example.planify.inti.notifikasi.ReminderScheduler
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class AktivitasNotifikasiKegiatan : AppCompatActivity() {
    private lateinit var binding: AktivitasNotifikasiKegiatanBinding
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var savedSettings: ActivityToneSettings.Settings? = null
    private var customSelected = false
    private var draftCustomUri: Uri? = null
    private var draftCustomName: String? = null
    private var draftCustomSize = 0L
    private var newlyPersistedUri: Uri? = null
    private var stagedPrivateCopy: File? = null
    private var player: MediaPlayer? = null
    private var playerPrepared = false
    private var isSaving = false

    private val mp3Picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) handlePickedMp3(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasNotifikasiKegiatanBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.mainNotifikasiKegiatan) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        restoreSavedSettings()
        binding.tombolKembaliNotifikasiKegiatan.setOnClickListener { finish() }
        binding.cardDefaultNotif.setOnClickListener { selectCustom(false) }
        binding.radioDefaultNotif.setOnClickListener { selectCustom(false) }
        binding.cardCustomNotif.setOnClickListener { selectCustom(true) }
        binding.radioCustomNotif.setOnClickListener { selectCustom(true) }
        binding.tombolUploadMp3.setOnClickListener {
            if (binding.switchNotifikasi.isChecked) mp3Picker.launch(arrayOf("audio/mpeg"))
        }
        binding.tombolPreviewMp3.setOnClickListener { togglePreview() }
        binding.switchNotifikasi.setOnCheckedChangeListener { _, _ -> updateEnabledState() }
        binding.tombolSimpanPengingat.setOnClickListener { saveSettings() }
    }

    private fun restoreSavedSettings() {
        val settings = ActivityToneSettings.load(this)
        savedSettings = settings
        customSelected = settings.customSelected
        binding.switchNotifikasi.isChecked = settings.enabled
        binding.switchGetar.isChecked = settings.vibrate
        if (settings.customSelected) {
            draftCustomUri = settings.customUri
            draftCustomName = settings.customName
            draftCustomSize = settings.customUri?.let(::querySize) ?: 0L
            if (settings.customUri != null && ActivityToneSettings.isReadable(this, settings.customUri)) {
                binding.teksNamaFileMp3.text = settings.customName ?: "File MP3 tersimpan"
                binding.teksUkuranFileMp3.text = if (draftCustomSize > 0L) formatSize(draftCustomSize) else "File siap dipakai"
                binding.tombolPreviewMp3.isEnabled = true
            } else {
                binding.teksNamaFileMp3.text = "File tersimpan tidak dapat dibaca"
                binding.teksUkuranFileMp3.text = "Pilih ulang file MP3"
                binding.tombolPreviewMp3.isEnabled = false
            }
        } else {
            binding.teksNamaFileMp3.text = "Belum ada file dipilih"
            binding.teksUkuranFileMp3.text = ""
            binding.tombolPreviewMp3.isEnabled = false
        }
        updateToneCards()
        updateEnabledState()
    }

    private fun selectCustom(custom: Boolean) {
        if (!binding.switchNotifikasi.isChecked) return
        customSelected = custom
        updateToneCards()
        updateEnabledState()
    }

    private fun updateToneCards() {
        binding.radioDefaultNotif.isChecked = !customSelected
        binding.radioCustomNotif.isChecked = customSelected
        binding.cardDefaultNotif.setCardBackgroundColor(
            getColor(if (customSelected) android.R.color.white else R.color.dashboard_selected)
        )
        binding.cardCustomNotif.setCardBackgroundColor(
            getColor(if (customSelected) R.color.dashboard_selected else android.R.color.white)
        )
        binding.cardPilihFileMp3.visibility = if (customSelected) android.view.View.VISIBLE else android.view.View.GONE
    }

    private fun updateEnabledState() {
        val enabled = binding.switchNotifikasi.isChecked
        binding.cardDefaultNotif.isEnabled = enabled
        binding.cardCustomNotif.isEnabled = enabled
        binding.radioDefaultNotif.isEnabled = enabled
        binding.radioCustomNotif.isEnabled = enabled
        binding.cardPilihFileMp3.isEnabled = enabled
        binding.tombolUploadMp3.isEnabled = enabled && customSelected
        binding.tombolPreviewMp3.isEnabled = enabled && customSelected && draftCustomUri != null
        binding.switchGetar.isEnabled = enabled
        val alpha = if (enabled) 1f else 0.5f
        binding.cardDefaultNotif.alpha = alpha
        binding.cardCustomNotif.alpha = alpha
        binding.cardPilihFileMp3.alpha = alpha
    }

    private fun handlePickedMp3(uri: Uri) {
        activityScope.launch {
            try {
                val details = withContext(Dispatchers.IO) {
                    val name = queryDisplayName(uri) ?: "audio.mp3"
                    val size = querySize(uri)
                    require(name.lowercase(Locale.ROOT).endsWith(".mp3")) { "Pilih file dengan ekstensi .mp3." }
                    val mime = contentResolver.getType(uri)?.lowercase(Locale.ROOT)
                    require(mime == null || mime == "audio/mpeg" || mime == "audio/mp3" || mime == "application/octet-stream") {
                        "File yang dipilih bukan audio MP3."
                    }
                    require(hasMp3Signature(uri)) { "Isi file tidak dikenali sebagai MP3." }
                    name to size
                }
                discardUncommittedDraft()
                stopPreview()
                var sourcePermissionPersisted = false
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    sourcePermissionPersisted = true
                } catch (_: SecurityException) {
                    // Some document providers grant only temporary access; the internal copy below remains usable.
                } catch (_: IllegalArgumentException) {
                    // The selected provider did not offer persistable access; the internal copy below remains usable.
                }
                val copy = withContext(Dispatchers.IO) {
                    ActivityToneSettings.copyToPrivateStorage(this@AktivitasNotifikasiKegiatan, uri, details.first)
                }
                if (sourcePermissionPersisted) {
                    runCatching { contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                }
                val acceptedUri = copy.uri
                val copiedFile = copy.file
                draftCustomUri = acceptedUri
                draftCustomName = details.first
                draftCustomSize = details.second
                stagedPrivateCopy = copiedFile
                customSelected = true
                binding.teksNamaFileMp3.text = details.first
                binding.teksUkuranFileMp3.text = if (details.second > 0L) formatSize(details.second) else "MP3 siap dipakai"
                binding.tombolPreviewMp3.isEnabled = binding.switchNotifikasi.isChecked
                updateToneCards()
                updateEnabledState()
            } catch (error: Exception) {
                Toast.makeText(this@AktivitasNotifikasiKegiatan, error.message ?: "File MP3 tidak dapat dibaca.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun hasMp3Signature(uri: Uri): Boolean {
        val bytes = contentResolver.openInputStream(uri)?.use { input ->
            val signature = ByteArray(3)
            val count = input.read(signature)
            if (count >= 3) signature else signature.copyOf(count.coerceAtLeast(0))
        } ?: return false
        val hasId3 = bytes.size == 3 && bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()
        val hasFrameSync = bytes.size >= 2 &&
            bytes[0].toInt() and 0xFF == 0xFF &&
            bytes[1].toInt() and 0xE0 == 0xE0
        return hasId3 || hasFrameSync
    }

    private fun queryDisplayName(uri: Uri): String? =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    private fun querySize(uri: Uri): Long =
        contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
        } ?: 0L

    private fun togglePreview() {
        if (player?.isPlaying == true) {
            stopPreview()
            return
        }
        val uri = draftCustomUri ?: run {
            Toast.makeText(this, "Pilih file MP3 terlebih dahulu.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            stopPreview()
            val nextPlayer = MediaPlayer()
            player = nextPlayer
            playerPrepared = false
            nextPlayer.setDataSource(this, uri)
            nextPlayer.setOnPreparedListener { ready ->
                if (isFinishing || isDestroyed) {
                    ready.release()
                    return@setOnPreparedListener
                }
                playerPrepared = true
                ready.start()
                binding.tombolPreviewMp3.setImageResource(android.R.drawable.ic_media_pause)
                binding.tombolPreviewMp3.contentDescription = "Hentikan preview MP3"
            }
            nextPlayer.setOnCompletionListener { stopPreview() }
            nextPlayer.setOnErrorListener { _, _, _ ->
                stopPreview()
                Toast.makeText(this, "File MP3 tidak dapat diputar.", Toast.LENGTH_LONG).show()
                true
            }
            nextPlayer.prepareAsync()
        } catch (_: Exception) {
            stopPreview()
            Toast.makeText(this, "File MP3 tidak dapat diputar.", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopPreview() {
        player?.let { active ->
            runCatching { if (playerPrepared && active.isPlaying) active.stop() }
            runCatching { active.reset() }
            active.release()
        }
        player = null
        playerPrepared = false
        if (::binding.isInitialized) {
            binding.tombolPreviewMp3.setImageResource(R.drawable.ic_play_arrow)
            binding.tombolPreviewMp3.contentDescription = "Putar preview MP3"
        }
    }

    private fun saveSettings() {
        if (isSaving) return
        if (customSelected && (draftCustomUri == null || !ActivityToneSettings.isReadable(this, draftCustomUri!!))) {
            Toast.makeText(this, "Pilih file MP3 yang dapat dibaca terlebih dahulu.", Toast.LENGTH_LONG).show()
            return
        }
        val enabled = binding.switchNotifikasi.isChecked
        val oldSaved = savedSettings ?: ActivityToneSettings.load(this)
        val draftSettings = ActivityToneSettings.Settings(
            enabled = enabled,
            kind = if (customSelected) "custom" else "default",
            customUri = draftCustomUri,
            customName = draftCustomName,
            vibrate = binding.switchGetar.isChecked
        )
        try {
            if (enabled) ReminderScheduler.prepareActivityChannel(this, draftSettings)
        } catch (_: Exception) {
            Toast.makeText(this, "File suara atau channel notifikasi tidak dapat disiapkan.", Toast.LENGTH_LONG).show()
            return
        }
        val saved = ActivityToneSettings.save(
            context = this,
            enabled = enabled,
            customSelected = customSelected,
            customUri = draftCustomUri,
            customName = draftCustomName,
            vibrate = binding.switchGetar.isChecked
        )
        if (!saved) {
            Toast.makeText(this, "Pengaturan tidak dapat disimpan. Coba lagi.", Toast.LENGTH_LONG).show()
            return
        }
        savedSettings = ActivityToneSettings.load(this)
        ActivityToneSettings.cleanupReplacedCustom(this, oldSaved.customUri, savedSettings?.customUri)
        if (customSelected) {
            stagedPrivateCopy = null
            newlyPersistedUri = null
        } else {
            discardUncommittedDraft()
        }

        isSaving = true
        binding.tombolSimpanPengingat.isEnabled = false
        binding.tombolSimpanPengingat.text = "Menyimpan…"
        activityScope.launch {
            try {
                if (!enabled) {
                    ReminderScheduler.cancelAllActivities(this@AktivitasNotifikasiKegiatan)
                } else {
                    val repository = PlanifyRepository(SessionManager(this@AktivitasNotifikasiKegiatan))
                    val activities = repository.getKegiatan()
                    val legacyMinutes = getSharedPreferences("PlanifyPrefs", Context.MODE_PRIVATE)
                        .getString("notif_kegiatan_waktu", "10 menit sebelum")
                        .toMinutesBefore()
                    ReminderScheduler.syncActivityReminders(this@AktivitasNotifikasiKegiatan, activities, legacyMinutes)
                }
                Toast.makeText(this@AktivitasNotifikasiKegiatan, "Pengaturan berhasil disimpan.", Toast.LENGTH_SHORT).show()
                finish()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(
                    this@AktivitasNotifikasiKegiatan,
                    "Pengaturan tersimpan, tetapi pengingat belum dapat diperbarui. Periksa koneksi lalu buka Kegiatan.",
                    Toast.LENGTH_LONG
                ).show()
                isSaving = false
                binding.tombolSimpanPengingat.isEnabled = true
                binding.tombolSimpanPengingat.text = "Simpan Pengaturan"
            }
        }
    }

    private fun String?.toMinutesBefore(): Int = when (this) {
        "5 menit sebelum" -> 5
        "30 menit sebelum" -> 30
        "1 jam sebelum" -> 60
        else -> 10
    }

    private fun discardUncommittedDraft() {
        val savedUri = savedSettings?.customUri
        if (draftCustomUri != null && draftCustomUri != savedUri) {
            if (draftCustomUri == newlyPersistedUri) {
                runCatching { contentResolver.releasePersistableUriPermission(newlyPersistedUri!!, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                newlyPersistedUri = null
            }
        }
        stagedPrivateCopy?.delete()
        stagedPrivateCopy = null
        if (draftCustomUri != savedUri) {
            draftCustomUri = savedUri
            draftCustomName = savedSettings?.customName
            draftCustomSize = savedUri?.let(::querySize) ?: 0L
        }
    }

    private fun formatSize(size: Long): String = android.text.format.Formatter.formatFileSize(this, size)

    override fun onStop() {
        stopPreview()
        super.onStop()
    }

    override fun onDestroy() {
        stopPreview()
        discardUncommittedDraft()
        activityScope.cancel()
        super.onDestroy()
    }
}
