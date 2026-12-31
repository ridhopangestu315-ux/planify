package com.example.planify.inti.notifikasi

import android.app.AlarmManager
import android.content.*
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.work.*
import com.example.planify.data.PlanifyRepository
import com.example.planify.data.ApiHttpFailure
import com.example.planify.inti.sesi.SessionManager
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (intent.data?.host == "alarm") ReminderScheduler.fire(context, intent)
                else if (intent.action != null) {
                    SessionManager(context)
                    if (intent.action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED) {
                        ReminderScheduler.checkPermissions(context)
                    } else ReminderScheduler.restore(context)
                    if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                        ReminderSync.enqueue(context, false)
                        ReminderSync.enqueue(context, true)
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                android.util.Log.e("PlanifyReminder", "Pemrosesan alarm gagal", error)
            } finally {
                pending.finish()
            }
        }
    }
}

class ReminderSync(c: Context, params: WorkerParameters) : CoroutineWorker(c, params) {
    override suspend fun doWork(): Result {
        val session = SessionManager(applicationContext)
        val owner = inputData.getString("owner") ?: return Result.failure()
        val weekly = inputData.getBoolean("weekly", false)
        if (owner != ReminderScheduler.owner(applicationContext)) return Result.success()
        val repo = PlanifyRepository(session)
        return try {
            repo.retryReminders(weekly, owner, inputData.getLong("revision", -1))
            Result.success()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            if (runAttemptCount < 4 && retryable(error)) Result.retry() else Result.failure()
        }
    }

    companion object {
        fun retryable(error: Exception) = error is java.io.IOException ||
            (error is ApiHttpFailure && (error.statusCode in listOf(408, 429) || error.statusCode in 500..599))

        fun enqueue(c: Context, weekly: Boolean) {
            val owner = ReminderScheduler.owner(c) ?: return
            val request = OneTimeWorkRequestBuilder<ReminderSync>()
                .setInputData(workDataOf("owner" to owner, "weekly" to weekly,
                    "revision" to ReminderScheduler.revision(c, weekly)))
                .setInitialDelay(30, TimeUnit.SECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(c).enqueueUniqueWork("sync-$owner-$weekly", ExistingWorkPolicy.KEEP, request)
        }
    }
}

class ReminderAction : AppCompatActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val repo = PlanifyRepository(SessionManager(this))
        if (!ReminderScheduler.valid(this, intent)) return finish()
        if (intent.getStringExtra("action") == "done") {
            lifecycleScope.launch {
                try {
                    repo.updateKegiatanStatus(intent.getLongExtra("kegiatan_id", -1), "Selesai")
                    message("Kegiatan selesai.")
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    message("Status belum terkonfirmasi. Periksa koneksi dan coba lagi.")
                }
            }
        } else {
            AlertDialog.Builder(this).setTitle("Ingatkan lagi")
                .setItems(arrayOf("5 menit", "10 menit", "15 menit")) { _, i ->
                    val ok = ReminderScheduler.snooze(this, intent, (i + 1) * 5)
                    message(if (ok) "Pengingat dijadwalkan." else "Pengingat tidak tersedia.")
                }.setOnCancelListener { finish() }.show()
        }
    }

    private fun message(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
        finish()
    }
}
