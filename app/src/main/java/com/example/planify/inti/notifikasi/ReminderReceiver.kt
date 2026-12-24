package com.example.planify.inti.notifikasi

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == "android.intent.action.TIME_SET" ||
            intent.action == "android.intent.action.TIMEZONE_CHANGED"
        ) {
            ReminderScheduler.restoreAfterBoot(context)
            return
        }

        val id = intent.getLongExtra("id", 0L)
        val title = intent.getStringExtra("title") ?: "Planify"
        val type = intent.getStringExtra("type") ?: "activity"
        if (type == "weekly") {
            ReminderScheduler.scheduleNextWeekly(
                context,
                id,
                title,
                intent.getStringExtra("day") ?: return,
                intent.getStringExtra("time") ?: return,
                intent.getIntExtra("minutes", 10)
            )
        }
        ReminderScheduler.showNotification(context, id, title, type)
    }
}
