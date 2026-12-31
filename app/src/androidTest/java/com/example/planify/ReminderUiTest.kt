package com.example.planify

import android.app.NotificationManager
import android.widget.Button
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.planify.inti.notifikasi.ReminderScheduler
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderUiTest {
    @Test fun settingsAndTestNotifications() {
        val instrument = InstrumentationRegistry.getInstrumentation()
        val app = instrument.targetContext
        val manager = requireNotNull(app.getSystemService(NotificationManager::class.java))
        val tags = listOf("k/0/", "j/0/")
        try {
            ActivityScenario.launch(AktivitasPengaturanNotifikasi::class.java).use { screen ->
                screen.onActivity { activity ->
                    listOf(R.id.globalEnabled, R.id.weeklyEnabled, R.id.weeklyVibrate,
                        R.id.activityMinutes, R.id.weeklyMinutes, R.id.notificationPermission,
                        R.id.alarmPermission).forEach { id ->
                        val view = activity.findViewById<android.widget.TextView>(id)
                        assertTrue(view.isShown && view.text.isNotBlank())
                    }
                    assertTrue(activity.findViewById<Button>(R.id.testActivity).performClick())
                    assertTrue(activity.findViewById<Button>(R.id.testWeekly).performClick())
                }
                repeat(50) {
                    if (manager.activeNotifications.map { it.tag }.containsAll(tags)) return@use
                    Thread.sleep(100)
                }
                throw AssertionError("Periksa izin dan sakelar kedua pengingat sebelum pengujian.")
            }
            ActivityScenario.launch(AktivitasNotifikasiKegiatan::class.java).use { screen ->
                screen.onActivity { assertTrue(it.findViewById<android.view.View>(R.id.switchGetar).isShown) }
            }
            ActivityScenario.launch(AktivitasNotifikasiJadwal::class.java).use { screen ->
                screen.onActivity { assertTrue(it.window.decorView.isShown) }
            }
        } finally {
            tags.forEach { manager.cancel(it, 1) }
            ReminderScheduler.restore(app)
        }
    }
}
