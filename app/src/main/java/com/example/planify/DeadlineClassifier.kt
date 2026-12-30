package com.example.planify

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Classifies and orders activity deadlines using the supplied local time zone and clock.
 * The explicit clock/time-zone parameters make category boundaries deterministic in unit tests.
 */
internal object DeadlineClassifier {
    fun parseDeadline(
        date: String?,
        time: String?,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        val cleanDate = date?.trim()?.takeIf(String::isNotEmpty) ?: return null
        if (parseStrict(cleanDate, "yyyy-MM-dd", timeZone) == null) return null

        val cleanTime = time?.trim()?.take(5).orEmpty()
        if (cleanTime.isNotEmpty()) {
            parseStrict("$cleanDate $cleanTime", "yyyy-MM-dd HH:mm", timeZone)?.let { return it.time }
        }

        val parsedDate = parseStrict(cleanDate, "yyyy-MM-dd", timeZone) ?: return null
        return Calendar.getInstance(timeZone).apply {
            this.time = parsedDate
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    fun label(
        deadlineMillis: Long?,
        completed: Boolean,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val deadline = deadlineMillis ?: return "Tanpa Deadline"
        if (deadline < nowMillis) return if (completed) "" else "Terlambat"

        val daysAhead = daysAhead(deadline, nowMillis, timeZone)
        return when (daysAhead) {
            0 -> "Hari ini"
            1 -> "Besok"
            else -> "$daysAhead Hari Lagi"
        }
    }

    fun group(
        deadlineMillis: Long?,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        val deadline = deadlineMillis ?: return Int.MAX_VALUE
        if (deadline < nowMillis) return 0
        return daysAhead(deadline, nowMillis, timeZone) + 1
    }

    fun sort(
        activities: List<ModelKegiatan>,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<ModelKegiatan> {
        val unfinished = activities.filterNot { it.sudahSelesai }.sortedWith(
            compareBy<ModelKegiatan> { group(it.deadlineMillis, nowMillis, timeZone) }
                .thenBy { it.deadlineMillis ?: Long.MAX_VALUE }
                .thenBy { it.idKegiatan.toLongOrNull() ?: Long.MAX_VALUE }
        )
        val completed = activities.filter { it.sudahSelesai }.sortedWith(
            compareByDescending<ModelKegiatan> { it.diperbaruiMillis ?: Long.MIN_VALUE }
                .thenByDescending { it.idKegiatan.toLongOrNull() ?: Long.MIN_VALUE }
        )
        return unfinished + completed
    }

    private fun daysAhead(deadlineMillis: Long, nowMillis: Long, timeZone: TimeZone): Int {
        val today = startOfDay(nowMillis, timeZone)
        val deadlineDay = startOfDay(deadlineMillis, timeZone)
        if (deadlineDay.before(today)) return 0

        val cursor = today.clone() as Calendar
        var difference = 0
        while (cursor.timeInMillis < deadlineDay.timeInMillis) {
            cursor.add(Calendar.DAY_OF_MONTH, 1)
            difference++
        }
        return difference
    }

    private fun startOfDay(timeMillis: Long, timeZone: TimeZone): Calendar =
        Calendar.getInstance(timeZone).apply {
            this.timeInMillis = timeMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

    private fun parseStrict(value: String, pattern: String, timeZone: TimeZone): Date? {
        val formatter = SimpleDateFormat(pattern, Locale.ROOT).apply {
            isLenient = false
            this.timeZone = timeZone
        }
        val position = ParsePosition(0)
        val parsed = formatter.parse(value, position) ?: return null
        return parsed.takeIf { position.index == value.length }
    }
}
