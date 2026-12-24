package com.example.planify.inti.notifikasi

import android.content.Context
import android.net.Uri
import com.example.planify.R

/**
 * Local ringtone choice shared by the settings screen and schedule notifications.
 * Existing notification channels are intentionally left untouched.
 */
object ScheduleToneSettings {
    private const val PREFS = "PlanifyPrefs"
    private const val KEY_KIND = "schedule_tone_kind"
    private const val KEY_INDEX = "schedule_tone_index"
    private const val KEY_URI = "schedule_tone_uri"
    private const val KEY_NAME = "schedule_tone_name"

    data class Selection(val kind: String, val index: Int, val uri: Uri, val displayName: String) {
        val channelKey: String get() = if (kind == "custom") "custom:$uri" else "builtin:$index"
    }

    fun selected(context: Context): Selection {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val kind = prefs.getString(KEY_KIND, "builtin") ?: "builtin"
        if (kind == "custom") {
            val uri = prefs.getString(KEY_URI, null)?.let(Uri::parse)
            if (uri != null && runCatching { context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } == true }.getOrDefault(false)) {
                return Selection("custom", prefs.getInt(KEY_INDEX, 0), uri, prefs.getString(KEY_NAME, "Audio kustom") ?: "Audio kustom")
            }
        }
        val index = prefs.getInt(KEY_INDEX, 0).coerceIn(0, 5)
        return Selection("builtin", index, builtinUri(context, index), builtinNames[index])
    }

    fun builtinUri(context: Context, index: Int): Uri {
        val resourceId = builtinResourceIds[index.coerceIn(0, builtinResourceIds.lastIndex)]
        return Uri.parse("android.resource://${context.packageName}/$resourceId")
    }

    fun saveBuiltin(context: Context, index: Int): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_KIND, "builtin")
            .putInt(KEY_INDEX, index.coerceIn(0, 5))
            .commit()
    }

    fun saveCustom(context: Context, uri: Uri, displayName: String): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_KIND, "custom")
            .putString(KEY_URI, uri.toString())
            .putString(KEY_NAME, displayName)
            .commit()
    }

    fun channelId(context: Context, selection: Selection = selected(context)): String {
        return "planify_schedule_tone_${selection.channelKey.hashCode().toUInt().toString(16)}"
    }

    private val builtinResourceIds = intArrayOf(
        R.raw.planify_default,
        R.raw.planify_alarm,
        R.raw.planify_gentle_chime,
        R.raw.planify_morning_breeze,
        R.raw.planify_reminder_bell,
        R.raw.planify_simple_alert
    )

    private val builtinNames = listOf(
        "Default (Planify)",
        "Alarm Bawaan",
        "Gentle Chime",
        "Morning Breeze",
        "Reminder Bell",
        "Simple Alert"
    )
}
