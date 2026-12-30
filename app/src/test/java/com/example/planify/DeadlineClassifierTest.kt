package com.example.planify

import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class DeadlineClassifierTest {
    private val zone = TimeZone.getTimeZone("Asia/Jakarta")
    private val now = localMillis("2026-12-26 12:00")

    @Test
    fun classifiesAllDeadlineLabelsAtFixedLocalTime() {
        assertEquals("Terlambat", label("2026-12-25", "10:00"))
        assertEquals("Hari ini", label("2026-12-26", "23:00"))
        assertEquals("Besok", label("2026-12-27", "09:00"))
        assertEquals("2 Hari Lagi", label("2026-12-28", "09:00"))
        assertEquals("3 Hari Lagi", label("2026-12-29", "09:00"))
        assertEquals("4 Hari Lagi", label("2026-12-30", "09:00"))
        assertEquals("5 Hari Lagi", label("2026-12-31", "09:00"))
        assertEquals("8 Hari Lagi", label("2027-01-03", "09:00"))
        assertEquals("Tanpa Deadline", DeadlineClassifier.label(null, false, now, zone))
        assertEquals("Tanpa Deadline", DeadlineClassifier.label(DeadlineClassifier.parseDeadline("", null, zone), false, now, zone))
    }

    @Test
    fun deadlineEqualToNowIsNotLateAndCompletedPastDeadlineIsNotLate() {
        val dueNow = DeadlineClassifier.parseDeadline("2026-12-26", "12:00", zone)
        assertEquals("Hari ini", DeadlineClassifier.label(dueNow, false, now, zone))

        val past = DeadlineClassifier.parseDeadline("2026-12-25", "10:00", zone)
        assertEquals("", DeadlineClassifier.label(past, true, now, zone))
    }

    @Test
    fun sortsDeadlineGroupsAndKeepsCompletedActivitiesLast() {
        val activities = listOf(
            activity("7", "2026-12-25", "08:00", completed = true, updatedAt = 100L),
            activity("5", "2026-12-28", "09:00"),
            activity("6", null, null),
            activity("8", "2026-12-29", "09:00"),
            activity("9", "2026-12-30", "09:00"),
            activity("10", "2026-12-31", "09:00"),
            activity("3", "2026-12-27", "09:00"),
            activity("1", "2026-12-25", "10:00"),
            activity("4", "2026-12-26", "23:00"),
            activity("2", "2026-12-25", "09:00")
        )

        val orderedIds = DeadlineClassifier.sort(activities, now, zone).map { it.idKegiatan }
        assertEquals(listOf("2", "1", "4", "3", "5", "8", "9", "10", "6", "7"), orderedIds)
    }

    private fun label(date: String, time: String): String {
        val deadline = DeadlineClassifier.parseDeadline(date, time, zone)
        return DeadlineClassifier.label(deadline, completed = false, nowMillis = now, timeZone = zone)
    }

    private fun activity(
        id: String,
        date: String?,
        time: String?,
        completed: Boolean = false,
        updatedAt: Long? = null
    ) = ModelKegiatan(
        idKegiatan = id,
        namaKegiatan = "Kegiatan $id",
        deskripsiKegiatan = "",
        tanggalKegiatan = date ?: "Tanpa Deadline",
        statusKegiatan = if (completed) "Selesai" else "Belum Selesai",
        sudahSelesai = completed,
        waktuKegiatan = time.orEmpty(),
        deadlineMillis = date?.let { DeadlineClassifier.parseDeadline(it, time, zone) },
        diperbaruiMillis = updatedAt
    )

    private fun localMillis(value: String): Long =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).apply {
            isLenient = false
            timeZone = zone
        }.parse(value)!!.time
}
