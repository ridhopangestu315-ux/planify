package com.example.planify

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.lifecycleScope
import com.example.planify.inti.notifikasi.ReminderScheduler
import kotlinx.coroutines.*
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.databinding.AktivitasPengaturanNotifikasiBinding

/**
 * AktivitasPengaturanNotifikasi mengelola halaman hub pengaturan notifikasi Planify.
 */
class AktivitasPengaturanNotifikasi : AppCompatActivity() {
    private lateinit var binding: AktivitasPengaturanNotifikasiBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasPengaturanNotifikasiBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.mainPengaturanNotifikasi) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Tombol Kembali
        binding.tombolKembaliPengaturanNotifikasi.setOnClickListener {
            finish()
        }

        // Kartu Notifikasi Jadwal -> Membuka AktivitasNotifikasiJadwal
        binding.kartuNotifikasiJadwal.setOnClickListener {
            val intent = Intent(this, AktivitasNotifikasiJadwal::class.java)
            startActivity(intent)
        }

        // Kartu Notifikasi Kegiatan -> Membuka AktivitasNotifikasiKegiatan
        binding.kartuNotifikasiKegiatan.setOnClickListener {
            val intent = Intent(this, AktivitasNotifikasiKegiatan::class.java)
            startActivity(intent)
        }
        val prefs = ReminderScheduler.prefs(this)
        fun toggle(view: androidx.appcompat.widget.SwitchCompat, key: String) {
            view.isChecked = prefs.getBoolean(key, true)
            view.setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(key, checked).apply()
                when (key) {
                    "global" -> refresh()
                    "weekly_enabled" -> refresh(weekly = true)
                }
            }
        }
        toggle(binding.globalEnabled, "global")
        toggle(binding.weeklyEnabled, "weekly_enabled")
        toggle(binding.weeklyVibrate, "weekly_vibrate")
        binding.activityMinutes.bindMinutes(ReminderScheduler.minutes(this, false), "Default kegiatan") {
            prefs.edit().putInt("activity_minutes", it).apply()
            refresh(weekly = false, defaultsOnly = true)
        }
        binding.weeklyMinutes.bindMinutes(ReminderScheduler.minutes(this, true), "Default jadwal baru") {
            prefs.edit().putInt("weekly_minutes", it).apply()
        }
        binding.testActivity.setOnClickListener { test(false) }
        binding.testWeekly.setOnClickListener { test(true) }
        val app = Uri.parse("package:$packageName")
        binding.notificationPermission.setOnClickListener {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
        }
        binding.alarmPermission.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 31) {
                runCatching { startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app)) }
                    .onFailure { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)) }
            }
        }
    }

    private var previous: Pair<Boolean, Boolean>? = null

    override fun onResume() {
        super.onResume()
        val allowed = NotificationManagerCompat.from(this).areNotificationsEnabled()
        val exact = ReminderScheduler.exact(this)
        binding.notificationPermission.text = if (allowed) "Notifikasi diizinkan · Atur" else "Notifikasi diblokir · Atur"
        binding.alarmPermission.text = if (exact) "Alarm tepat waktu diizinkan" else "Alarm dapat terlambat · Atur izin"
        binding.alarmPermission.isEnabled = Build.VERSION.SDK_INT >= 31
        val current = allowed to exact
        if (previous != current) {
            lifecycleScope.launch(Dispatchers.IO) { ReminderScheduler.checkPermissions(applicationContext) }
        }
        previous = current
    }

    private fun refresh(weekly: Boolean? = null, defaultsOnly: Boolean = false) {
        val app = applicationContext
        lifecycleScope.launch { withContext(Dispatchers.IO) { ReminderScheduler.restore(app, weekly, defaultsOnly) } }
    }

    private fun test(weekly: Boolean) {
        lifecycleScope.launch {
            if (!withContext(Dispatchers.IO) { ReminderScheduler.test(applicationContext, weekly) }) {
                Toast.makeText(applicationContext, "Periksa sakelar pengingat dan izin notifikasi.", Toast.LENGTH_LONG).show()
            }
        }
    }
}

internal fun Button.bindMinutes(initial: Int, label: String = "Pengingat", changed: (Int) -> Unit) {
    val options = listOf(0, 5, 10, 15, 30, 60, 1440)
    fun name(value: Int) = when (value) {
        0 -> "Tepat saat dimulai"
        60 -> "1 jam sebelumnya"
        1440 -> "1 hari sebelumnya"
        else -> "$value menit sebelumnya"
    }
    var value = initial
    fun display() { text = "$label · ${name(value)}" }
    fun select(minutes: Int) {
        value = minutes
        display()
        changed(value)
    }
    display()
    setOnClickListener {
        AlertDialog.Builder(context).setTitle(label)
            .setItems((options.map(::name) + "Waktu kustom").toTypedArray()) { _, index ->
                if (index < options.size) select(options[index])
                else {
                    val input = android.widget.EditText(context).apply {
                        inputType = android.text.InputType.TYPE_CLASS_NUMBER
                        setText(value.toString())
                        selectAll()
                    }
                    val dialog = AlertDialog.Builder(context).setTitle("Menit sebelumnya (0–1440)")
                        .setView(input).setNegativeButton("Batal", null).setPositiveButton("Pilih", null).show()
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val n = input.text.toString().toIntOrNull()
                        if (n == null || n !in 0..1440) input.error = "Masukkan 0 sampai 1440 menit"
                        else {
                            select(n)
                            dialog.dismiss()
                        }
                    }
                }
            }.show()
    }
}
