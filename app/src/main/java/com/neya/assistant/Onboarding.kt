package com.neya.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlin.random.Random

val Cyan = Color(0xFF4FC3F7)
val NightTop = Color(0xFF050B1A)
val NightBottom = Color(0xFF0B1B3F)
val Green = Color(0xFF3DDC84)

// ---------------------------------------------------------------- shared visuals

@Composable
fun Starfield(modifier: Modifier = Modifier) {
    val stars = remember { List(130) { Triple(Random.nextFloat(), Random.nextFloat(), Random.nextFloat()) } }
    val t by rememberInfiniteTransition(label = "stars").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3500, easing = LinearEasing), RepeatMode.Restart),
        label = "tw"
    )
    Canvas(modifier) {
        stars.forEach { (x, y, s) ->
            drawCircle(
                color = Color.White.copy(alpha = 0.2f + 0.7f * ((s + t) % 1f)),
                radius = 1.2f + s * 2.4f,
                center = Offset(x * size.width, y * size.height)
            )
        }
    }
}

@Composable
fun NightBackground(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(NightTop, NightBottom)))) {
        Starfield(Modifier.fillMaxSize())
        content()
    }
}

@Composable
fun NeyaOrb(modifier: Modifier = Modifier, active: Boolean = false) {
    val inf = rememberInfiniteTransition(label = "orb")
    val pulse by inf.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            tween(if (active) 700 else 2200, easing = FastOutSlowInEasing), RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val rot by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (active) 2500 else 6000, easing = LinearEasing)),
        label = "rot"
    )
    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2f * pulse
        drawCircle(
            brush = Brush.radialGradient(listOf(Color(0x884FC3F7), Color.Transparent), center = c, radius = r),
            radius = r, center = c
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color.White, Color(0xFF4FC3F7), Color(0xFF1565C0), Color.Transparent),
                center = c, radius = r * 0.62f
            ),
            radius = r * 0.62f, center = c
        )
        rotate(degrees = rot, pivot = c) {
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(Color(0xFF00E5FF), Color(0xFF7C4DFF), Color(0xFFFF4081), Color(0xFF00E5FF)), c
                ),
                startAngle = 0f, sweepAngle = 110f, useCenter = false,
                topLeft = Offset(c.x - r * 0.8f, c.y - r * 0.8f),
                size = Size(r * 1.6f, r * 1.6f),
                style = Stroke(width = 6f, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(Color(0xFFFFAB40), Color(0xFF69F0AE), Color(0xFFFFAB40)), c
                ),
                startAngle = 180f, sweepAngle = 70f, useCenter = false,
                topLeft = Offset(c.x - r * 0.92f, c.y - r * 0.92f),
                size = Size(r * 1.84f, r * 1.84f),
                style = Stroke(width = 4f, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun GlowButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(27.dp)
    Box(
        Modifier.fillMaxWidth().height(54.dp).clip(shape)
            .background(Cyan.copy(alpha = if (enabled) 0.16f else 0.06f))
            .border(1.dp, Cyan.copy(alpha = if (enabled) 0.8f else 0.25f), shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = Color.White.copy(alpha = if (enabled) 1f else 0.4f),
            fontWeight = FontWeight.Medium, fontSize = 16.sp
        )
    }
}

@Composable
fun PageDots(count: Int, index: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            Box(
                Modifier.size(if (i == index) 22.dp else 8.dp, 8.dp).clip(CircleShape)
                    .background(if (i == index) Cyan else Color.White.copy(alpha = 0.3f))
            )
        }
    }
}

// ---------------------------------------------------------------- splash

@Composable
fun SplashScreen(onDone: () -> Unit) {
    val prog = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        prog.animateTo(1f, tween(2300, easing = LinearEasing))
        delay(250)
        onDone()
    }
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF1B0B3A), Color(0xFF2A1670), Color(0xFF0B1E5B)))
        )
    ) {
        Starfield(Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            // chaand
            drawCircle(Color(0x33FFFFFF), radius = size.width * 0.2f, center = Offset(size.width * 0.74f, size.height * 0.2f))
            drawCircle(Color(0xFFFFF3D6), radius = size.width * 0.11f, center = Offset(size.width * 0.74f, size.height * 0.2f))
            // neon skyline
            val rnd = Random(7)
            val base = size.height * 0.74f
            var x = 0f
            while (x < size.width) {
                val w = 44f + rnd.nextFloat() * 70f
                val h = size.height * (0.10f + rnd.nextFloat() * 0.2f)
                drawRect(Color(0xFF0D0724), Offset(x, base - h), Size(w, h + size.height))
                var wy = base - h + 14f
                while (wy < base - 8f) {
                    var wx = x + 8f
                    while (wx < x + w - 12f) {
                        if (rnd.nextFloat() > 0.55f) {
                            val col = if (rnd.nextBoolean()) Color(0xFFFF4081) else Color(0xFF00E5FF)
                            drawRect(col.copy(alpha = 0.8f), Offset(wx, wy), Size(8f, 10f))
                        }
                        wx += 18f
                    }
                    wy += 22f
                }
                x += w + 3f
            }
            // neon glow zameen par
            drawRect(
                Brush.verticalGradient(listOf(Color(0x00FF4081), Color(0x66FF4081)), startY = base, endY = size.height),
                Offset(0f, base), Size(size.width, size.height - base)
            )
        }
        Text("♥", color = Color(0xFFFF4081), fontSize = 34.sp, modifier = Modifier.align(Alignment.TopStart).padding(start = 44.dp, top = 140.dp))
        Text("♥", color = Color(0xFF00E5FF), fontSize = 22.sp, modifier = Modifier.align(Alignment.TopEnd).padding(end = 60.dp, top = 260.dp))
        Text("♥", color = Color(0xFFFFAB40), fontSize = 26.sp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 70.dp, bottom = 120.dp))
        NeyaOrb(Modifier.align(Alignment.Center).size(210.dp))
        Column(
            Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(bottom = 42.dp, start = 40.dp, end = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("neya", color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.Light, letterSpacing = 12.sp)
            Spacer(Modifier.height(6.dp))
            Text("Tumhari AI. Tumhari awaaz.", color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp)
            Spacer(Modifier.height(22.dp))
            LinearProgressIndicator(
                progress = { prog.value },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                color = Cyan, trackColor = Color.White.copy(alpha = 0.15f)
            )
        }
    }
}

// ---------------------------------------------------------------- intro / key / welcome

@Composable
fun IntroScreen(onNext: () -> Unit) {
    NightBackground {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(1f))
            NeyaOrb(Modifier.size(190.dp))
            Spacer(Modifier.height(30.dp))
            Text("neya", color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.Light, letterSpacing = 14.sp)
            Spacer(Modifier.height(10.dp))
            Text(
                "Main tumhari dost, tumhari awaaz.\nBas bolo — baaki sab main sambhal lungi.",
                color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 22.sp
            )
            Spacer(Modifier.weight(1f))
            GlowButton("Chalo, shuru karte hain  ✦", onClick = onNext)
            Spacer(Modifier.height(20.dp))
            PageDots(4, 0)
        }
    }
}

@Composable
fun KeyScreen(onNext: () -> Unit) {
    val ctx = LocalContext.current
    var key by remember { mutableStateOf(Prefs.geminiKey(ctx)) }
    NightBackground {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(28.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(24.dp))
            NeyaOrb(Modifier.size(110.dp))
            Spacer(Modifier.height(20.dp))
            Text("Ab mera dimaag jodte hain", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                "Google Gemini ki ek free chaabi (API key) chahiye. Ye sirf tumhare phone me rahegi.",
                color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            listOf(
                "1  aistudio.google.com/apikey kholo",
                "2  Google account se sign in karo",
                "3  'Create API key' dabao",
                "4  Key copy karke neeche paste karo"
            ).forEach {
                Text(it, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
            }
            Spacer(Modifier.height(14.dp))
            GlowButton("Key lene jao  ↗") {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = key,
                onValueChange = { key = it; Prefs.setGeminiKey(ctx, it) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("🔒  Gemini API key") },
                visualTransformation = PasswordVisualTransformation()
            )
            Spacer(Modifier.height(20.dp))
            GlowButton(if (key.isBlank()) "Baad me daalungi  →" else "Aage badho  →", onClick = onNext)
            Spacer(Modifier.height(16.dp))
            PageDots(4, 1)
        }
    }
}

@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        Speaker.speak(ctx, null, "वेलकम टू द फ्यूचर बॉस। मैं तैयार हूँ, बस बोलो।")
        delay(3200)
        onDone()
    }
    NightBackground {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            NeyaOrb(Modifier.size(220.dp), active = true)
            Spacer(Modifier.height(28.dp))
            Text("Welcome to the future, boss.", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text("Main taiyaar hoon — bas bolo.", color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp)
            Spacer(Modifier.weight(1f))
            PageDots(4, 3)
        }
    }
}

// ---------------------------------------------------------------- mandatory update lock

@Composable
fun UpdateLockScreen() {
    val ctx = LocalContext.current
    BackHandler(enabled = true) { /* back se band nahi hoga */ }
    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(NightTop, Color(0xFF1B0B3A))))
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        Starfield(Modifier.fillMaxSize())
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(1f))
            NeyaOrb(Modifier.size(150.dp))
            Spacer(Modifier.height(28.dp))
            Text("Naya update zaroori hai", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Text(
                "neya V3.0.0 aa gaya hai. Ise download aur install kiye bina app use nahi hoga.",
                color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 22.sp
            )
            Spacer(Modifier.weight(1f))
            GlowButton("Update karo  ⬇") {
                try {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UpdateState.link)))
                } catch (e: Exception) { }
            }
        }
    }
}

// ---------------------------------------------------------------- permission flow

object Perms {
    val runtime: Array<String> = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        add(Manifest.permission.CAMERA)
        add(Manifest.permission.CALL_PHONE)
        add(Manifest.permission.READ_PHONE_STATE)
        add(Manifest.permission.ANSWER_PHONE_CALLS)
        add(Manifest.permission.READ_CALL_LOG)
        add(Manifest.permission.READ_SMS)
        add(Manifest.permission.SEND_SMS)
        add(Manifest.permission.RECEIVE_SMS)
        add(Manifest.permission.READ_CONTACTS)
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) {
            add(Manifest.permission.READ_MEDIA_IMAGES)
            add(Manifest.permission.READ_MEDIA_VIDEO)
            add(Manifest.permission.READ_MEDIA_AUDIO)
            add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }.toTypedArray()

    fun runtimeOk(c: Context) =
        runtime.all { ContextCompat.checkSelfPermission(c, it) == PackageManager.PERMISSION_GRANTED }

    fun battery(c: Context) =
        c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    fun overlay(c: Context) = Settings.canDrawOverlays(c)

    fun data(c: Context) =
        c.getSystemService(ConnectivityManager::class.java).restrictBackgroundStatus !=
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED

    fun a11y(c: Context): Boolean {
        val s = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return s.contains(c.packageName + "/")
    }

    fun assistant(c: Context): Boolean {
        val a = Settings.Secure.getString(c.contentResolver, "assistant") ?: ""
        val v = Settings.Secure.getString(c.contentResolver, "voice_interaction_service") ?: ""
        return a.contains(c.packageName) || v.contains(c.packageName)
    }

    fun status(c: Context): List<Boolean> =
        listOf(runtimeOk(c), battery(c), overlay(c), data(c), a11y(c), assistant(c))
}

private val STEP_TITLES = listOf(
    "Basic permissions" to "Mic, camera, call, SMS, contacts, storage, location aur notifications — ek saath",
    "Battery optimization band" to "Taaki neya kabhi band na ho, background me bhi",
    "Draw over other apps" to "Screen ke chaaro taraf light glow ke liye",
    "Unrestricted data" to "Background me data hamesha chalu rahe",
    "Accessibility service" to "Screen padhne aur system events track karne ke liye",
    "Default assistant" to "Phone ka default assistant banne ke liye"
)

@Composable
fun PermScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var runtimeTries by remember { mutableIntStateOf(0) }
    var autoDone by remember { mutableStateOf(setOf<Int>()) }
    var finished by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycle.addObserver(o)
        onDispose { lifecycle.removeObserver(o) }
    }

    val status = remember(tick) { Perms.status(ctx) }

    fun appDetails() {
        ctx.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
        )
    }

    fun launchStep(i: Int) {
        val pkg = Uri.parse("package:${ctx.packageName}")
        try {
            when (i) {
                0 -> {
                    runtimeTries++
                    if (runtimeTries > 2) appDetails() else launcher.launch(Perms.runtime)
                }
                1 -> ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg))
                2 -> ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg))
                3 -> ctx.startActivity(Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS, pkg))
                4 -> ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                5 -> try {
                    ctx.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
                } catch (e: Exception) {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                }
            }
        } catch (e: Exception) {
            try { appDetails() } catch (e2: Exception) { }
        }
    }

    LaunchedEffect(tick) {
        val missing = status.indexOfFirst { !it }
        if (missing == -1) {
            if (!finished) {
                finished = true
                delay(700)
                onDone()
            }
        } else if (missing !in autoDone) {
            autoDone = autoDone + missing
            delay(600)
            launchStep(missing)
        }
    }

    val doneCount = status.count { it }

    NightBackground {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 22.dp, vertical = 18.dp)) {
            Text("Setup — $doneCount/${status.size}", color = Cyan, fontSize = 13.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(6.dp))
            Text("Mujhe ye sab allow karo", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Ek ek karke apne aap khulte jayenge. Har step par Allow dabao.",
                color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp
            )
            Spacer(Modifier.height(16.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                STEP_TITLES.forEachIndexed { i, (title, desc) ->
                    val ok = status[i]
                    val shape = RoundedCornerShape(18.dp)
                    Row(
                        Modifier.fillMaxWidth().clip(shape)
                            .background(Color.White.copy(alpha = 0.07f))
                            .border(1.dp, (if (ok) Green else Color.White).copy(alpha = if (ok) 0.7f else 0.15f), shape)
                            .clickable(enabled = !ok) { launchStep(i) }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(3.dp))
                            Text(desc, color = Color.White.copy(alpha = 0.65f), fontSize = 12.5.sp, lineHeight = 17.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        if (ok) {
                            Box(Modifier.size(34.dp).clip(CircleShape).background(Green), contentAlignment = Alignment.Center) {
                                Text("✓", color = Color.Black, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Text("Allow", color = Cyan, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Text(
                    "Note: Android 13+ par sideload app ke liye Accessibility/SMS blocked ho to " +
                        "Settings → Apps → neya → ⋮ → 'Allow restricted settings' dabao.",
                    color = Color.White.copy(alpha = 0.5f), fontSize = 11.5.sp, lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            GlowButton("Sab ho gaya  →", enabled = doneCount == status.size, onClick = onDone)
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { PageDots(4, 2) }
        }
    }
}
