package com.neya.assistant

import android.content.ContentValues
import android.graphics.Color
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Front + back camera se photo -> Pictures/neya/. auto=true par bina button dabaye khud khinch kar band. */
class CameraActivity : ComponentActivity() {
    companion object {
        @Volatile var active = false
        @Volatile var lastUri: android.net.Uri? = null
    }

    override fun onResume() {
        super.onResume()
        active = true
    }

    override fun onPause() {
        active = false
        super.onPause()
    }

    private lateinit var preview: PreviewView
    private var capture: ImageCapture? = null
    private var front = false
    private var auto = false
    private var intruder = false
    private val queue = ArrayDeque<Boolean>() // true = front

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intruder = intent.getBooleanExtra("intruder", false)
        if (intruder) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        val mode = intent.getStringExtra("camera") ?: "back"
        auto = intent.getBooleanExtra("auto", false)
        when (mode) {
            "front" -> queue.addLast(true)
            "both" -> { queue.addLast(false); queue.addLast(true) }
            else -> queue.addLast(false)
        }
        front = queue.first()

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        preview = PreviewView(this)
        root.addView(preview, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 96)
        }
        val flip = Button(this).apply {
            text = "Flip"
            setOnClickListener { front = !front; bind() }
        }
        val shutter = Button(this).apply {
            text = "📸 Photo"
            setOnClickListener { shoot() }
        }
        val close = Button(this).apply {
            text = "Band"
            setOnClickListener { finish() }
        }
        bar.addView(flip)
        bar.addView(shutter)
        bar.addView(close)
        root.addView(
            bar,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        )
        setContentView(root)
        bind()
    }

    private fun bind() {
        val f = ProcessCameraProvider.getInstance(this)
        f.addListener({
            try {
                val provider = f.get()
                val pv = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
                val cap = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                capture = cap
                val sel = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                provider.unbindAll()
                provider.bindToLifecycle(this, sel, pv, cap)
                if (auto) preview.postDelayed({ shoot() }, 1200)
            } catch (e: Exception) {
                Toast.makeText(this, "Camera nahi khula", Toast.LENGTH_SHORT).show()
                finish()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun shoot() {
        val cap = capture ?: return
        val name = (if (intruder) "intruder_" else "neya_") + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) +
            if (front) "_front" else "_back"
        val cv = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/neya")
        }
        val opts = ImageCapture.OutputFileOptions.Builder(
            contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv
        ).build()
        cap.takePicture(opts, ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                lastUri = output.savedUri
                if (!intruder) {
                    Speaker.speak(this@CameraActivity, null, "फोटो सेव हो गई।")
                    Toast.makeText(this@CameraActivity, "Photo Pictures/neya me save ho gayi", Toast.LENGTH_SHORT).show()
                }
                if (auto) {
                    queue.removeFirstOrNull()
                    if (queue.isEmpty()) finish() else { front = queue.first(); bind() }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                Toast.makeText(this@CameraActivity, "Photo nahi kheench payi", Toast.LENGTH_SHORT).show()
                if (auto) finish()
            }
        })
    }
}
