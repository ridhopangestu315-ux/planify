package com.example.planify.inti.notifikasi

import com.example.planify.inti.jaringan.KegiatanDto
import com.example.planify.inti.jaringan.JadwalDto
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

internal data class Event(
    val id: Long, val title: String, val time: String, val minutes: Int?,
    val info: String?, val date: String? = null, val day: String = ""
) {
    val weekly get() = date == null
    val key get() = if (weekly) "j/$id/$day" else "k/$id/"
}

internal fun reminderEvents(row: Any?): List<Event> = when (row) {
    is KegiatanDto -> if (row.status == "Pending" && row.pengingatAktif != 0 &&
        !row.tanggal.isNullOrBlank() && !row.waktu.isNullOrBlank()) {
        listOf(Event(row.id, row.judul, row.waktu.take(5), row.pengingatMenit,
            "Prioritas ${row.prioritas}", row.tanggal))
    } else emptyList()
    is JadwalDto -> if (row.pengingatAktif != 0) {
        row.hariAktif.filter { it in ReminderTime.days }.map { day ->
            Event(row.id, row.namaJadwal, row.jamMulai.take(5), row.pengingatMenit, row.keterangan, day = day)
        }
    } else emptyList()
    else -> emptyList()
}

internal data class Occurrence(val start: Long, val trigger: Long)

internal object ReminderTime {
    val days = listOf("Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")

    fun snooze(now: Long, minutes: Int): Long? = when (minutes) {
        5, 10, 15 -> now + minutes * 60000L
        else -> null
    }

    fun next(date: String?, day: String, time: String, minutes: Int, now: Long, delivered: Long): Occurrence? {
        if (minutes !in 0..1440 || !time.matches(Regex("([01][0-9]|2[0-3]):[0-5][0-9]"))) return null
        val target = Calendar.getInstance().apply { timeInMillis = now }
        if (date != null) {
            val format = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).apply { isLenient = false }
            target.time = runCatching { format.parse("$date $time") }.getOrNull() ?: return null
            if (delivered > 0 || target.timeInMillis + 60000 <= now) return null
        } else {
            val index = days.indexOf(day)
            if (index < 0) return null
            target.add(Calendar.DATE, (index + 8 - target.get(Calendar.DAY_OF_WEEK)) % 7)
            target.set(Calendar.HOUR_OF_DAY, time.take(2).toInt())
            target.set(Calendar.MINUTE, time.takeLast(2).toInt())
            target.set(Calendar.SECOND, 0)
            target.set(Calendar.MILLISECOND, 0)
            // Satu hari yang sama hanya memiliki satu kejadian per minggu,
            // termasuk setelah berpindah zona waktu.
            while (target.timeInMillis + 60000 <= now || target.timeInMillis <= delivered + 2 * 86400000L) {
                target.add(Calendar.DATE, 7)
            }
        }
        val start = target.timeInMillis
        return Occurrence(start, maxOf(now, start - minutes * 60000L))
    }
}
