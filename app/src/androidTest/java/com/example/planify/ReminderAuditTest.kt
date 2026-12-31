package com.example.planify

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.planify.data.ApiHttpFailure
import com.example.planify.inti.jaringan.JadwalDto
import com.example.planify.inti.jaringan.KegiatanDto
import com.example.planify.inti.notifikasi.ReminderReceiver
import com.example.planify.inti.notifikasi.ReminderScheduler as alarms
import com.example.planify.inti.notifikasi.ReminderSync
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.text.SimpleDateFormat
import java.util.Locale

/** Jalankan dengan -PplanifyAudit=true. Jangan mengganti sesi instalasi harian. */
@RunWith(AndroidJUnit4::class)
class ReminderAuditTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val index get() = app.getSharedPreferences("reminder_index", Context.MODE_PRIVATE)
    private val notifications get() = requireNotNull(app.getSystemService(NotificationManager::class.java))
    private val owner get() = requireNotNull(alarms.owner(app))

    @Before fun start() {
        Assume.assumeTrue(app.packageName == "com.example.planify.audit")
        alarms.reset(app, true)
    }

    @After fun finish() {
        if (app.packageName == "com.example.planify.audit") alarms.reset(app, false)
    }

    private fun activity(id: Long, offset: Int = 30): KegiatanDto {
        val date = java.util.Date(System.currentTimeMillis() + offset * 60000L)
        fun format(pattern: String) = SimpleDateFormat(pattern, Locale.ROOT).format(date)
        return KegiatanDto(id, "Uji alarm $id", tanggal = format("yyyy-MM-dd"),
            waktu = format("HH:mm"), pengingatMenit = 5)
    }

    private fun entry(key: String) = JSONObject(requireNotNull(index.getString(key, null)))
    private fun action(key: String) = Intent().putExtra("key", key)
        .putExtra("version", entry(key).getString("version"))

    private fun alarm(version: String, later: Boolean = false) = PendingIntent.getBroadcast(app, 0,
        Intent(app, ReminderReceiver::class.java).setData(Uri.parse("planify://alarm/$version/$later")),
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)

    @Test fun createEditFinishReopenDeleteAndRejectOldBroadcast() {
        val original = activity(71)
        val key = "k/71/"
        fun save(item: KegiatanDto) = alarms.sync(app, owner, false, item.id, listOf(item))
        save(original)
        val first = action(key)
        val version = first.getStringExtra("version")!!
        assertNotNull(alarm(version))
        save(original)
        assertEquals(version, entry(key).getString("version"))
        save(activity(71, 50))
        assertFalse(alarms.valid(app, first))
        assertNull(alarm(version))
        val updated = action(key)
        assertTrue(alarms.snooze(app, updated, 5))
        val edited = updated.getStringExtra("version")!!
        assertNotNull(alarm(edited, true))
        save(original.copy(status = "Selesai"))
        assertFalse(index.contains(key))
        assertNull(alarm(edited, true))
        assertNull(alarm(edited))
        save(original)
        val reopened = entry(key).getString("version")
        assertNotNull(alarm(reopened))
        alarms.sync(app, owner, false, 71, emptyList<Any>())
        assertNull(alarm(reopened))
        assertFalse(index.contains(key))
    }

    @Test fun multiDayScheduleAndFullReconciliation() {
        val item = JadwalDto(83, "Uji mingguan", hari = "Senin", hariHari = listOf("Senin","Kamis"),
            jamMulai = "00:02", pengingatAktif = 1, pengingatMenit = 10)
        alarms.sync(app, owner, true, 83, listOf(item))
        val monday = entry("j/83/Senin").getString("version")
        val thursday = entry("j/83/Kamis").getString("version")
        alarms.sync(app, owner, true, 83, listOf(item.copy(hariHari = listOf("Kamis"))))
        assertNull(alarm(monday))
        assertEquals(thursday, entry("j/83/Kamis").getString("version"))
        alarms.restore(app)
        assertNotNull(alarm(thursday))
        alarms.sync(app, owner, true, null, emptyList<Any>())
        assertNull(alarm(thursday))
        assertFalse(index.contains("j/83/Kamis"))
    }

    @Test fun sessionIsolationAndRetryPolicy() {
        val previous = owner
        val rows = listOf(activity(72))
        alarms.sync(app, previous, false, null, rows)
        val intent = action("k/72/")
        alarms.reset(app, false)
        assertNull(alarms.owner(app))
        assertNull(alarm(intent.getStringExtra("version")!!))
        alarms.reset(app, true)
        alarms.sync(app, previous, false, null, rows)
        assertFalse(index.contains("k/72/"))
        assertFalse(alarms.valid(app, intent))
        assertTrue(ReminderSync.retryable(java.io.IOException()))
        assertTrue(ReminderSync.retryable(ApiHttpFailure(503)))
        assertFalse(ReminderSync.retryable(ApiHttpFailure(401)))
        assertFalse(ReminderSync.retryable(ApiHttpFailure(422)))
    }

    @Test fun simultaneousRemindersAndSnooze() {
        Assume.assumeTrue(notifications.areNotificationsEnabled())
        val first = activity(81, 4)
        val rows = listOf(first, first.copy(id = 82, judul = "Uji kedua"))
        val keys = listOf("k/81/", "k/82/")
        alarms.sync(app, owner, false, null, rows)
        val deadline = android.os.SystemClock.elapsedRealtime() + 65000
        while (android.os.SystemClock.elapsedRealtime() < deadline &&
            !notifications.activeNotifications.map { it.tag }.containsAll(keys)) Thread.sleep(250)
        val active = notifications.activeNotifications.filter { it.tag in keys }
        assertEquals(2, active.size)
        assertNotEquals(active.first().notification.contentIntent, active.last().notification.contentIntent)
        assertEquals(3, active.first().notification.actions.size)
        val intent = action(keys.first())
        for (minutes in listOf(5,10,15)) {
            val now = System.currentTimeMillis()
            assertTrue(alarms.snooze(app, intent, minutes))
            assertTrue(kotlin.math.abs(now + 60000L * minutes - entry(keys.first()).getLong("snooze")) < 2000L)
        }
        assertFalse(alarms.snooze(app, intent, 99))
        alarms.sync(app, owner, false, null, emptyList<Any>())
        assertNull(alarm(intent.getStringExtra("version")!!, true))
    }

    private fun awaitAlarm(id: Long, timeout: Long = 35000) {
        val end = android.os.SystemClock.elapsedRealtime() + timeout
        while (android.os.SystemClock.elapsedRealtime() < end) {
            if (notifications.activeNotifications.any { it.tag == "k/$id/" }) return
            Thread.sleep(250)
        }
        fail("Notifikasi $id tidak diterima dalam $timeout ms")
    }

    @Test fun foregroundThenBackground() {
        ActivityScenario.launch(AktivitasPengaturanNotifikasi::class.java).use { screen ->
            alarms.sync(app, owner, false, 91, listOf(activity(91, 4)))
            awaitAlarm(91)
            screen.onActivity { assertTrue(it.moveTaskToBack(true)) }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            alarms.sync(app, owner, false, 92, listOf(activity(92, 4)))
            awaitAlarm(92)
        }
    }

    @Test fun removedTask() {
        ActivityScenario.launch(AktivitasPengaturanNotifikasi::class.java).use { screen ->
            alarms.sync(app, owner, false, 93, listOf(activity(93, 6)))
            screen.onActivity { it.finishAndRemoveTask() }
            awaitAlarm(93, 95000)
        }
    }

    @Test fun powerMode() {
        val mode = InstrumentationRegistry.getArguments().getString("auditPower")
        Assume.assumeTrue(mode == "idle" || mode == "saver")
        val power = requireNotNull(app.getSystemService(android.os.PowerManager::class.java))
        fun enabled() = if (mode == "idle") power.isDeviceIdleMode else power.isPowerSaveMode
        assertTrue("Mode $mode belum aktif", enabled())
        alarms.sync(app, owner, false, 94, listOf(activity(94, 4)))
        awaitAlarm(94)
        assertTrue("Mode $mode berakhir sebelum verifikasi", enabled())
    }

    @Test fun futureInDoze() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("auditPower") == "idle")
        val power = requireNotNull(app.getSystemService(android.os.PowerManager::class.java))
        assertTrue(power.isDeviceIdleMode)
        alarms.sync(app, owner, false, 96, listOf(activity(96, 6)))
        awaitAlarm(96, 95000)
        assertTrue(power.isDeviceIdleMode)
    }

    @Test fun snoozeDelivery() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("waitSnooze") == "yes")
        ActivityScenario.launch(AktivitasPengaturanNotifikasi::class.java).use { screen ->
            alarms.sync(app, owner, false, 95, listOf(activity(95, 4)))
            awaitAlarm(95)
            val original = notifications.activeNotifications.single { it.tag == "k/95/" }
            val notification = original.notification
            val later = notification.actions.single { it.title.toString() == "Ingatkan Lagi" }
            val start = android.os.SystemClock.elapsedRealtime()
            screen.onActivity { later.actionIntent.send() }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("5 menit"))
                .perform(androidx.test.espresso.action.ViewActions.click())
            assertTrue(entry("k/95/").getLong("snooze") > System.currentTimeMillis())
            val timeout = start + 345000
            while (android.os.SystemClock.elapsedRealtime() < timeout) {
                if (entry("k/95/").getLong("snooze") == 0L &&
                    android.os.SystemClock.elapsedRealtime() >= start + 299000 &&
                    notifications.activeNotifications.any { it.tag == "k/95/" && it.postTime > original.postTime }) return
                Thread.sleep(1000)
            }
            fail("Alarm tunda belum muncul dalam rentang pengujian")
        }
    }

    @Test fun backClosesDropdownFirst() {
        ActivityScenario.launch(AktivitasInformasiPribadi::class.java).use { screen ->
            screen.onActivity { activity ->
                activity.findViewById<View>(R.id.layoutDropdownStatus).performClick()
                val menu = activity.findViewById<View>(R.id.kartuDaftarStatus)
                assertEquals(View.VISIBLE, menu.visibility)
                activity.onBackPressedDispatcher.onBackPressed()
                assertEquals(View.GONE, menu.visibility)
                assertFalse(activity.isFinishing)
                activity.onBackPressedDispatcher.onBackPressed()
            }
            // Android menyelesaikan navigasi setelah callback main thread kembali.
            val deadline = android.os.SystemClock.elapsedRealtime() + 5000
            while (screen.state != androidx.lifecycle.Lifecycle.State.DESTROYED &&
                android.os.SystemClock.elapsedRealtime() < deadline) Thread.sleep(100)
            assertEquals(androidx.lifecycle.Lifecycle.State.DESTROYED, screen.state)
        }
    }
}
