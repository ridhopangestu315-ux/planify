package com.example.planify

import com.example.planify.inti.notifikasi.ReminderTime
import com.example.planify.inti.notifikasi.reminderEvents
import com.example.planify.inti.jaringan.KegiatanDto
import com.example.planify.inti.jaringan.JadwalDto
import org.junit.Assert.*
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class ReminderTimeTest {
    private fun at(text: String) = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).parse(text)!!.time
    private val now = at("2026-12-31 09:55")
    private fun activity(minutes: Int, fired: Long = 0) =
        ReminderTime.next("2026-12-31", "", "10:00", minutes, now, fired)

    @Test fun lateReminderFiresImmediatelyOnce() {
        val first = activity(10)!!
        assertEquals(now, first.trigger)
        assertNull(activity(10, first.start))
    }

    @Test fun exactStart() {
        assertEquals(at("2026-12-31 10:00"), activity(0)!!.trigger)
    }

    @Test fun pastAndInvalidAreSkipped() {
        assertNull(ReminderTime.next("2026-12-31", "", "09:54", 0, now, 0))
        assertNull(ReminderTime.next("2026-02-29", "", "12:00", 0, now, 0))
        assertNull(ReminderTime.next(null, "Senin", "24:00", 0, now, 0))
        assertNull(activity(-1))
        assertNull(activity(1441))
    }

    @Test fun crossYearAndMidnight() {
        assertEquals(at("2026-12-31 23:50"),
            ReminderTime.next("2027-01-01", "", "00:05", 15, now, 0)!!.trigger)
    }

    @Test fun selectedDaysAndWeeklyRearm() {
        fun weekly(day: String, fired: Long = 0) = ReminderTime.next(null, day, "10:00", 10, now, fired)!!
        val first = weekly("Kamis")
        assertEquals(now, first.trigger)
        assertEquals(at("2027-01-07 09:50"), weekly("Kamis", first.start).trigger)
        assertEquals(at("2027-01-03 09:50"), weekly("Minggu").trigger)
        assertEquals(at("2027-01-04 09:50"), weekly("Senin").trigger)
    }

    @Test fun sameOccurrenceAfterTimezoneChange() {
        val previousZone = at("2026-12-31 09:00")
        assertNull(activity(10, previousZone))
        val next = ReminderTime.next(null, "Kamis", "10:00", 10, now, previousZone)!!
        assertEquals(at("2027-01-07 10:00"), next.start)
    }

    @Test fun weeklyOneDayBefore() {
        val result = ReminderTime.next(null, "Sabtu", "07:30", 1440, now, 0)!!
        assertEquals(at("2027-01-01 07:30"), result.trigger)
    }

    @Test fun eachDayIsRearmedOnceEvenAtMidnight() {
        val sunday = at("2027-01-03 23:58")
        val next = ReminderTime.next(null, "Senin", "00:02", 10, sunday, 0)!!
        assertEquals(sunday, next.trigger)
        assertEquals(at("2027-01-04 00:02"), next.start)
        assertEquals(at("2027-01-10 23:52"),
            ReminderTime.next(null, "Senin", "00:02", 10, sunday, next.start)!!.trigger)
    }

    @Test fun timezoneRecomputesTheLocalStart() {
        val previous = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Jakarta"))
            val first = ReminderTime.next("2027-01-03", "", "12:00", 5, now, 0)!!
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Makassar"))
            val next = ReminderTime.next("2027-01-03", "", "12:00", 5, now, 0)!!
            assertEquals(3600000L, first.trigger - next.trigger)
            assertNull(ReminderTime.next("2027-01-03", "", "12:00", 5, now, first.start))
        } finally {
            java.util.TimeZone.setDefault(previous)
        }
    }

    @Test fun clockRollbackCannotRepeatDeliveredOccurrence() {
        val first = activity(5)!!
        assertNull(ReminderTime.next("2026-12-31", "", "10:00", 5, now - 3600000, first.start))
        assertNull(ReminderTime.next("2026-12-31", "", "10:00", 5, now + 3600000, 0))
    }

    @Test fun leapYearAndAllSevenDays() {
        assertEquals(at("2028-02-29 23:50"),
            ReminderTime.next("2028-03-01", "", "00:05", 15, now, 0)!!.trigger)
        val starts = ReminderTime.days.map { ReminderTime.next(null, it, "10:00", 0, now, 0)!!.start }
        assertEquals(7, starts.distinct().size)
        assertNull(ReminderTime.next(null, "Tidak ada", "08:00", 10, now, 0))
    }

    @Test fun simultaneousActivitiesStayDistinctAndIgnoreUnrelatedEdits() {
        val row = KegiatanDto(8, "A", tanggal = "2027-01-01", waktu = "10:00:00")
        val event = reminderEvents(row).single()
        assertEquals(event, reminderEvents(row.copy(jumlahLampiran = 2)).single())
        assertNotEquals(event.key, reminderEvents(row.copy(id = 9)).single().key)
        assertNotEquals(event, reminderEvents(row.copy(waktu = "11:00")).single())
        assertTrue(reminderEvents(row.copy(status = "Selesai")).isEmpty())
        assertTrue(reminderEvents(row.copy(pengingatAktif = 0)).isEmpty())
        assertTrue(reminderEvents(row.copy(waktu = null)).isEmpty())
        assertEquals(event, reminderEvents(row.copy(status = "Pending")).single())
    }

    @Test fun weeklyKeysPreserveOnlyRemainingDays() {
        val row = JadwalDto(8, "A", hari = "Senin", jamMulai = "00:02", pengingatAktif = 1,
            hariHari = listOf("Senin", "Kamis", "Senin"))
        val events = reminderEvents(row)
        assertEquals(setOf("j/8/Senin", "j/8/Kamis"), events.map { it.key }.toSet())
        assertEquals(2, events.size)
        assertEquals(listOf(events.last()), reminderEvents(row.copy(hariHari = listOf("Kamis"))))
        assertEquals(7, reminderEvents(row.copy(hari = "Setiap Hari", hariHari = null)).size)
        assertTrue(reminderEvents(row.copy(pengingatAktif = 0)).isEmpty())
    }

    @Test fun snoozeOptionsCrossMidnight() {
        val before = at("2026-12-31 23:58")
        assertEquals(at("2027-01-01 00:03"), ReminderTime.snooze(before, 5))
        assertEquals(at("2027-01-01 00:08"), ReminderTime.snooze(before, 10))
        assertEquals(at("2027-01-01 00:13"), ReminderTime.snooze(before, 15))
        assertNull(ReminderTime.snooze(before, 0))
        assertNull(ReminderTime.snooze(before, 20))
    }
}
