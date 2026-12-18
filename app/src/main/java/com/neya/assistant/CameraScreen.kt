package com.neya.assistant

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Photo kheench kar AI se pooch sakte hain / paudhe-fasal ki bimari pata kar sakte hain. */
object Vision {
    /** Saved photo ko chhota karke JPEG bytes (EXIF rotation ke saath). */
    fun jpegFromUri(ctx: Context, uri: Uri, maxSide: Int = 1024): ByteArray? = try {
        val src = ImageDecoder.createSource(ctx.contentResolver, uri)
        val bmp: Bitmap = ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            val big = maxOf(info.size.width, info.size.height)
            if (big > maxSide) decoder.setTargetSampleSize((big / maxSide).coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
        out.toByteArray()
    } catch (e: Exception) {
        null
    }
}

@Composable
fun CameraScreen() {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var front by remember { mutableStateOf(false) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var mode by remember { mutableStateOf("photo") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(front) {
        try {
            val provider = withContext(Dispatchers.IO) { ProcessCameraProvider.getInstance(ctx).get() }
            val pv = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val cap = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
            provider.unbindAll()
            provider.bindToLifecycle(
                owner,
                if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,
                pv, cap
            )
            capture = cap
        } catch (e: Exception) {
            Toast.makeText(ctx, "Camera nahi khula (permission check karo)", Toast.LENGTH_SHORT).show()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            try { ProcessCameraProvider.getInstance(ctx).get().unbindAll() } catch (e: Exception) { }
        }
    }

    fun shoot() {
        val cap = capture ?: return
        if (busy) return
        busy = true
        val name = "neya_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) +
            if (front) "_front" else "_back"
        val cv = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/neya")
        }
        val opts = ImageCapture.OutputFileOptions.Builder(
            ctx.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv
        ).build()
        cap.takePicture(opts, ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                val uri = output.savedUri
                if (mode == "photo" || uri == null) {
                    busy = false
                    Toast.makeText(ctx, "Photo Pictures/neya me save ho gayi", Toast.LENGTH_SHORT).show()
                    return
                }
                result = "Dekh rahi hoon…"
                val crop = mode == "crop"
                scope.launch {
                    val text = withContext(Dispatchers.IO) {
                        val jpg = Vision.jpegFromUri(ctx, uri)
                        if (jpg == null) "Photo padh nahi payi, dobara kheencho."
                        else GeminiChat.askImage(
                            ctx, jpg,
                            if (crop) Agri.QUESTION else "Is photo me kya hai? Detail me batao.",
                            if (crop) Agri.PROMPT else Persona.text(ctx)
                        )
                    }
                    result = text
                    busy = false
                }
            }

            override fun onError(exception: ImageCaptureException) {
                busy = false
                Toast.makeText(ctx, "Photo nahi kheench payi", Toast.LENGTH_SHORT).show()
            }
        })
    }

    Box(Modifier.fillMaxSize().padding(8.dp).clip(RoundedCornerShape(24.dp)).background(Color.Black)) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

        Row(
            Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("photo" to "📷 Photo", "crop" to "🌱 Paudha doctor", "ask" to "🤖 AI se poochho").forEach { (k, label) ->
                Text(
                    label, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    color = if (mode == k) Color.Black else Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(18.dp))
                        .background(if (mode == k) Color.White else Color.Black.copy(alpha = 0.45f))
                        .clickable { mode = k }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 22.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                    .clickable { front = !front },
                contentAlignment = Alignment.Center
            ) { Text("🔄", fontSize = 22.sp) }
            Box(
                Modifier.size(78.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape)
                    .padding(7.dp).clip(CircleShape).background(if (busy) Color.Gray else Color.White)
                    .clickable { shoot() },
                contentAlignment = Alignment.Center
            ) { if (busy) Text("…", fontSize = 24.sp) }
            Box(Modifier.size(52.dp))
        }

        val r = result
        if (r != null) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.6f)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(Color.White.copy(alpha = 0.96f)).padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("neya ka jawab", fontWeight = FontWeight.Bold, color = Color(0xFF14213D), modifier = Modifier.weight(1f))
                    Text("🔊", fontSize = 22.sp, modifier = Modifier.clickable {
                        Speaker.speak(ctx, null, r.replace("*", "").replace("#", "").take(600))
                    }.padding(8.dp))
                    Text("✕", fontSize = 20.sp, color = Color(0xFF14213D), modifier = Modifier.clickable { result = null }.padding(8.dp))
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Text(r.replace("**", ""), color = Color(0xFF14213D), lineHeight = 22.sp, fontSize = 15.sp)
                }
            }
        }
    }
}
