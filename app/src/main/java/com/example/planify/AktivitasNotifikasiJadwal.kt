package com.example.planify

import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.databinding.AktivitasNotifikasiJadwalBinding
import com.example.planify.databinding.ItemNadaCustomBinding
import com.example.planify.databinding.ItemNadaDeringBinding
import com.example.planify.inti.notifikasi.ScheduleToneSettings

class AktivitasNotifikasiJadwal : AppCompatActivity() {
    private lateinit var binding: AktivitasNotifikasiJadwalBinding
    private lateinit var itemBindings: List<ItemNadaDeringBinding>
    private var activeIndex = 0
    private var customUri: Uri? = null
    private var customName: String? = null
    private var customSelected = false
    private var mediaPlayer: MediaPlayer? = null
    private var playingKey: String? = null
    private var activePlayIcon: ImageView? = null
    private var playbackPrepared = false
    private var pauseAfterPrepare = false

    private val daftarNadaDering = listOf(
        "Default (Planify)",
        "Alarm Bawaan",
        "Gentle Chime",
        "Morning Breeze",
        "Reminder Bell",
        "Simple Alert"
    )

    private val launcherPilihAudio = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) simpanPilihanAudio(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasNotifikasiJadwalBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainNotifikasiJadwal) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        itemBindings = listOf(
            binding.opsiNada1, binding.opsiNada2, binding.opsiNada3,
            binding.opsiNada4, binding.opsiNada5, binding.opsiNada6
        )
        muatPilihanTersimpan()
        aturDaftarNada()
        aturNadaCustom()
        binding.tombolKembaliNotifikasi.setOnClickListener { finish() }
        binding.tombolPratinjau.setOnClickListener { pratinjauPilihanAktif() }
        binding.ikonPratinjau.setOnClickListener { pratinjauPilihanAktif() }
        binding.tombolSimpanNotifikasi.setOnClickListener { simpanPilihanAktif() }
    }

    private fun muatPilihanTersimpan() {
        val prefs = getSharedPreferences("PlanifyPrefs", MODE_PRIVATE)
        activeIndex = prefs.getInt("schedule_tone_index", 0).coerceIn(0, daftarNadaDering.lastIndex)
        customSelected = prefs.getString("schedule_tone_kind", "builtin") == "custom"
        customUri = prefs.getString("schedule_tone_uri", null)?.let(Uri::parse)
        customName = prefs.getString("schedule_tone_name", null)
        if (customSelected && !uriDapatDibaca(customUri)) {
            customSelected = false
            Toast.makeText(this, "File nada dering tersimpan tidak dapat diakses. Pilih file kembali.", Toast.LENGTH_LONG).show()
        }
    }

    private fun aturDaftarNada() {
        itemBindings.forEachIndexed { index, item ->
            item.teksNamaNada.text = daftarNadaDering[index]
            item.root.setOnClickListener { pilihNadaBawaan(index) }
            item.ikonRadio.setOnClickListener { pilihNadaBawaan(index) }
            item.tombolPlay.setOnClickListener { putarNadaBawaan(index, item.ikonPlayNada) }
        }
        perbaruiTampilanPilihan()
    }

    private fun aturNadaCustom() {
        val custom: ItemNadaCustomBinding = binding.opsiNadaCustom
        custom.teksPilihAudio.text = customName ?: "Pilih File Nada Dering"
        custom.root.setOnClickListener { bukaPemilihAudio() }
        custom.tombolPilihFileNada.setOnClickListener { bukaPemilihAudio() }
        custom.ikonRadioCustom.setOnClickListener {
            if (customUri != null) pilihNadaCustom() else bukaPemilihAudio()
        }
        custom.tombolPlayNadaCustom.setOnClickListener {
            val uri = customUri
            if (uri == null || !uriDapatDibaca(uri)) {
                Toast.makeText(this, "File nada dering tidak tersedia. Pilih file lain.", Toast.LENGTH_LONG).show()
            } else {
                putar(uri, "custom:$uri", custom.ikonPlayNadaCustom)
            }
        }
        perbaruiTampilanPilihan()
    }

    private fun pilihNadaBawaan(index: Int) {
        hentikanPemutar()
        activeIndex = index
        customSelected = false
        perbaruiTampilanPilihan()
    }

    private fun simpanPilihanAktif() {
        val berhasil = runCatching {
            if (customSelected) {
                val uri = customUri
                if (uri == null || !uriDapatDibaca(uri)) return@runCatching false
                ScheduleToneSettings.saveCustom(this, uri, customName ?: "Audio kustom")
            } else {
                ScheduleToneSettings.saveBuiltin(this, activeIndex)
            }
        }.getOrDefault(false)

        val pesan = if (berhasil) {
            "Pengaturan nada dering berhasil disimpan."
        } else {
            "Pengaturan nada dering gagal disimpan. Periksa file dan coba lagi."
        }
        Toast.makeText(this, pesan, if (berhasil) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
        if (berhasil) finish()
    }

    private fun pilihNadaCustom() {
        val uri = customUri ?: return bukaPemilihAudio()
        if (!uriDapatDibaca(uri)) {
            Toast.makeText(this, "File nada dering tidak dapat diakses. Pilih file kembali.", Toast.LENGTH_LONG).show()
            return
        }
        hentikanPemutar()
        customSelected = true
        perbaruiTampilanPilihan()
    }

    private fun perbaruiTampilanPilihan() {
        itemBindings.forEachIndexed { index, item ->
            val selected = !customSelected && index == activeIndex
            item.ikonRadio.setImageResource(if (selected) R.drawable.ic_radio_checked else R.drawable.ic_radio_unchecked)
            item.root.setBackgroundResource(if (selected) R.drawable.latar_nada_terpilih else android.R.color.transparent)
            item.ikonEqualizer.visibility = if (selected) View.VISIBLE else View.GONE
        }
        val custom = binding.opsiNadaCustom
        val selected = customSelected && customUri != null
        custom.ikonRadioCustom.setImageResource(if (selected) R.drawable.ic_radio_checked else R.drawable.ic_radio_unchecked)
        custom.root.setBackgroundResource(if (selected) R.drawable.latar_nada_terpilih else android.R.color.transparent)
        custom.teksPilihAudio.text = customName ?: "Pilih File Nada Dering"
        (custom.teksPilihAudio.layoutParams as? android.widget.RelativeLayout.LayoutParams)?.let { params ->
            params.marginEnd = (resources.displayMetrics.density * if (customUri != null) 88 else 40).toInt()
            custom.teksPilihAudio.layoutParams = params
        }
        custom.tombolPlayNadaCustom.visibility = if (customUri != null) View.VISIBLE else View.GONE
        custom.arrowAudio.visibility = View.VISIBLE
    }

    private fun bukaPemilihAudio() {
        launcherPilihAudio.launch(arrayOf("audio/*"))
    }

    private fun simpanPilihanAudio(uri: Uri) {
        try {
            contentResolver.openAssetFileDescriptor(uri, "r")?.use { }
                ?: throw IllegalStateException("File tidak dapat dibuka.")
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.getOrElse {
                throw SecurityException("Izin akses file tidak dapat disimpan.")
            }
            val name = queryNamaFile(uri) ?: "Audio kustom"
            customUri = uri
            customName = name
            customSelected = true
            hentikanPemutar()
            perbaruiTampilanPilihan()
            Toast.makeText(this, "Nada dering custom dipilih. Tekan Simpan untuk menerapkan.", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "File tidak dapat dibaca. Pilih file audio lain.", Toast.LENGTH_LONG).show()
        }
    }

    private fun queryNamaFile(uri: Uri): String? = contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
    }

    private fun uriDapatDibaca(uri: Uri?): Boolean = uri != null &&
        runCatching { contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } == true }.getOrDefault(false)

    private fun pratinjauPilihanAktif() {
        if (customSelected) {
            val uri = customUri
            if (uri == null || !uriDapatDibaca(uri)) {
                Toast.makeText(this, "File nada dering tidak tersedia. Pilih file kembali.", Toast.LENGTH_LONG).show()
            } else {
                putar(uri, "custom:$uri", binding.opsiNadaCustom.ikonPlayNadaCustom)
            }
        } else {
            putarNadaBawaan(activeIndex, itemBindings[activeIndex].ikonPlayNada)
        }
    }

    private fun putarNadaBawaan(index: Int, icon: ImageView) {
        val uri = ScheduleToneSettings.builtinUri(this, index)
        putar(uri, "builtin:$index", icon)
    }

    private fun putar(uri: Uri, key: String, icon: ImageView) {
        if (playingKey == key && mediaPlayer != null) {
            val player = mediaPlayer ?: return
            if (!playbackPrepared) {
                pauseAfterPrepare = !pauseAfterPrepare
                icon.setImageResource(if (pauseAfterPrepare) R.drawable.ic_play_arrow else android.R.drawable.ic_media_pause)
            } else if (player.isPlaying) {
                player.pause()
                icon.setImageResource(R.drawable.ic_play_arrow)
            } else {
                player.start()
                icon.setImageResource(android.R.drawable.ic_media_pause)
            }
            return
        }
        hentikanPemutar()
        val player = MediaPlayer()
        mediaPlayer = player
        playingKey = key
        activePlayIcon = icon
        icon.setImageResource(android.R.drawable.ic_media_pause)
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            player.setDataSource(this, uri)
            player.setOnPreparedListener { prepared ->
                if (mediaPlayer === prepared) {
                    playbackPrepared = true
                    if (!pauseAfterPrepare) prepared.start()
                    else activePlayIcon?.setImageResource(R.drawable.ic_play_arrow)
                }
            }
            player.setOnCompletionListener { selesai ->
                if (mediaPlayer === selesai) hentikanPemutar()
            }
            player.setOnErrorListener { failed, _, _ ->
                if (mediaPlayer === failed) hentikanPemutar()
                Toast.makeText(this, "Nada dering tidak dapat diputar.", Toast.LENGTH_LONG).show()
                true
            }
            player.prepareAsync()
        } catch (_: Exception) {
            hentikanPemutar()
            Toast.makeText(this, "Nada dering tidak dapat diputar.", Toast.LENGTH_LONG).show()
        }
    }

    private fun hentikanPemutar() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        playingKey = null
        playbackPrepared = false
        pauseAfterPrepare = false
        activePlayIcon?.setImageResource(R.drawable.ic_play_arrow)
        activePlayIcon = null
    }

    override fun onPause() {
        hentikanPemutar()
        super.onPause()
    }

    override fun onDestroy() {
        hentikanPemutar()
        super.onDestroy()
    }
}
