package com.example.planify

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.planify.data.PlanifyRepository
import com.example.planify.inti.jaringan.JadwalRequest
import com.example.planify.inti.jaringan.KegiatanRequest
import com.example.planify.inti.notifikasi.ReminderAction
import com.example.planify.inti.notifikasi.ReminderScheduler
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith
import java.text.SimpleDateFormat
import java.util.*

/** Memerlukan persetujuan eksplisit dan sesi aktif pada Laragon lokal. */
@RunWith(AndroidJUnit4::class)
class ReminderCrudTest {
    @Test fun temporaryReminders() {
        val args = InstrumentationRegistry.getArguments()
        Assume.assumeTrue(args.getString("allowTemporaryCrud") == "yes")
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val session = SessionManager(app)
        check(session.getToken() != null)
        val repo = PlanifyRepository(session)
        val index = app.getSharedPreferences("reminder_index", 0)
        val prefix = "Planify QA " + UUID.randomUUID().toString()
        val ids = mutableListOf<Long>()
        var schedule: Long? = null
        val date = Date(System.currentTimeMillis() + 7200000L)
        fun format(pattern: String) = SimpleDateFormat(pattern, Locale.ROOT).format(date)
        val request = KegiatanRequest(prefix, "", format("yyyy-MM-dd"), format("HH:mm"),
            "Akademik", "Sedang", pengingatMenit = 5)
        fun version(key: String) = JSONObject(requireNotNull(index.getString(key, null))).getString("version")
        runBlocking {
            repo.getKegiatan()
            repo.getJadwal()
            try {
                val first = repo.createKegiatan(request).id.also { ids.add(it) }
                val second = repo.createKegiatan(request.copy(judul = "$prefix B")).id.also { ids.add(it) }
                val key = "k/$first/"
                val before = version(key)
                assertNotEquals(before, version("k/$second/"))
                repo.getKegiatan()
                assertEquals(before, version(key))
                val changed = repo.updateKegiatan(first, request.copy(pengingatMenit = 15))
                assertEquals(15, changed.pengingatMenit)
                assertNotEquals(before, version(key))
                val action = Intent(app, ReminderAction::class.java).putExtra("key", key)
                    .putExtra("version", version(key)).putExtra("kegiatan_id", first)
                assertTrue(ReminderScheduler.snooze(app, action, 5))
                ActivityScenario.launch<ReminderAction>(action.putExtra("action", "done")).use {
                    withTimeout(15000) { while (index.contains(key)) delay(100) }
                }
                assertEquals("Selesai", repo.getKegiatan(first).status)
                assertFalse(ReminderScheduler.valid(app, action))
                repo.updateKegiatanStatus(first, "Pending")
                assertTrue(index.contains(key))
                val weekly = JadwalRequest(prefix, hari = "Senin", hariHari = listOf("Senin", "Rabu"),
                    jamMulai = format("HH:mm"), pengingatAktif = true, pengingatMenit = 10)
                val id = repo.createJadwal(weekly).id.also { schedule = it }
                assertTrue(index.contains("j/$id/Senin") && index.contains("j/$id/Rabu"))
                repo.updateJadwal(id, weekly.copy(hari = "Rabu", hariHari = listOf("Rabu"), pengingatMenit = 15))
                assertFalse(index.contains("j/$id/Senin"))
                assertEquals(15, repo.getJadwal(id).pengingatMenit)
            } finally {
                val failures = mutableListOf<Throwable>()
                schedule?.let { id ->
                    runCatching { repo.deleteJadwal(id) }.onFailure { failures.add(it) }
                }
                ids.forEach { id ->
                    runCatching { repo.deleteKegiatan(id) }.onFailure { failures.add(it) }
                }
                check(failures.isEmpty()) { "Periksa sisa item dengan judul $prefix" }
            }
            assertTrue(repo.getKegiatan().none { it.id in ids })
            assertTrue(repo.getJadwal().none { it.id == schedule })
            assertTrue(ids.none { index.contains("k/$it/") })
            assertTrue(index.all.keys.none { it.startsWith("j/$schedule/") })
        }
    }
}
