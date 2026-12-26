package com.example.planify

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.planify.databinding.AktivitasDemoKameraLangsungBinding
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class AktivitasDemoKameraLangsung : AppCompatActivity() {
    private lateinit var binding: AktivitasDemoKameraLangsungBinding
    private lateinit var cameraExecutor: ExecutorService
    private var imageCapture: ImageCapture? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private val demoFiles = mutableListOf<File>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = AktivitasDemoKameraLangsungBinding.inflate(layoutInflater)
        setContentView(binding.root)
        cameraExecutor = Executors.newSingleThreadExecutor()

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        binding.tombolKembaliDemoKamera.setOnClickListener { finish() }
        binding.tombolAmbilFotoDemo.setOnClickListener { takeDemoPhoto() }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Izin kamera belum diberikan.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        startCamera()
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            if (isFinishing || isDestroyed) return@addListener
            try {
                val provider = providerFuture.get()
                cameraProvider = provider
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = binding.previewKameraLangsung.surfaceProvider
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                imageCapture = capture
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
            } catch (error: Exception) {
                binding.teksStatusDemoKamera.text = "Kamera tidak dapat dimulai: ${error.javaClass.simpleName}"
                Toast.makeText(this, "Kamera tidak dapat dimulai.", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun takeDemoPhoto() {
        val capture = imageCapture ?: run {
            Toast.makeText(this, "Kamera belum siap.", Toast.LENGTH_SHORT).show()
            return
        }
        val directory = File(cacheDir, "permission_demo").apply { mkdirs() }
        val file = File(directory, "permission_demo_${System.currentTimeMillis()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        binding.tombolAmbilFotoDemo.isEnabled = false
        capture.takePicture(options, cameraExecutor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                runOnUiThread {
                    demoFiles += file
                    binding.teksStatusDemoKamera.text =
                        "Foto demo tersimpan sementara di cache (${android.text.format.Formatter.formatFileSize(this@AktivitasDemoKameraLangsung, file.length())}). Tidak diunggah."
                    binding.tombolAmbilFotoDemo.isEnabled = true
                }
            }

            override fun onError(exception: ImageCaptureException) {
                file.delete()
                runOnUiThread {
                    binding.teksStatusDemoKamera.text = "Pengambilan foto gagal. Coba lagi."
                    binding.tombolAmbilFotoDemo.isEnabled = true
                    Toast.makeText(this@AktivitasDemoKameraLangsung, "Pengambilan foto gagal.", Toast.LENGTH_LONG).show()
                }
            }
        })
    }

    override fun onDestroy() {
        cameraProvider?.unbindAll()
        demoFiles.forEach(File::delete)
        if (::cameraExecutor.isInitialized) cameraExecutor.shutdown()
        super.onDestroy()
    }
}
