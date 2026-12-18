package com.neya.assistant

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val Ink = Color(0xFF14213D)
private val Blue = Color(0xFF3D7BFF)

private val DRAWER = listOf(
    "Home" to "home",
    "neya Home" to "home",
    "Markets" to "info:Markets",
    "Marketing" to "info:Marketing",
    "Documents" to "info:Documents",
    "Meri photos" to "photos",
    "Website / Coding" to "info:Website / Coding",
    "Settings" to "settings",
    "Privacy Policy" to "info:Privacy Policy",
    "About (V${BuildConfig.VERSION_NAME})" to "info:About",
    "Upgrade" to "info:Upgrade",
    "Notifications" to "info:Notifications"
)

@Composable
fun MainShell(route: String, nav: (String) -> Unit) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    BackHandler(route != "home") { nav("home") }
    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet {
                Column(Modifier.verticalScroll(rememberScrollState()).statusBarsPadding().padding(12.dp)) {
                    Text("neya", fontSize = 30.sp, fontWeight = FontWeight.Light, letterSpacing = 8.sp, color = Ink, modifier = Modifier.padding(16.dp))
                    DRAWER.forEach { (label, r) ->
                        NavigationDrawerItem(
                            label = { Text(label) },
                            selected = route == r && label != "neya Home",
                            onClick = { scope.launch { drawer.close() }; nav(r) }
                        )
                    }
                }
            }
        }
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFE6F0FF), Color(0xFFF6F0FF)))))
            Image(
                painterResource(R.drawable.splash_girl), null,
                Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.05f
            )
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                val title = when {
                    route == "settings" -> "Settings"
                    route == "chat" -> "Chat"
                    route == "memory" -> "Yaadein"
                    route == "scan" -> "Camera / Scan"
                    route == "photos" -> "Meri photos"
                    route.startsWith("info:") -> route.removePrefix("info:")
                    else -> "neya"
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("☰", fontSize = 26.sp, color = Ink, modifier = Modifier.clickable { scope.launch { drawer.open() } }.padding(8.dp))
                    Text(title, fontSize = 22.sp, fontWeight = FontWeight.Medium, color = Ink, modifier = Modifier.padding(start = 8.dp))
                }
                Box(Modifier.weight(1f)) {
                    when {
                        route == "home" -> HomeScreen(nav)
                        route == "scan" -> CameraScreen()
                        route == "chat" -> ChatScreen()
                        route == "memory" -> MemoryScreen()
                        route == "settings" -> SettingsScreen()
                        route == "photos" -> PhotosScreen()
                        route.startsWith("info:") -> InfoScreen(route.removePrefix("info:"))
                        else -> HomeScreen(nav)
                    }
                }
                BottomNav(route, nav)
            }
        }
    }
}

// ---------------------------------------------------------------- bottom nav

@Composable
fun BottomNav(route: String, nav: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)
            .raised(30).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NavItem("🏠", "Home", route == "home", Modifier.weight(1f)) { nav("home") }
        NavItem("📷", "Camera", route == "scan", Modifier.weight(1f)) { nav("scan") }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { MicButton() }
        NavItem("🧠", "Yaadein", route == "memory", Modifier.weight(1f)) { nav("memory") }
        NavItem("💬", "Chat", route == "chat", Modifier.weight(1f)) { nav("chat") }
    }
}

@Composable
private fun NavItem(icon: String, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.then(if (selected) Modifier.padding(horizontal = 4.dp).raised(18) else Modifier).clickable(onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, fontSize = 22.sp, modifier = Modifier.scale(if (selected) 1.15f else 1f))
        Text(label, fontSize = 11.sp, color = if (selected) Blue else Ink.copy(alpha = 0.6f), fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun MicButton() {
    val ctx = LocalContext.current
    val active = LiveController.active
    val s by rememberInfiniteTransition(label = "mic").animateFloat(
        initialValue = 1f,
        targetValue = if (active) 1.12f else 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "micScale"
    )
    Box(
        Modifier.size(66.dp).scale(s).shadow(14.dp, CircleShape, ambientColor = Color(0xFF7C4DFF), spotColor = Color(0xFF7C4DFF)).clip(CircleShape)
            .border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF00B8FF), Color(0xFF7C4DFF), Color(0xFFFF4081))))
            .background(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(70f, 50f), radius = 110f))
            .clickable { LiveController.toggle(ctx) },
        contentAlignment = Alignment.Center
    ) {
        Text(if (active) "⏹" else "🎙", fontSize = 28.sp, color = Color.White)
    }
}

// ---------------------------------------------------------------- home

@Composable
fun HomeScreen(nav: (String) -> Unit) {
    val ctx = LocalContext.current
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greet = when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("$greet, dost", fontSize = 26.sp, fontWeight = FontWeight.Medium, color = Ink, modifier = Modifier.fillMaxWidth())
        Text("Aaj kya karein?", fontSize = 15.sp, color = Ink.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        val tilt = rememberTilt()
        Box(
            Modifier.size(230.dp).tiltLayer(tilt, 1.6f).clickable { LiveController.toggle(ctx) },
            contentAlignment = Alignment.Center
        ) {
            NeyaOrb(Modifier.fillMaxSize(), active = LiveController.active)
        }
        Text(LiveController.status, fontSize = 14.sp, color = Ink.copy(alpha = 0.7f), textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                "Code" to "Mujhe ek chhota coding exercise do aur samjhao.",
                "Padhai" to "Padhai me meri madad karo — aaj kya padhna chahiye?",
                "Journal" to "Aaj ka mera journal likhne me madad karo."
            ).forEach { (label, prompt) ->
                Text(
                    label, color = Blue, fontWeight = FontWeight.Medium,
                    modifier = Modifier.raised(20)
                        .clickable { ChatSeed.text = prompt; nav("chat") }
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WeatherCard(Modifier.weight(1f))
            GlassCard("Date", SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date()), Modifier.weight(1f))
            MoodCard(Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun GlassCard(title: String, value: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Column(
        modifier.raised(20)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, fontSize = 12.sp, color = Ink.copy(alpha = 0.55f))
        Spacer(Modifier.height(6.dp))
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
    }
}

@Composable
fun MoodCard(modifier: Modifier) {
    val moods = listOf("😊", "😍", "😴", "😎", "🤔")
    var i by remember { mutableIntStateOf(0) }
    GlassCard("Mood", moods[i], modifier) { i = (i + 1) % moods.size }
}

@Composable
fun WeatherCard(modifier: Modifier) {
    val ctx = LocalContext.current
    var txt by remember { mutableStateOf("--") }
    LaunchedEffect(Unit) { txt = withContext(Dispatchers.IO) { fetchWeather(ctx) } }
    GlassCard("Weather", txt, modifier)
}

private fun fetchWeather(ctx: Context): String = try {
    val lm = ctx.getSystemService(LocationManager::class.java)
    val loc = lm.getProviders(true).mapNotNull {
        try { lm.getLastKnownLocation(it) } catch (e: SecurityException) { null }
    }.maxByOrNull { it.time }
    if (loc == null) "--" else {
        val body = Http.get(
            "https://api.open-meteo.com/v1/forecast?latitude=${loc.latitude}&longitude=${loc.longitude}&current=temperature_2m"
        )
        JSONObject(body).getJSONObject("current").getDouble("temperature_2m").toInt().toString() + "°C"
    }
} catch (e: Exception) {
    "--"
}

// ---------------------------------------------------------------- scan

@Composable
fun ScanScreen() {
    val ctx = LocalContext.current
    fun open(cam: String, auto: Boolean) {
        ctx.startActivity(Intent(ctx, CameraActivity::class.java).putExtra("camera", cam).putExtra("auto", auto))
    }
    Column(
        Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(170.dp), contentAlignment = Alignment.Center) { NeyaOrb(Modifier.fillMaxSize()) }
        Spacer(Modifier.height(10.dp))
        Text("Photo Pictures/neya folder me save hogi", color = Ink.copy(alpha = 0.6f), fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))
        ScanButton("🤳  Front camera se photo") { open("front", true) }
        ScanButton("📷  Back camera se photo") { open("back", true) }
        ScanButton("🔁  Dono camera se photo") { open("both", true) }
        ScanButton("🎞  Camera kholo (manual)") { open("back", false) }
    }
}

@Composable
private fun ScanButton(text: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(54.dp)) { Text(text, fontSize = 16.sp) }
}

// ---------------------------------------------------------------- chat

@Composable
fun ChatScreen() {
    val ctx = LocalContext.current
    val msgs = remember { mutableStateListOf<Pair<Boolean, String>>() }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    fun send(t: String) {
        if (t.isBlank() || busy) return
        msgs.add(true to t)
        input = ""
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { GeminiChat.ask(ctx, msgs.toList()) }
            msgs.add(false to r)
            busy = false
        }
    }

    LaunchedEffect(Unit) {
        if (ChatSeed.text.isNotBlank()) {
            val t = ChatSeed.text
            ChatSeed.text = ""
            send(t)
        }
    }
    LaunchedEffect(msgs.size) {
        if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.lastIndex)
    }

    Column(Modifier.fillMaxSize()) {
        if (msgs.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Kuch bhi poochho, dost 💙", color = Ink.copy(alpha = 0.5f))
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).padding(horizontal = 16.dp), state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(msgs.size) { i ->
                    val (me, t) = msgs[i]
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (me) Arrangement.End else Arrangement.Start) {
                        Box(
                            Modifier.widthIn(max = 290.dp)
                                .shadow(8.dp, RoundedCornerShape(18.dp), ambientColor = Color(0xFF3A2E6E), spotColor = Color(0xFF3A2E6E))
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (me) Brush.verticalGradient(listOf(Color(0xFF5C9DFF), Blue))
                                    else Brush.verticalGradient(listOf(Color.White, Color(0xFFDDE6FF)))
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(18.dp)).padding(12.dp)
                        ) { Text(t, color = if (me) Color.White else Ink) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                colors = raisedColors(), shape = RoundedCornerShape(16.dp), value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f).raised(16),
                placeholder = { Text(if (busy) "neya soch rahi hai…" else "neya se kuch bhi poochho…") }
            )
            Spacer(Modifier.size(8.dp))
            Button(onClick = { send(input) }, enabled = !busy, modifier = Modifier.raised(26), colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Blue)) { Text("➤") }
        }
    }
}

// ---------------------------------------------------------------- memory

@Composable
fun MemoryScreen() {
    val ctx = LocalContext.current
    var notes by remember { mutableStateOf(Prefs.memories(ctx)) }
    var input by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                colors = raisedColors(), shape = RoundedCornerShape(16.dp), value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f).raised(16),
                placeholder = { Text("Koi yaad likho…") }
            )
            Spacer(Modifier.size(8.dp))
            Button(onClick = {
                if (input.isNotBlank()) {
                    Prefs.addMemory(ctx, input.trim())
                    notes = Prefs.memories(ctx)
                    input = ""
                }
            }) { Text("Save") }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(notes.size) { i ->
                Row(
                    Modifier.fillMaxWidth().raised(16).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(notes[i], color = Ink, modifier = Modifier.weight(1f))
                    Text("✕", color = Ink.copy(alpha = 0.5f), modifier = Modifier.clickable {
                        Prefs.removeMemory(ctx, i)
                        notes = Prefs.memories(ctx)
                    }.padding(8.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- settings

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    var key by remember { mutableStateOf(Prefs.geminiKey(ctx)) }
    var model by remember { mutableStateOf(Prefs.liveModel(ctx)) }
    var uname by remember { mutableStateOf(Prefs.userName(ctx)) }
    var game by remember { mutableStateOf(Prefs.gameAllowed(ctx)) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Voice alerts", fontWeight = FontWeight.Bold, color = Ink, fontSize = 16.sp)
        Spacer(Modifier.height(6.dp))
        IntruderSection()
        Spacer(Modifier.height(10.dp))
        Prefs.ALERTS.forEach { (k, label) ->
            var on by remember { mutableStateOf(Prefs.alertOn(ctx, k)) }
            Row(
                Modifier.fillMaxWidth().raised(16)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, color = Ink, modifier = Modifier.weight(1f))
                Switch(checked = on, onCheckedChange = { on = it; Prefs.setAlert(ctx, k, it) })
            }
            Spacer(Modifier.height(6.dp))
        }
        Button(onClick = { Speaker.speak(ctx, null, "नमस्ते, मैं neya हूँ। आवाज़ ठीक है ना?") }, modifier = Modifier.fillMaxWidth()) {
            Text("🔊  Awaaz test karo")
        }
        Spacer(Modifier.height(20.dp))
        Text("Kin apps ke call / message bolne hain", fontWeight = FontWeight.Bold, color = Ink, fontSize = 16.sp)
        Spacer(Modifier.height(6.dp))
        Msg.APPS.filter { Msg.installed(ctx, it) }.forEach { app ->
            var on by remember { mutableStateOf(Prefs.msgAppOn(ctx, app.id)) }
            Row(
                Modifier.fillMaxWidth().raised(16)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(app.label, color = Ink, modifier = Modifier.weight(1f))
                Switch(checked = on, onCheckedChange = { on = it; Prefs.setMsgApp(ctx, app.id, it) })
            }
            Spacer(Modifier.height(6.dp))
        }
        Button(
            onClick = { ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (Perms.notif(ctx)) "✓  Notification access chalu hai" else "Notification access chalu karo") }
        Spacer(Modifier.height(20.dp))
        Text("Gemini", fontWeight = FontWeight.Bold, color = Ink, fontSize = 16.sp)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            colors = raisedColors(), shape = RoundedCornerShape(16.dp), value = key, onValueChange = { key = it; Prefs.setGeminiKey(ctx, it) },
            modifier = Modifier.fillMaxWidth().raised(16), singleLine = true, label = { Text("API key") },
            visualTransformation = PasswordVisualTransformation()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            colors = raisedColors(), shape = RoundedCornerShape(16.dp), value = uname, onValueChange = { uname = it; Prefs.setUserName(ctx, it) },
            modifier = Modifier.fillMaxWidth().raised(16), singleLine = true,
            label = { Text("Mera naam (neya isi naam se bulayegi)") }
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            colors = raisedColors(), shape = RoundedCornerShape(16.dp), value = model, onValueChange = { model = it; Prefs.setLiveModel(ctx, it) },
            modifier = Modifier.fillMaxWidth().raised(16), singleLine = true,
            label = { Text("Live model (optional)") }, placeholder = { Text("auto") }
        )
        Spacer(Modifier.height(20.dp))
        Text("Game helper", fontWeight = FontWeight.Bold, color = Ink, fontSize = 16.sp)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().raised(16)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Meri jagah game khelne do", color = Ink)
                Text("Bolo: 'meri jagah game khelo'. neya screenshot dekhkar tap/swipe se khelegi. " +
                    "Online games (jaise Free Fire) me auto-play se account ban ho sakta hai.", color = Ink.copy(alpha = 0.55f), fontSize = 11.5.sp)
            }
            Switch(checked = game, onCheckedChange = { game = it; Prefs.setGameAllowed(ctx, it) })
        }
        Spacer(Modifier.height(20.dp))
        Text("neya V${BuildConfig.VERSION_NAME}", color = Ink.copy(alpha = 0.5f))
    }
}

// ---------------------------------------------------------------- photos

private fun loadPhotos(ctx: Context): List<Uri> {
    val out = mutableListOf<Uri>()
    val base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    try {
        ctx.contentResolver.query(
            base, arrayOf(MediaStore.Images.Media._ID),
            "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?", arrayOf("%Pictures/neya%"),
            "${MediaStore.Images.Media.DATE_ADDED} DESC"
        )?.use { c ->
            val idx = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            while (c.moveToNext()) out.add(ContentUris.withAppendedId(base, c.getLong(idx)))
        }
    } catch (e: Exception) { }
    return out
}

@Composable
fun PhotosScreen() {
    val ctx = LocalContext.current
    val photos = remember { loadPhotos(ctx) }
    if (photos.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Abhi koi photo nahi hai.\nScan tab se photo kheencho 📷", color = Ink.copy(alpha = 0.5f), textAlign = TextAlign.Center)
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3), modifier = Modifier.fillMaxSize().padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(photos) { uri ->
            val bmp by produceState<ImageBitmap?>(null, uri) {
                value = withContext(Dispatchers.IO) {
                    try {
                        ctx.contentResolver.loadThumbnail(uri, android.util.Size(300, 300), null).asImageBitmap()
                    } catch (e: Exception) {
                        null
                    }
                }
            }
            Box(Modifier.aspectRatio(1f).raised(12)) {
                bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
    }
}

// ---------------------------------------------------------------- info pages

@Composable
fun InfoScreen(title: String) {
    val body = when (title) {
        "Privacy Policy" ->
            "neya tumhari privacy ka dhyaan rakhti hai.\n\n" +
                "• Gemini API key sirf tumhare phone me save hoti hai.\n" +
                "• Live call ke dauran tumhari awaaz Google Gemini ko bheji jaati hai taaki jawab mil sake.\n" +
                "• Photos sirf tumhare phone ke Pictures/neya folder me rehti hain.\n" +
                "• System alerts (torch, battery, network, call) phone par hi offline bole jaate hain."
        "About" -> "neya V${BuildConfig.VERSION_NAME}\n\nTumhari hands-free AI dost — live baatcheet, 24x7 voice alerts aur camera."
        "Upgrade" -> "Naye version ka update isi site se aata hai: ${UpdateChecker.PAGE}"
        "Notifications" -> "neya 24x7 notification me chalti rehti hai taaki system alerts kabhi miss na ho."
        else -> "Ye section jaldi aa raha hai. Tab tak neya se Chat ya Live call me poochh lo 💙"
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Medium, color = Ink)
        Spacer(Modifier.height(12.dp))
        Text(body, color = Ink.copy(alpha = 0.8f), lineHeight = 22.sp)
        if (title == "About") {
            val ctx = LocalContext.current
            Spacer(Modifier.height(20.dp))
            Text("Developer", fontWeight = FontWeight.Bold, color = Ink, fontSize = 16.sp)
            Spacer(Modifier.height(6.dp))
            Text(Dev.NAME, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = Ink)
            Text(Dev.PLACE, color = Ink.copy(alpha = 0.7f))
            Spacer(Modifier.height(12.dp))
            listOf("▶  YouTube" to Dev.YOUTUBE, "📷  Instagram" to Dev.INSTAGRAM, "👍  Facebook" to Dev.FACEBOOK).forEach { (l, u) ->
                Button(
                    onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) { Text(l) }
            }
        }
    }
}


/** 3D jaisa ubhra hua card/button: parchhai + upar se chamak + kinare ki roshni. */
fun Modifier.raised(radius: Int = 20): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    return this
        .shadow(18.dp, shape, ambientColor = Color(0xFF2A1F5E), spotColor = Color(0xFF2A1F5E))
        .clip(shape)
        .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFEAF0FF), Color(0xFFC3D0F5))))
        .border(2.dp, Brush.verticalGradient(listOf(Color.White, Color(0xFF7F92D0))), shape)
}


/** Phone jhukane par (accelerometer) cheezein halka 3D ghoomti hain. Returns (x, y) in -1..1 */
@Composable
fun rememberTilt(): androidx.compose.runtime.State<Pair<Float, Float>> {
    val ctx = LocalContext.current
    val st = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0f to 0f) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        val sm = ctx.getSystemService(android.content.Context.SENSOR_SERVICE) as android.hardware.SensorManager
        val sensor = sm.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
        var fx = 0f
        var fy = 0f
        val l = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(e: android.hardware.SensorEvent) {
                val tx = (e.values[0] / 6f).coerceIn(-1f, 1f)
                val ty = ((e.values[1] - 5f) / 6f).coerceIn(-1f, 1f)
                fx += (tx - fx) * 0.12f
                fy += (ty - fy) * 0.12f
                st.value = fx to fy
            }
            override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(l, sensor, android.hardware.SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm.unregisterListener(l) }
    }
    return st
}

fun Modifier.tiltLayer(tilt: androidx.compose.runtime.State<Pair<Float, Float>>, strength: Float = 1f): Modifier =
    this.graphicsLayer {
        val (x, y) = tilt.value
        rotationY = -x * 12f * strength
        rotationX = -y * 12f * strength
        cameraDistance = 14f * density
    }


@Composable
fun raisedColors() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
    focusedTextColor = Ink, unfocusedTextColor = Ink
)

/** Settings: galat password par chor alert (device admin). */
@Composable
fun IntruderSection() {
    val ctx = LocalContext.current
    val dpm = ctx.getSystemService(android.app.admin.DevicePolicyManager::class.java)
    val cn = android.content.ComponentName(ctx, NeyaAdmin::class.java)
    var admin by remember { mutableStateOf(dpm.isAdminActive(cn)) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val ob = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) admin = dpm.isAdminActive(cn)
        }
        lifecycle.addObserver(ob)
        onDispose { lifecycle.removeObserver(ob) }
    }
    Column(Modifier.fillMaxWidth().raised(16).padding(14.dp)) {
        Text("Chor alert (galat password)", fontWeight = FontWeight.Bold, color = Ink, fontSize = 16.sp)
        Text(
            "Koi phone unlock karte waqt 2 baar galat password/PIN/pattern dale to neya aage ke camera se chupke photo " +
                "khinchegi (Pictures/neya) aur bolegi: \"aapka phone nahi hai, aap rakh dijiye\". " +
                "Iske liye Device admin chalu karna padta hai.",
            color = Ink.copy(alpha = 0.7f), fontSize = 13.sp
        )
        Spacer(Modifier.height(8.dp))
        if (admin) Text("✓ Chalu hai", color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
        else Button(onClick = {
            ctx.startActivity(
                android.content.Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, cn)
                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Galat password par chor alert ke liye")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }) { Text("Chalu karo") }
    }
}
