package com.example.planify.inti.notifikasi

import android.Manifest
import android.content.pm.PackageManager
import android.app.*
import android.content.*
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.planify.*
import com.google.gson.Gson
import java.util.UUID

private data class Entry(
    val event: Event, val version: String = UUID.randomUUID().toString(),
    val fired: Long = 0, val snooze: Long = 0, val armed: Long = 0
)

object ReminderScheduler {
    private val gson = Gson()
    fun prefs(c: Context) = c.getSharedPreferences("PlanifyPrefs", 0)
    private fun cache(c: Context) = c.getSharedPreferences("reminder_index", 0)
    fun revision(c: Context, weekly: Boolean) = cache(c).getLong("revision_$weekly", 0)
    fun owner(c: Context) = cache(c).getString("owner", null)
    fun minutes(c: Context, weekly: Boolean): Int {
        val p = prefs(c)
        if (weekly) return p.getInt("weekly_minutes", 0)
        val legacy = when (p.getString("notif_kegiatan_waktu", null)) {
            "1 jam sebelum" -> 60
            "30 menit sebelum" -> 30
            "5 menit sebelum" -> 5
            else -> 10
        }
        return p.getInt("activity_minutes", legacy)
    }

    private fun read(c: Context, key: String) = cache(c).getString(key, null)?.let {
        runCatching { gson.fromJson(it, Entry::class.java) }.getOrNull()
    }

    private fun alarmIntent(c: Context, entry: Entry, snooze: Boolean): Intent {
        val uri = Uri.parse("planify://alarm/${entry.version}/$snooze")
        return Intent(c, ReminderReceiver::class.java).setData(uri)
            .putExtra("key", entry.event.key).putExtra("version", entry.version).putExtra("later", snooze)
    }

    private fun cancel(c: Context, entry: Entry, dismiss: Boolean = true) {
        val manager = c.getSystemService(AlarmManager::class.java)
        for (later in listOf(false, true)) {
            val pi = PendingIntent.getBroadcast(c, 0, alarmIntent(c, entry, later),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE) ?: continue
            manager?.cancel(pi)
            pi.cancel()
        }
        if (dismiss) NotificationManagerCompat.from(c).cancel(entry.event.key, 1)
    }

    // Versi sebelumnya memakai requestCode berbasis hash dan URI per hari.
    // Bersihkan sekali, termasuk alarm yang tidak lagi ada di daftar server.
    private fun migrateAlarms(c: Context) {
        val prefs = prefs(c)
        if (prefs.getBoolean("alarm_identity_v2", false)) return
        val manager = c.getSystemService(AlarmManager::class.java) ?: return
        val legacy = c.getSharedPreferences("PlanifyReminderSchedule", 0)
        if (Build.VERSION.SDK_INT >= 34) {
            manager.cancelAll()
        } else {
            fun remove(identity: String, uri: Uri? = null) {
                val intent = Intent(c, ReminderReceiver::class.java).setData(uri)
                val pending = PendingIntent.getBroadcast(c, identity.hashCode() and Int.MAX_VALUE,
                    intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) ?: return
                manager.cancel(pending)
                pending.cancel()
            }
            val ids = legacy.all.keys.mapNotNull { it.split('.').getOrNull(1)?.toLongOrNull() } +
                cache(c).all.keys.mapNotNull { it.split('/').getOrNull(1)?.toLongOrNull() }
            ids.distinct().forEach { id ->
                remove("activity:$id")
                remove("schedule:$id")
                ReminderTime.days.forEach { day ->
                    remove("schedule:$id:$day", Uri.parse("planify://reminder/schedule/$id/${day.lowercase()}"))
                }
            }
        }
        legacy.edit().clear().apply()
        prefs.edit().putBoolean("alarm_identity_v2", true).apply()
    }

    @Synchronized fun reset(c: Context, login: Boolean) {
        migrateAlarms(c)
        cache(c).all.keys.filter { '/' in it }.forEach { read(c, it)?.let { e -> cancel(c, e) } }
        NotificationManagerCompat.from(c).cancelAll()
        cache(c).edit().clear().putString("owner", if (login) UUID.randomUUID().toString() else null).apply()
    }

    @Synchronized fun sync(c: Context, session: String?, weekly: Boolean, id: Long?, rows: List<*>) {
        if (session == null || session != owner(c)) return
        val prefix = (if (weekly) "j/" else "k/") + (id?.let { "$it/" } ?: "")
        val stale = if (id == null) cache(c).all.keys.filter { it.startsWith(prefix) }.toMutableSet()
            else if (weekly) ReminderTime.days.map { prefix + it }.filter { cache(c).contains(it) }.toMutableSet()
            else mutableSetOf(prefix)
        fun accept(e: Event) {
            stale.remove(e.key)
            val old = read(c, e.key)
            if (old?.event == e && old.armed >= 0) return
            if (old != null) cancel(c, old)
            val sameStart = old != null && old.event.date == e.date && old.event.time == e.time
            plan(c, Entry(e, fired = if (sameStart) old.fired else 0))
        }
        rows.forEach { row -> reminderEvents(row).forEach(::accept) }
        if (id == null) cache(c).edit().putLong("revision_$weekly", revision(c, weekly) + 1).apply()
        stale.forEach { key ->
            read(c, key)?.let { cancel(c, it) }
            cache(c).edit().remove(key).apply()
        }
    }

    fun exact(c: Context) = Build.VERSION.SDK_INT < 31 ||
        c.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    private fun set(c: Context, entry: Entry, time: Long, later: Boolean): Boolean {
        val manager = c.getSystemService(AlarmManager::class.java) ?: return false
        val pi = PendingIntent.getBroadcast(c, 0, alarmIntent(c, entry, later), PendingIntent.FLAG_IMMUTABLE)
        return runCatching {
            if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
                try {
                    manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
                    return true
                } catch (_: SecurityException) { /* Izin berubah saat memasang alarm. */ }
            }
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        }.isSuccess
    }

    private fun enabled(c: Context, e: Event) = prefs(c).getBoolean("global", true) &&
        if (e.weekly) prefs(c).getBoolean("weekly_enabled", true) else ActivityToneSettings.load(c).enabled

    private fun plan(c: Context, entry: Entry) {
        val e = entry.event
        val now = System.currentTimeMillis()
        val active = enabled(c, e)
        val next = if (active) ReminderTime.next(e.date, e.day, e.time, e.minutes ?: minutes(c, false),
            now, entry.fired) else null
        // Saat sinkronisasi sudah berjalan, pengingat yang jatuh tempo bisa
        // ditampilkan sekarang tanpa meminta wakeup kedua selama Doze.
        if (next != null && next.trigger == now && entry.snooze == 0L) {
            deliver(c, entry, next.start, now)
            return
        }
        val armed = when {
            next == null -> 0L
            set(c, entry, next.trigger, false) -> next.start
            else -> -1L
        }
        val later = if (active && entry.snooze > now - 60000 && set(c, entry, entry.snooze, true)) entry.snooze else 0
        cache(c).edit().putString(e.key, gson.toJson(entry.copy(armed = armed, snooze = later))).apply()
    }

    @Synchronized fun checkPermissions(c: Context) {
        val state = "${exact(c)}:${NotificationManagerCompat.from(c).areNotificationsEnabled()}"
        if (!prefs(c).getBoolean("alarm_identity_v2", false) ||
            cache(c).getString("permissions", null) != state) {
            restore(c)
            cache(c).edit().putString("permissions", state).apply()
        }
    }

    @Synchronized fun restore(c: Context, weekly: Boolean? = null, defaultsOnly: Boolean = false) {
        migrateAlarms(c)
        if (owner(c) == null) return
        cache(c).all.keys.filter { '/' in it }.forEach { key ->
            read(c, key)?.let {
                if (weekly != null && it.event.weekly != weekly) return@forEach
                if (defaultsOnly && it.event.minutes != null) return@forEach
                cancel(c, it, dismiss = !enabled(c, it.event))
                plan(c, it)
            }
        }
    }

    @Synchronized fun valid(c: Context, intent: Intent): Boolean {
        val key = intent.getStringExtra("key") ?: return false
        val entry = read(c, key) ?: return false
        return entry.version == intent.getStringExtra("version") && enabled(c, entry.event)
    }

    @Synchronized fun snooze(c: Context, intent: Intent, minutes: Int): Boolean {
        if (!valid(c, intent)) return false
        val key = intent.getStringExtra("key") ?: return false
        val entry = read(c, key) ?: return false
        val time = ReminderTime.snooze(System.currentTimeMillis(), minutes) ?: return false
        if (!set(c, entry, time, true)) return false
        cache(c).edit().putString(key, gson.toJson(entry.copy(snooze = time))).apply()
        NotificationManagerCompat.from(c).cancel(key, 1)
        return true
    }

    @Synchronized fun fire(c: Context, intent: Intent) {
        if (!valid(c, intent)) return
        val entry = read(c, intent.getStringExtra("key") ?: return) ?: return
        val later = intent.getBooleanExtra("later", false)
        val now = System.currentTimeMillis()
        val start = if (later) entry.fired else entry.armed
        if (later && entry.snooze !in 1..now) return
        if (!later && (start <= entry.fired || start - (entry.event.minutes ?: minutes(c, false)) * 60000L > now)) return
        if (later) {
            // Simpan state sebelum show membatalkan notifikasi aktif.
            cache(c).edit().putString(entry.event.key, gson.toJson(entry.copy(snooze = 0))).apply()
            show(c, entry.copy(snooze = 0), start)
        } else deliver(c, entry, start, now)
    }

    private fun deliver(c: Context, entry: Entry, start: Long, now: Long) {
        val shown = now < start + 60000 && show(c, entry, start)
        val next = entry.copy(fired = start, armed = 0)
        if (shown || now >= start) plan(c, next)
        else {
            // Izin dapat diberikan sebelum waktu mulai. Coba lagi hanya saat pemulihan.
            if (entry.event.weekly) {
                plan(c, next)
                val upcoming = read(c, entry.event.key) ?: return
                cache(c).edit().putString(entry.event.key, gson.toJson(upcoming.copy(fired = entry.fired))).apply()
            } else {
                cache(c).edit().putString(entry.event.key, gson.toJson(entry.copy(armed = 0))).apply()
            }
        }
    }

    private fun channel(c: Context, id: String, sound: Uri?, vibrate: Boolean, weekly: Boolean) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = c.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(id) != null) return
        val name = if (weekly) "Pengingat jadwal" else "Pengingat kegiatan"
        val channel = NotificationChannel(id, name, NotificationManager.IMPORTANCE_DEFAULT)
        channel.setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
        channel.enableVibration(vibrate)
        manager.createNotificationChannel(channel)
        val prefix = if (weekly) "planify_schedule_tone_" else "planify_activity_v2_"
        manager.notificationChannels.filter { it.id.startsWith(prefix) && it.id != id }
            .forEach { manager.deleteNotificationChannel(it.id) }
    }

    fun prepareActivityChannel(c: Context, settings: ActivityToneSettings.Settings) {
        val s = ActivityToneSettings.effectiveForPlayback(c, settings)
        channel(c, ActivityToneSettings.channelId(s),
            if (s.customSelected) s.customUri else ActivityToneSettings.defaultAlarmUri(c), s.vibrate, false)
    }

    @Synchronized fun test(c: Context, weekly: Boolean): Boolean {
        val e = Event(0, "Uji pengingat Planify", "", 0, null, if (weekly) null else "")
        return enabled(c, e) && show(c, Entry(e), System.currentTimeMillis())
    }

    private fun show(c: Context, entry: Entry, start: Long): Boolean = runCatching {
        val manager = NotificationManagerCompat.from(c)
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        if (!manager.areNotificationsEnabled()) return false
        val e = entry.event
        val activity = if (e.weekly) null else ActivityToneSettings.effectiveForPlayback(c, ActivityToneSettings.load(c))
        val tone = if (e.weekly) ScheduleToneSettings.selected(c) else null
        val vibrate = activity?.vibrate ?: prefs(c).getBoolean("weekly_vibrate", true)
        val id = if (activity != null) ActivityToneSettings.channelId(activity)
            else ScheduleToneSettings.channelId(c, requireNotNull(tone)) + "_$vibrate"
        val sound = tone?.uri ?: if (activity?.customSelected == true) activity.customUri else ActivityToneSettings.defaultAlarmUri(c)
        channel(c, id, sound, vibrate, e.weekly)
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(id)?.importance == 0) return false
        val delta = start - System.currentTimeMillis()
        val left = if (delta <= -60000L) -1L else (delta + 59999) / 60000
        val timing = when {
            left > 0 -> "$left menit lagi"
            left == 0L -> "Mulai sekarang"
            else -> "Sudah dimulai"
        }
        val body = if (e.id == 0L) "Pengingat ${if (e.weekly) "jadwal" else "kegiatan"} aktif."
            else listOfNotNull("${e.date ?: e.day} · ${e.time}", timing, e.info).joinToString(" · ")
        val builder = NotificationCompat.Builder(c, id).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(e.title).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true).setSound(sound).setWhen(start)
        if (vibrate) builder.setVibrate(longArrayOf(0, 250, 120, 250))
        fun action(name: String): PendingIntent {
            val target = when {
                name != "open" -> ReminderAction::class.java
                e.weekly -> AktivitasJadwal::class.java
                else -> AktivitasDetailKegiatan::class.java
            }
            val intent = Intent(c, target).setData(Uri.parse("planify://action/${entry.version}/$name"))
                .putExtra("key", e.key).putExtra("version", entry.version).putExtra("action", name)
                .putExtra("hari", e.day).putExtra("jadwal_id", e.id).putExtra("kegiatan_id", e.id)
            return PendingIntent.getActivity(c, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        }
        if (e.id > 0) {
            builder.setContentIntent(action("open"))
            if (!e.weekly) builder.addAction(0, "Tandai Selesai", action("done"))
            builder.addAction(0, "Ingatkan Lagi", action("later"))
            builder.addAction(0, "Buka Detail", action("open"))
        }
        manager.notify(e.key, 1, builder.build())
    }.isSuccess
}
