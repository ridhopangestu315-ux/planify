package com.example.planify.inti.notifikasi

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.planify.R
import java.io.File
import java.security.MessageDigest

object ActivityToneSettings {
    private const val PREFS = "PlanifyPrefs"
    private const val KEY_ENABLED = "notif_kegiatan_aktif"
    private const val KEY_KIND = "notif_kegiatan_tone_kind"
    private const val KEY_URI = "notif_kegiatan_tone_uri"
    private const val KEY_NAME = "notif_kegiatan_tone_name"
    private const val KEY_VIBRATE = "notif_kegiatan_getar"
    private const val FILE_PROVIDER_SUFFIX = ".fileprovider"

    data class PrivateCopy(val uri: Uri, val file: File)

    data class Settings(
        val enabled: Boolean,
        val kind: String,
        val customUri: Uri?,
        val customName: String?,
        val vibrate: Boolean
    ) {
        val customSelected: Boolean get() = kind == "custom"
    }

    fun load(context: Context): Settings {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Settings(
            enabled = prefs.getBoolean(KEY_ENABLED, true),
            kind = prefs.getString(KEY_KIND, "default") ?: "default",
            customUri = prefs.getString(KEY_URI, null)?.let(Uri::parse),
            customName = prefs.getString(KEY_NAME, null),
            vibrate = prefs.getBoolean(KEY_VIBRATE, true)
        )
    }

    fun save(
        context: Context,
        enabled: Boolean,
        customSelected: Boolean,
        customUri: Uri?,
        customName: String?,
        vibrate: Boolean,
        clearCustomFile: Boolean = false
    ): Boolean {
        if (customSelected && customUri == null) return false
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putString(KEY_KIND, if (customSelected) "custom" else "default")
            .putBoolean(KEY_VIBRATE, vibrate)
        if (customSelected) {
            editor.putString(KEY_URI, customUri.toString())
            editor.putString(KEY_NAME, customName)
        } else if (clearCustomFile) {
            editor.remove(KEY_URI)
            editor.remove(KEY_NAME)
        }
        return editor.commit()
    }

    fun effectiveForPlayback(context: Context, settings: Settings): Settings =
        if (settings.customSelected && settings.customUri?.let { isReadable(context, it) } != true) {
            settings.copy(kind = "default")
        } else settings

    fun defaultAlarmUri(context: Context): Uri {
        val directory = File(context.filesDir, "notification_tones").apply { mkdirs() }
        val alarmFile = File(directory, "planify_alarm.wav")
        if (!alarmFile.exists() || alarmFile.length() == 0L) {
            context.resources.openRawResource(R.raw.planify_alarm).use { input ->
                alarmFile.outputStream().use(input::copyTo)
            }
        }
        return FileProvider.getUriForFile(context, context.packageName + FILE_PROVIDER_SUFFIX, alarmFile)
    }

    fun channelId(settings: Settings): String {
        val soundKey = if (settings.customSelected) "custom:${settings.customUri}" else "default:planify_alarm"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$soundKey|vibrate=${settings.vibrate}|v2".toByteArray())
            .take(10)
            .joinToString("") { "%02x".format(it) }
        return "planify_activity_v2_$digest"
    }

    fun copyToPrivateStorage(context: Context, source: Uri, displayName: String): PrivateCopy {
        val directory = File(context.filesDir, "notification_tones").apply { mkdirs() }
        val safeStem = displayName.substringBeforeLast('.', "custom")
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .take(48)
            .ifBlank { "custom" }
        val target = File(directory, "${safeStem}_${System.currentTimeMillis()}.mp3")
        try {
            val input = context.contentResolver.openInputStream(source) ?: error("File MP3 tidak dapat dibaca.")
            input.use { sourceStream -> target.outputStream().use(sourceStream::copyTo) }
            require(target.length() > 0L) { "File MP3 kosong." }
            val uri = FileProvider.getUriForFile(
                context,
                context.packageName + FILE_PROVIDER_SUFFIX,
                target
            )
            return PrivateCopy(uri, target)
        } catch (error: Exception) {
            target.delete()
            throw error
        }
    }

    fun isReadable(context: Context, uri: Uri): Boolean =
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = ByteArray(1)
                input.read(bytes) >= 0
            } == true
        }.getOrDefault(false)

    fun cleanupReplacedCustom(context: Context, oldUri: Uri?, newUri: Uri?) {
        if (oldUri == null || oldUri == newUri) return
        if (oldUri.authority == context.packageName + FILE_PROVIDER_SUFFIX) {
            val name = oldUri.lastPathSegment ?: return
            val directory = File(context.filesDir, "notification_tones").canonicalFile
            val candidate = File(directory, name.substringAfterLast('/')).canonicalFile
            if (candidate.parentFile == directory && candidate.name != "planify_alarm.wav") candidate.delete()
        } else {
            runCatching { context.contentResolver.releasePersistableUriPermission(oldUri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
    }
}
