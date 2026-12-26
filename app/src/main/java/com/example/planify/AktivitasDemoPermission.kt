package com.example.planify

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.databinding.AktivitasDemoPermissionBinding

class AktivitasDemoPermission : AppCompatActivity() {
    private lateinit var binding: AktivitasDemoPermissionBinding
    private val preferences by lazy { getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE) }

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            refreshPermissionStatuses()
            if (granted) {
                Toast.makeText(this, "Izin kamera diberikan.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Izin kamera ditolak. Kamera langsung tidak dapat digunakan.", Toast.LENGTH_LONG).show()
                maybeOfferSettings(Manifest.permission.CAMERA, CAMERA_REQUEST_COUNT, "Kamera")
            }
        }

    private val storagePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            refreshPermissionStatuses()
            val anyGranted = results.values.any { it }
            if (anyGranted) {
                Toast.makeText(this, "Izin gambar diperbarui.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Izin gambar belum diberikan.", Toast.LENGTH_LONG).show()
                maybeOfferSettings(storagePrimaryPermission(), STORAGE_REQUEST_COUNT, "Gambar")
            }
        }

    private val imagePickerLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) {
                binding.teksHasilPilihGambar.text = "Pemilihan gambar dibatalkan."
                return@registerForActivityResult
            }
            // ACTION_OPEN_DOCUMENT memberi akses baca ke URI pilihan tanpa izin storage luas.
            val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                ?: "Gambar dipilih"
            binding.teksHasilPilihGambar.text = "Terpilih: $name\nAkses URI diberikan oleh pemilih dokumen."
        }

    private val settingsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            refreshPermissionStatuses()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasDemoPermissionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.mainDemoPermission) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        binding.tombolKembaliDemoPermission.setOnClickListener { finish() }
        binding.tombolMintaIzinKamera.setOnClickListener { requestCameraPermission() }
        binding.tombolUjiKameraLangsung.setOnClickListener { openCameraDemo() }
        binding.tombolMintaIzinGambar.setOnClickListener { requestImagePermission() }
        binding.tombolPilihGambarDemo.setOnClickListener { imagePickerLauncher.launch(arrayOf("image/*")) }
        refreshPermissionStatuses()
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) refreshPermissionStatuses()
    }

    private fun requestCameraPermission() {
        if (hasPermission(Manifest.permission.CAMERA)) {
            refreshPermissionStatuses()
            Toast.makeText(this, "Izin kamera sudah diberikan.", Toast.LENGTH_SHORT).show()
            return
        }
        if (isPreviouslyDeniedPermanently(Manifest.permission.CAMERA, CAMERA_REQUEST_COUNT)) {
            showSettingsDialog("Kamera")
            return
        }
        preferences.edit().putInt(CAMERA_REQUEST_COUNT, preferences.getInt(CAMERA_REQUEST_COUNT, 0) + 1).apply()
        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    private fun requestImagePermission() {
        val permissions = imagePermissionsForDevice()
        if (permissions.isEmpty()) {
            refreshPermissionStatuses()
            return
        }
        if (permissions.all(::hasPermission)) {
            refreshPermissionStatuses()
            Toast.makeText(this, "Izin gambar sudah diberikan.", Toast.LENGTH_SHORT).show()
            return
        }
        val primary = storagePrimaryPermission()
        if (isPreviouslyDeniedPermanently(primary, STORAGE_REQUEST_COUNT)) {
            showSettingsDialog("Gambar")
            return
        }
        preferences.edit().putInt(STORAGE_REQUEST_COUNT, preferences.getInt(STORAGE_REQUEST_COUNT, 0) + 1).apply()
        storagePermissionLauncher.launch(permissions)
    }

    private fun openCameraDemo() {
        if (!hasPermission(Manifest.permission.CAMERA)) {
            Toast.makeText(this, "Minta izin kamera terlebih dahulu.", Toast.LENGTH_LONG).show()
            return
        }
        startActivity(Intent(this, AktivitasDemoKameraLangsung::class.java))
    }

    private fun refreshPermissionStatuses() {
        val cameraGranted = hasPermission(Manifest.permission.CAMERA)
        binding.teksStatusIzinKamera.text = if (cameraGranted) "Diberikan" else "Belum diberikan"
        binding.teksStatusIzinKamera.setTextColor(
            getColor(if (cameraGranted) R.color.planify_permission_granted else R.color.planify_permission_denied)
        )

        binding.teksStatusIzinGambar.text = imagePermissionStatus()
        binding.teksStatusIzinGambar.setTextColor(
            getColor(
                if (imagePermissionStatus().startsWith("Akses penuh")) R.color.planify_permission_granted
                else if (imagePermissionStatus().startsWith("Akses terbatas")) R.color.planify_permission_limited
                else R.color.planify_permission_denied
            )
        )
    }

    private fun imagePermissionStatus(): String = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> when {
            hasPermission(Manifest.permission.READ_MEDIA_IMAGES) -> "Akses penuh ke gambar"
            hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> "Akses terbatas: gambar pilihan"
            else -> "Belum ada izin akses media"
        }
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            if (hasPermission(Manifest.permission.READ_MEDIA_IMAGES)) "Akses penuh ke gambar"
            else "Belum ada izin akses media"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ->
            if (hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE)) "Akses penuh (izin lama)"
            else "Belum ada izin akses media"
        else -> "Izin runtime tidak diperlukan pada Android ini"
    }

    private fun imagePermissionsForDevice(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ->
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        else -> emptyArray()
    }

    private fun storagePrimaryPermission(): String = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> Manifest.permission.READ_MEDIA_IMAGES
        else -> Manifest.permission.READ_EXTERNAL_STORAGE
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun isPreviouslyDeniedPermanently(permission: String, countKey: String): Boolean =
        preferences.getInt(countKey, 0) >= 2 &&
            !hasPermission(permission) &&
            !shouldShowRequestPermissionRationale(permission)

    private fun maybeOfferSettings(permission: String, countKey: String, label: String) {
        if (isPreviouslyDeniedPermanently(permission, countKey)) showSettingsDialog(label)
    }

    private fun showSettingsDialog(label: String) {
        AlertDialog.Builder(this)
            .setTitle("Izin $label diperlukan")
            .setMessage("Izin ini tidak dapat diminta lagi melalui dialog sistem. Buka Pengaturan aplikasi untuk mengubahnya.")
            .setNegativeButton("Nanti", null)
            .setPositiveButton("Buka Pengaturan") { _, _ ->
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
                settingsLauncher.launch(intent)
            }
            .show()
    }

    companion object {
        private const val PREFERENCES_NAME = "permission_demo_attempts"
        private const val CAMERA_REQUEST_COUNT = "camera_request_count"
        private const val STORAGE_REQUEST_COUNT = "storage_request_count"
    }
}
