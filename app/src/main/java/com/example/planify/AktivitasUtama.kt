package com.example.planify

import android.content.Intent
import com.example.planify.inti.notifikasi.ReminderScheduler
import android.content.res.ColorStateList
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.data.PlanifyRepository
import com.example.planify.data.ApiHttpFailure
import com.example.planify.data.autentikasi.AuthRepository
import com.example.planify.data.autentikasi.ProfileResult
import com.example.planify.databinding.BottomSheetTambahBaruBinding
import com.example.planify.inti.jaringan.CatatanDto
import com.example.planify.inti.jaringan.JadwalDto
import com.example.planify.inti.jaringan.KegiatanDto
import com.example.planify.inti.jaringan.KegiatanRequest
import com.example.planify.inti.sesi.SessionManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.floatingactionbutton.FloatingActionButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class AktivitasUtama : AppCompatActivity() {
    private lateinit var repository: PlanifyRepository
    private lateinit var authRepository: AuthRepository
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val localeIndonesia = Locale("id", "ID")
    private val notificationPermission = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) activityScope.launch(Dispatchers.IO) { ReminderScheduler.checkPermissions(applicationContext) }
    }
    private var dashboardLoadJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.aktivitas_beranda)
        repository = PlanifyRepository(SessionManager(this))
        val prefs = ReminderScheduler.prefs(this)
        if (android.os.Build.VERSION.SDK_INT >= 33 && prefs.getBoolean("global", true) &&
            !prefs.getBoolean("asked_notification", false) &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            prefs.edit().putBoolean("asked_notification", true).apply()
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        authRepository = AuthRepository(SessionManager(this))
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        findViewById<FrameLayout>(R.id.bingkaiProfil).setOnClickListener {
            startActivity(Intent(this, AktivitasProfil::class.java))
        }
        findViewById<FloatingActionButton>(R.id.tombolTambah).setOnClickListener {
            tampilkanBottomSheetTambahBaru()
        }
        findViewById<TextView>(R.id.teksLihatSemua).setOnClickListener { buka(AktivitasKegiatan::class.java) }
        findViewById<TextView>(R.id.teksLihatSemuaJadwal).setOnClickListener { buka(AktivitasJadwal::class.java) }
        findViewById<TextView>(R.id.teksLihatSemuaCatatan).setOnClickListener { buka(AktivitasCatatan::class.java) }
        findViewById<LinearLayout>(R.id.menuBeranda).setOnClickListener {}
        findViewById<LinearLayout>(R.id.menuJadwal).setOnClickListener { buka(AktivitasJadwal::class.java) }
        findViewById<LinearLayout>(R.id.menuCatatan).setOnClickListener { buka(AktivitasCatatan::class.java) }
        findViewById<LinearLayout>(R.id.menuKegiatan).setOnClickListener { buka(AktivitasKegiatan::class.java) }
        findViewById<LinearLayout>(R.id.menuKalender).setOnClickListener { buka(AktivitasKalender::class.java) }
    }

    override fun onResume() {
        super.onResume()
        activityScope.launch(Dispatchers.IO) { ReminderScheduler.checkPermissions(applicationContext) }
        if (::repository.isInitialized) muatRingkasan()
    }

    private fun muatRingkasan() {
        dashboardLoadJob?.cancel()
        dashboardLoadJob = activityScope.launch {
            try {
                val (activities, schedules, notes, profile) = coroutineScope {
                    val kegiatan = async { repository.getKegiatan() }
                    val jadwal = async { repository.getJadwal() }
                    val catatan = async { repository.getCatatan() }
                    val pengguna = async { authRepository.getProfile() }
                    DashboardResponse(kegiatan.await(), jadwal.await(), catatan.await(), pengguna.await())
                }
                val now = Date()
                val today = tanggalHariIni(now)
                val todayItems = activities.filter { it.tanggal == today }
                val completeCount = todayItems.count { it.status.equals("Selesai", ignoreCase = true) }
                findViewById<TextView>(R.id.teksSapaan).text = when (profile) {
                    is ProfileResult.Success -> "Halo, ${profile.user.nama}"
                    else -> "Halo"
                }
                findViewById<TextView>(R.id.teksTanggal).text =
                    java.text.DateFormat.getDateInstance(java.text.DateFormat.FULL, localeIndonesia).format(now)
                findViewById<TextView>(R.id.teksJumlahKegiatan).text = "${todayItems.size} Kegiatan"
                findViewById<TextView>(R.id.teksStatusKegiatanHariIni).text =
                    "$completeCount selesai · ${todayItems.size - completeCount} pending"
                findViewById<TextView>(R.id.teksStatistikKegiatan).text = activities.size.toString()
                findViewById<TextView>(R.id.teksStatistikJadwal).text = schedules.size.toString()
                findViewById<TextView>(R.id.teksStatistikCatatan).text = notes.size.toString()
                renderKegiatan(todayItems)
                renderJadwalBerikutnya(schedules, now)
                renderCatatanPenting(notes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiHttpFailure) {
                Toast.makeText(this@AktivitasUtama, "Dashboard gagal dimuat (HTTP ${e.statusCode}).", Toast.LENGTH_SHORT).show()
                tampilkanDataTidakTersedia()
                renderKegiatan(emptyList())
                renderJadwalBerikutnya(emptyList(), Date())
                renderCatatanPenting(emptyList())
            } catch (_: Exception) {
                Toast.makeText(this@AktivitasUtama, "Dashboard gagal dimuat. Periksa koneksi.", Toast.LENGTH_SHORT).show()
                tampilkanDataTidakTersedia()
                renderKegiatan(emptyList())
                renderJadwalBerikutnya(emptyList(), Date())
                renderCatatanPenting(emptyList())
            }
        }
    }

    private data class DashboardResponse(
        val kegiatan: List<KegiatanDto>,
        val jadwal: List<JadwalDto>,
        val catatan: List<CatatanDto>,
        val pengguna: ProfileResult
    )

    private fun tampilkanDataTidakTersedia() {
        findViewById<TextView>(R.id.teksSapaan).text = "Halo"
        findViewById<TextView>(R.id.teksJumlahKegiatan).text = "— Kegiatan"
        findViewById<TextView>(R.id.teksStatusKegiatanHariIni).text = "Ringkasan tidak tersedia"
        findViewById<TextView>(R.id.teksStatistikKegiatan).text = "—"
        findViewById<TextView>(R.id.teksStatistikJadwal).text = "—"
        findViewById<TextView>(R.id.teksStatistikCatatan).text = "—"
    }

    private fun tanggalHariIni(date: Date): String = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(date)

    private fun renderKegiatan(items: List<KegiatanDto>) {
        val list = findViewById<LinearLayout>(R.id.daftarKegiatanHariIni)
        list.removeAllViews()
        val visibleItems = items.sortedBy { it.waktu.orEmpty() }.take(3)
        findViewById<TextView>(R.id.teksKegiatanKosong).text = "Belum ada kegiatan hari ini"
        findViewById<TextView>(R.id.teksKegiatanKosong).visibility = if (visibleItems.isEmpty()) View.VISIBLE else View.GONE
        visibleItems.forEachIndexed { index, item ->
            if (index > 0) {
                list.addView(View(this).apply {
                    setBackgroundColor(ContextCompat.getColor(this@AktivitasUtama, R.color.dashboard_background))
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                    topMargin = dp(10)
                    bottomMargin = dp(10)
                })
            }
            list.addView(buatBarisKegiatan(item))
        }
    }

    private fun buatBarisKegiatan(item: KegiatanDto): View {
        val complete = item.status.equals("Selesai", ignoreCase = true)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val checkbox = CheckBox(this).apply {
            buttonTintList = ColorStateList.valueOf(ContextCompat.getColor(this@AktivitasUtama, R.color.dashboard_link))
            isChecked = complete
            contentDescription = if (complete) "Tandai belum selesai" else "Tandai selesai"
            setOnClickListener { ubahStatusKegiatan(item, isChecked) }
        }
        row.addView(checkbox, LinearLayout.LayoutParams(dp(42), dp(44)))
        val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = teks(item.judul, 14f, R.color.dashboard_text_primary, bold = true)
        if (complete) title.paintFlags = title.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        details.addView(title)
        val meta = listOfNotNull(
            item.waktu?.takeIf(String::isNotBlank)?.let(::waktuRingkas),
            item.kategori?.takeIf(String::isNotBlank)
        ).joinToString(" · ")
        if (meta.isNotBlank()) details.addView(teks(meta, 12f, R.color.dashboard_text_secondary))
        val tags = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(5), 0, 0) }
        tags.addView(badge(if (complete) "Selesai" else "Pending", if (complete) 0xFFE2F7EF.toInt() else 0xFFE5F1FF.toInt(), if (complete) 0xFF168B67.toInt() else 0xFF2875C7.toInt()))
        val priorityColor = when (item.prioritas.lowercase(Locale.ROOT)) {
            "tinggi" -> 0xFFE96868.toInt()
            "sedang" -> 0xFFF4B740.toInt()
            else -> 0xFF74839A.toInt()
        }
        tags.addView(badge(item.prioritas, 0xFFF5F7FA.toInt(), priorityColor), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(6) })
        details.addView(tags)
        row.addView(details, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }

    private fun ubahStatusKegiatan(item: KegiatanDto, selesai: Boolean) {
        activityScope.launch {
            try {
                repository.updateKegiatanStatus(item.id, if (selesai) "Selesai" else "Pending")
                muatRingkasan()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(this@AktivitasUtama, "Status kegiatan gagal diperbarui.", Toast.LENGTH_SHORT).show()
                muatRingkasan()
            }
        }
    }

    private fun renderJadwalBerikutnya(items: List<JadwalDto>, now: Date) {
        val container = findViewById<LinearLayout>(R.id.containerJadwalBerikutnya)
        container.removeAllViews()
        val next = items.mapNotNull { item -> waktuJadwalBerikut(item, now)?.let { item to it } }.minByOrNull { it.second }
        findViewById<TextView>(R.id.teksJadwalKosong).text = "Tidak ada jadwal berikutnya"
        findViewById<TextView>(R.id.teksJadwalKosong).visibility = if (next == null) View.VISIBLE else View.GONE
        container.visibility = if (next == null) View.GONE else View.VISIBLE
        if (next != null) {
            val (item, start) = next
            container.addView(teks("▦", 24f, R.color.dashboard_link), LinearLayout.LayoutParams(dp(40), dp(48)))
            val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
            details.addView(teks(item.namaJadwal, 14f, R.color.dashboard_text_primary, bold = true))
            val day = SimpleDateFormat("EEEE, d MMM", localeIndonesia).format(start)
            val end = item.jamSelesai?.takeIf(String::isNotBlank)?.let { " – ${waktuRingkas(it)}" }.orEmpty()
            details.addView(teks("$day · ${waktuRingkas(item.jamMulai)}$end", 12f, R.color.dashboard_text_secondary))
            container.addView(details, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            container.setOnClickListener { buka(AktivitasJadwal::class.java) }
        }
    }

    private fun waktuJadwalBerikut(item: JadwalDto, now: Date): Date? {
        return item.hariAktif.mapNotNull { dayName -> waktuJadwalPadaHari(dayName, item.jamMulai, now) }.minOrNull()
    }

    private fun waktuJadwalPadaHari(dayName: String, timeValue: String, now: Date): Date? {
        val day = when (dayName.trim().lowercase(localeIndonesia)) {
            "senin" -> Calendar.MONDAY
            "selasa" -> Calendar.TUESDAY
            "rabu" -> Calendar.WEDNESDAY
            "kamis" -> Calendar.THURSDAY
            "jumat", "jum'at" -> Calendar.FRIDAY
            "sabtu" -> Calendar.SATURDAY
            "minggu" -> Calendar.SUNDAY
            else -> return null
        }
        val time = timeValue.split(":")
        val hour = time.getOrNull(0)?.toIntOrNull() ?: return null
        val minute = time.getOrNull(1)?.take(2)?.toIntOrNull() ?: return null
        val calendar = Calendar.getInstance().apply {
            this.time = now
            val daysAhead = (day - get(Calendar.DAY_OF_WEEK) + 7) % 7
            add(Calendar.DAY_OF_YEAR, daysAhead)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (!after(now)) add(Calendar.DAY_OF_YEAR, 7)
        }
        return calendar.time
    }

    private fun renderCatatanPenting(items: List<CatatanDto>) {
        val container = findViewById<LinearLayout>(R.id.containerCatatanPenting)
        container.removeAllViews()
        val note = items.firstOrNull { it.penting != 0 }
        findViewById<TextView>(R.id.teksCatatanKosong).text = "Belum ada catatan penting"
        findViewById<TextView>(R.id.teksCatatanKosong).visibility = if (note == null) View.VISIBLE else View.GONE
        container.visibility = if (note == null) View.GONE else View.VISIBLE
        if (note != null) {
            container.addView(teks("★", 22f, R.color.dashboard_link, bold = true), LinearLayout.LayoutParams(dp(34), ViewGroup.LayoutParams.WRAP_CONTENT))
            val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            details.addView(teks(note.judul, 14f, R.color.dashboard_text_primary, bold = true))
            details.addView(teks(note.isi.orEmpty().ifBlank { "Tidak ada cuplikan isi." }, 12f, R.color.dashboard_text_secondary, maxLines = 2))
            container.addView(details, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            container.setOnClickListener { buka(AktivitasCatatan::class.java) }
        }
    }

    private fun teks(value: String, size: Float, color: Int, bold: Boolean = false, maxLines: Int = 1) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(ContextCompat.getColor(this@AktivitasUtama, color))
        this.maxLines = maxLines
        ellipsize = android.text.TextUtils.TruncateAt.END
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun badge(label: String, backgroundColor: Int, foregroundColor: Int) = TextView(this).apply {
        text = label
        textSize = 10f
        setTextColor(foregroundColor)
        setPadding(dp(8), dp(3), dp(8), dp(3))
        background = GradientDrawable().apply { setColor(backgroundColor); cornerRadius = dp(20).toFloat() }
    }

    private fun waktuRingkas(value: String) = value.trim().take(5)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun tampilkanBottomSheetTambahBaru() {
        val dialog = BottomSheetDialog(this)
        val viewBinding = BottomSheetTambahBaruBinding.inflate(layoutInflater)
        dialog.setContentView(viewBinding.root)
        viewBinding.tombolTutupBottomSheet.setOnClickListener { dialog.dismiss() }
        viewBinding.kartuTambahKegiatan.setOnClickListener {
            dialog.dismiss()
            startActivity(Intent(this, AktivitasFormTambahKegiatan::class.java))
        }
        viewBinding.kartuTambahJadwal.setOnClickListener {
            dialog.dismiss()
            startActivity(Intent(this, AktivitasFormTambahJadwal::class.java))
        }
        viewBinding.kartuBuatCatatan.setOnClickListener {
            dialog.dismiss()
            startActivity(Intent(this, AktivitasFormTambahCatatan::class.java))
        }
        dialog.show()
    }

    private fun buka(activity: Class<*>) {
        startActivity(Intent(this, activity).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        overridePendingTransition(0, 0)
        finish()
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }
}
