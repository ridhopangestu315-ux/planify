package com.example.planify.inti.notifikasi

import android.app.AlarmManager
import android.app.PendingIntent
import android.media.AudioAttributes
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.planify.AktivitasUtama
import com.example.planify.R
import com.example.planify.inti.jaringan.JadwalDto
import com.example.planify.inti.jaringan.KegiatanDto
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object ReminderScheduler {
    private val WEEKDAYS = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
    private const val CHANNEL_ID = "planify_reminders"
    private const val SCHEDULES = "PlanifyReminderSchedule"
    private const val EXTRA_TYPE = "type"
    private const val EXTRA_ID = "id"
    private const val EXTRA_TITLE = "title"
    private const val EXTRA_DAY = "day"
    private const val EXTRA_TIME = "time"
    private const val EXTRA_MINUTES = "minutes"

    fun scheduleWeekly(context: Context, item: JadwalDto) {
        if (item.pengingatAktif == 0) {
            cancelWeekly(context, item.id)
            return
        }
        val days = WEEKDAYS.filter { it in item.hariAktif }
        cancelWeekly(context, item.id)
        if (days.isEmpty()) return
        val time = item.jamMulai.take(5)
        save(context, mapOf(
            "weekly.${item.id}.day" to days.first(),
            "weekly.${item.id}.days" to days.joinToString("|"),
            "weekly.${item.id}.title" to item.namaJadwal,
            "weekly.${item.id}.time" to time,
            "weekly.${item.id}.minutes" to item.pengingatMenit.toString()
        ))
        days.forEach { dayName ->
            val day = dayOfWeek(dayName) ?: return@forEach
            scheduleWeeklyAlarm(context, item.id, item.namaJadwal, dayName, time, item.pengingatMenit, day)
        }
    }

    fun scheduleActivity(context: Context, item: KegiatanDto, minutesBefore: Int) {
        if (!ActivityToneSettings.load(context).enabled || item.status != "Pending" || item.pengingatAktif == 0) {
            cancelActivity(context, item.id)
            return
        }
        val time = item.waktu?.take(5) ?: run {
            cancelActivity(context, item.id)
            return
        }
        val date = item.tanggal?.takeIf { it.isNotBlank() } ?: run {
            cancelActivity(context, item.id)
            return
        }
        val minutes = minutesBefore.coerceIn(0, 1440)
        val due = parseDateTime(date, time) ?: run {
            cancelActivity(context, item.id)
            return
        }
        val trigger = due - minutes * 60_000L
        if (trigger <= System.currentTimeMillis()) {
            cancelActivity(context, item.id)
            return
        }
        save(context, mapOf(
            "activity.${item.id}.date" to date,
            "activity.${item.id}.time" to time,
            "activity.${item.id}.title" to item.judul,
            "activity.${item.id}.minutes" to minutes.toString()
        ))
        scheduleActivityAlarm(context, item.id, item.judul, trigger)
    }

    fun cancelWeekly(context: Context, id: Long) {
        cancel(context, requestId("schedule", id), Intent(context, ReminderReceiver::class.java))
        WEEKDAYS.forEach { dayName ->
            cancel(context, requestId("schedule", id, dayName), weeklyIntent(context, id, dayName))
        }
        remove(context, "weekly.$id.")
    }

    fun cancelActivity(context: Context, id: Long) {
        cancel(context, requestId("activity", id))
        NotificationManagerCompat.from(context).cancel(requestId("activity", id))
        remove(context, "activity.$id.")
    }

    fun cancelAllActivities(context: Context) {
        val prefs = context.getSharedPreferences(SCHEDULES, Context.MODE_PRIVATE)
        val ids = prefs.all.keys.mapNotNull { key ->
            val parts = key.split('.')
            parts.getOrNull(1)?.toLongOrNull()?.takeIf { parts.firstOrNull() == "activity" }
        }.distinct()
        ids.forEach { cancelActivity(context, it) }
    }

    fun syncActivityReminders(context: Context, items: List<KegiatanDto>, minutesBefore: Int) {
        if (!ActivityToneSettings.load(context).enabled) {
            cancelAllActivities(context)
            return
        }
        val prefs = context.getSharedPreferences(SCHEDULES, Context.MODE_PRIVATE)
        val existingIds = prefs.all.keys.mapNotNull { key ->
            val parts = key.split('.')
            parts.getOrNull(1)?.toLongOrNull()?.takeIf { parts.firstOrNull() == "activity" }
        }.distinct()
        val incomingIds = items.map { it.id }.toSet()
        existingIds.filterNot { it in incomingIds }.forEach { cancelActivity(context, it) }
        items.forEach { item ->
            if (item.status == "Pending" && item.pengingatAktif != 0) scheduleActivity(context, item, minutesBefore)
            else cancelActivity(context, item.id)
        }
    }

    fun prepareActivityChannel(context: Context, settings: ActivityToneSettings.Settings = ActivityToneSettings.load(context)) {
        if (Build.VERSION.SDK_INT < 26) return
        val effective = ActivityToneSettings.effectiveForPlayback(context, settings)
        val sound = if (effective.customSelected) effective.customUri else ActivityToneSettings.defaultAlarmUri(context)
        require(sound != null) { "File MP3 custom tidak tersedia." }
        createChannel(
            context,
            ActivityToneSettings.channelId(effective),
            sound,
            effective.vibrate,
            "Pengingat Kegiatan"
        )
    }

    internal fun restoreAfterBoot(context: Context) {
        val prefs = context.getSharedPreferences(SCHEDULES, Context.MODE_PRIVATE)
        val weeklyIds = prefs.all.keys.mapNotNull { key ->
            val parts = key.split('.')
            parts.getOrNull(1)?.toLongOrNull()?.takeIf { parts.firstOrNull() == "weekly" }
        }.distinct()
        weeklyIds.forEach { id ->
            val title = prefs.getString("weekly.$id.title", null) ?: return@forEach
            val time = prefs.getString("weekly.$id.time", null) ?: return@forEach
            val minutes = prefs.getString("weekly.$id.minutes", null)?.toIntOrNull() ?: 10
            val days = prefs.getString("weekly.$id.days", null)
                ?.split('|')
                ?.filter { it in WEEKDAYS }
                ?: prefs.getString("weekly.$id.day", null)?.let { legacyDay ->
                    if (legacyDay == "Setiap Hari") WEEKDAYS else listOf(legacyDay).filter { it in WEEKDAYS }
                }
                ?: emptyList()
            if (days.isNotEmpty()) {
                cancelWeekly(context, id)
                save(context, mapOf(
                    "weekly.$id.day" to days.first(),
                    "weekly.$id.days" to days.joinToString("|"),
                    "weekly.$id.title" to title,
                    "weekly.$id.time" to time,
                    "weekly.$id.minutes" to minutes.toString()
                ))
            }
            days.forEach dayLoop@{ dayName ->
                val day = dayOfWeek(dayName) ?: return@dayLoop
                scheduleWeeklyAlarm(context, id, title, dayName, time, minutes, day)
            }
        }
        if (!ActivityToneSettings.load(context).enabled) {
            cancelAllActivities(context)
        } else {
            prefs.all.keys.filter { it.startsWith("activity.") && it.endsWith(".date") }.forEach { dateKey ->
                val parts = dateKey.split('.')
                val id = parts.getOrNull(1)?.toLongOrNull() ?: return@forEach
                val date = prefs.getString(dateKey, null) ?: return@forEach
                val time = prefs.getString("activity.$id.time", null) ?: return@forEach
                val title = prefs.getString("activity.$id.title", null) ?: return@forEach
                val minutes = prefs.getString("activity.$id.minutes", null)?.toIntOrNull() ?: 10
                val due = parseDateTime(date, time) ?: return@forEach
                val trigger = due - minutes * 60_000L
                if (trigger > System.currentTimeMillis()) scheduleActivityAlarm(context, id, title, trigger)
                else cancelActivity(context, id)
            }
        }
    }

    internal fun scheduleNextWeekly(context: Context, id: Long, title: String, dayName: String, time: String, minutes: Int) {
        val day = dayOfWeek(dayName) ?: return
        scheduleWeeklyAlarm(context, id, title, dayName, time, minutes, day)
    }

    internal fun showNotification(context: Context, id: Long, title: String, type: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val activitySettings = if (type == "activity") ActivityToneSettings.load(context) else null
        if (type == "activity" && activitySettings?.enabled == false) return
        val effectiveActivitySettings = activitySettings?.let { ActivityToneSettings.effectiveForPlayback(context, it) }
        val tone = if (type == "weekly") ScheduleToneSettings.selected(context) else null
        val activitySound = effectiveActivitySettings?.let { settings ->
            if (settings.customSelected) settings.customUri else ActivityToneSettings.defaultAlarmUri(context)
        }
        val channelId = when {
            tone != null -> ScheduleToneSettings.channelId(context, tone)
            effectiveActivitySettings != null -> ActivityToneSettings.channelId(effectiveActivitySettings)
            else -> CHANNEL_ID
        }
        val channelSound = tone?.uri ?: activitySound
        val vibrate = effectiveActivitySettings?.vibrate ?: true
        createChannel(
            context,
            channelId,
            channelSound,
            vibrate,
            if (effectiveActivitySettings != null) "Pengingat Kegiatan" else null
        )
        val openApp = PendingIntent.getActivity(
            context, requestId("open", id),
            Intent(context, AktivitasUtama::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = if (type == "weekly") "Pengingat jadwal Anda." else "Kegiatan Anda akan segera dimulai."
        val notificationBuilder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        if (Build.VERSION.SDK_INT < 26) {
            val preChannelSound = tone?.uri ?: activitySound
            if (preChannelSound != null) notificationBuilder.setSound(preChannelSound)
            if (effectiveActivitySettings != null) {
                notificationBuilder.setVibrate(if (effectiveActivitySettings.vibrate) longArrayOf(0, 250, 120, 250) else longArrayOf(0))
            }
        }
        val notification = notificationBuilder.build()
        NotificationManagerCompat.from(context).notify(requestId(type, id), notification)
    }

    private fun scheduleWeeklyAlarm(context: Context, id: Long, title: String, dayName: String, time: String, minutes: Int, day: Int) {
        schedule(context, requestId("schedule", id, dayName), nextWeeklyTrigger(day, time, minutes), weeklyIntent(context, id, dayName).apply {
            putExtra(EXTRA_TYPE, "weekly")
            putExtra(EXTRA_ID, id)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_DAY, dayName)
            putExtra(EXTRA_TIME, time)
            putExtra(EXTRA_MINUTES, minutes)
        })
    }

    private fun scheduleActivityAlarm(context: Context, id: Long, title: String, trigger: Long) {
        schedule(context, requestId("activity", id), trigger, Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TYPE, "activity")
            putExtra(EXTRA_ID, id)
            putExtra(EXTRA_TITLE, title)
        })
    }

    private fun parseDateTime(date: String?, time: String): Long? {
        val cleanDate = date?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).parse("$cleanDate $time")?.time
        }.getOrNull()
    }

    private fun save(context: Context, values: Map<String, String>) {
        context.getSharedPreferences(SCHEDULES, Context.MODE_PRIVATE).edit().apply {
            values.forEach { (key, value) -> putString(key, value) }
        }.apply()
    }

    private fun remove(context: Context, prefix: String) {
        val prefs = context.getSharedPreferences(SCHEDULES, Context.MODE_PRIVATE)
        prefs.edit().apply {
            prefs.all.keys.filter { it.startsWith(prefix) }.forEach(::remove)
        }.apply()
    }

    private fun schedule(context: Context, requestCode: Int, time: Long, intent: Intent) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = PendingIntent.getBroadcast(
            context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending)
    }

    private fun cancel(
        context: Context,
        requestCode: Int,
        intent: Intent = Intent(context, ReminderReceiver::class.java)
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pending)
        pending.cancel()
    }

    private fun nextWeeklyTrigger(dayOfWeek: Int, time: String, minutes: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_WEEK, dayOfWeek)
            val parts = time.split(':')
            set(Calendar.HOUR_OF_DAY, parts[0].toInt())
            set(Calendar.MINUTE, parts[1].toInt())
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, -minutes.coerceIn(0, 1440))
            if (!after(now)) add(Calendar.DAY_OF_YEAR, 7)
        }
        return target.timeInMillis
    }

    private fun dayOfWeek(day: String): Int? = when (day) {
        "Minggu" -> Calendar.SUNDAY
        "Senin" -> Calendar.MONDAY
        "Selasa" -> Calendar.TUESDAY
        "Rabu" -> Calendar.WEDNESDAY
        "Kamis" -> Calendar.THURSDAY
        "Jumat" -> Calendar.FRIDAY
        "Sabtu" -> Calendar.SATURDAY
        else -> null
    }

    private fun weeklyIntent(context: Context, id: Long, dayName: String) =
        Intent(context, ReminderReceiver::class.java).setData(
            Uri.parse("planify://reminder/schedule/$id/${dayName.lowercase(Locale.ROOT)}")
        )

    private fun requestId(type: String, id: Long, suffix: String = ""): Int =
        ((if (suffix.isEmpty()) "$type:$id" else "$type:$id:$suffix").hashCode() and 0x7fffffff)

    private fun createChannel(
        context: Context,
        channelId: String,
        soundUri: Uri?,
        vibrationEnabled: Boolean = true,
        visibleName: String? = null
    ) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(android.app.NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(channelId) != null) return
            val channel = android.app.NotificationChannel(
                channelId,
                visibleName ?: if (channelId == CHANNEL_ID) "Pengingat Planify" else "Nada Jadwal Planify",
                android.app.NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = visibleName?.let { "Notifikasi pengingat untuk kegiatan Planify." }
                    ?: "Pengingat Planify. Ubah suara melalui pengaturan notifikasi Android."
                if (soundUri != null) {
                    setSound(soundUri, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
                }
                if (visibleName != null) {
                    enableVibration(vibrationEnabled)
                    setVibrationPattern(if (vibrationEnabled) longArrayOf(0, 250, 120, 250) else longArrayOf(0))
                }
            }
            manager.createNotificationChannel(channel)
        }
    }
}
