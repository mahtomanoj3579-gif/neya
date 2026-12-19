package com.neya.assistant

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Gemini Multimodal Live API (WebSocket) — live call jaisi baatcheet.
 * Mic 16kHz PCM -> Gemini, Gemini 24kHz PCM -> speaker. Barge-in: 'interrupted' aate hi playback flush.
 */
class GeminiLive(
    private val ctx: Context,
    private val alwaysOn: Boolean,
    private val onStatus: (String) -> Unit,
    private val onEnd: () -> Unit
) {
    companion object {
        // Pehla model chalega, na chale to agla try hota hai. Settings me custom model bhi de sakte ho.
        val DEFAULT_MODELS = listOf(
            "gemini-2.5-flash-native-audio-preview-09-2025",
            "gemini-live-2.5-flash-preview",
            "gemini-2.0-flash-live-001"
        )
    }

    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val models: List<String> =
        (listOfNotNull(
            Prefs.liveModel(ctx).ifBlank { null },
            // pichhli baar jo model chala wahi pehle (fallback ka intezaar nahi)
            ctx.getSharedPreferences("neya_prefs", Context.MODE_PRIVATE).getString("live_ok_model", null)
        ) + DEFAULT_MODELS).distinct()

    private var modelIdx = 0
    private var ws: WebSocket? = null
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    @Volatile private var running = false
    @Volatile private var ready = false
    @Volatile private var lastAudio = 0L
    @Volatile private var activeUntil = 0L
    private var glowOn = false
    private var micThread: Thread? = null

    fun start() {
        running = true
        ready = false
        modelIdx = 0
        if (!alwaysOn) glow(true)
        initTrack()
        connect()
    }

    fun stop() {
        if (!running) return
        running = false
        ready = false
        try { ws?.close(1000, "bye") } catch (e: Exception) { }
        ws = null
        try { record?.stop() } catch (e: Exception) { }
        try { record?.release() } catch (e: Exception) { }
        record = null
        try { track?.stop() } catch (e: Exception) { }
        try { track?.release() } catch (e: Exception) { }
        track = null
        glowOn = false
        GlowOverlay.hide(ctx)
        onEnd()
    }

    private fun glow(on: Boolean) {
        if (on == glowOn) return
        glowOn = on
        if (on) GlowOverlay.show(ctx) else GlowOverlay.hide(ctx)
    }

    private fun initTrack() {
        val rate = 24000
        val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(rate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(min, 4096) * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build()
        // seedha loudspeaker (upar wale earpiece se nahi)
        try {
            val am = ctx.getSystemService(android.media.AudioManager::class.java)
            val sp = am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)
                .firstOrNull { it.type == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            if (sp != null) track?.setPreferredDevice(sp)
        } catch (e: Exception) { }
        track?.play()
    }

    private fun connect() {
        val key = Prefs.geminiKey(ctx)
        val url = "wss://generativelanguage.googleapis.com/ws/" +
            "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$key"
        onStatus("Connect ho rahi hoon…")
        ws = client.newWebSocket(Request.Builder().url(url).build(), listener)
    }

    private fun nextModelOrFail(msg: String) {
        if (!running) return
        if (!ready && modelIdx < models.lastIndex) {
            modelIdx++
            try { ws?.cancel() } catch (e: Exception) { }
            connect()
        } else {
            onStatus("Connect nahi hua: $msg")
            stop()
        }
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (webSocket !== ws) return
            webSocket.send(setupMessage())
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (webSocket !== ws) return
            handle(text)
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            if (webSocket !== ws) return
            handle(bytes.utf8())
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (webSocket !== ws) return
            nextModelOrFail(t.message ?: "network error")
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (webSocket !== ws) return
            if (running) nextModelOrFail(if (reason.isNotBlank()) reason else "closed $code")
        }
    }

    private fun str(desc: String, enum: List<String>? = null): JSONObject =
        JSONObject().put("type", "STRING").put("description", desc).also {
            if (enum != null) it.put("enum", JSONArray(enum))
        }

    private fun bool(desc: String): JSONObject = JSONObject().put("type", "BOOLEAN").put("description", desc)

    private fun fn(name: String, desc: String, props: JSONObject? = null, required: List<String> = emptyList()): JSONObject {
        val o = JSONObject().put("name", name).put("description", desc)
        if (props != null) {
            o.put("parameters", JSONObject().put("type", "OBJECT").put("properties", props).put("required", JSONArray(required)))
        }
        return o
    }

    private fun num(desc: String): JSONObject = JSONObject().put("type", "NUMBER").put("description", desc)

    private fun tools(): JSONArray = JSONArray()
        .put(fn("take_photo", "Front/back camera se photo kheench kar Pictures/neya me save karo.",
            JSONObject().put("camera", str("kaun sa camera", listOf("front", "back", "both"))), listOf("camera")))
        .put(fn("open_app", "Phone ka koi bhi app kholo (YouTube, WhatsApp, Instagram, Chrome, ChatGPT...). App ka naam English me do.",
            JSONObject().put("app_name", str("app ka naam")), listOf("app_name")))
        .put(fn("youtube_search", "YouTube par search karo aur results ke naam wapas lo. Phir click_nth_video se sahi wala chalao.",
            JSONObject().put("query", str("gaane/video/artist ka naam")), listOf("query")))
        .put(fn("click_nth_video", "YouTube search results me n-wa video chalao (1 = pehla).",
            JSONObject().put("index", num("kaun sa result, 1 se shuru")), listOf("index")))
        .put(fn("read_screen", "Screen par dikh rahe text aur buttons padho."))
        .put(fn("look_screen", "Screen ka screenshot lekar dekho (jab text se kaafi na ho, ya game/photo/design samajhna ho)."))
        .put(fn("click_text", "Screen par diye gaye text/button par tap karo.",
            JSONObject().put("text", str("button ya text jo screen par dikh raha hai")), listOf("text")))
        .put(fn("type_text", "Screen ke text box me text likho; submit=true par enter dabao.",
            JSONObject().put("text", str("likhne wala text")).put("submit", bool("enter dabana hai")), listOf("text")))
        .put(fn("press_key", "System button dabao.",
            JSONObject().put("key", str("kaun si key", listOf("back", "home", "recents", "notifications"))), listOf("key")))
        .put(fn("scroll", "Screen ko upar ya neeche scroll karo.",
            JSONObject().put("direction", str("disha", listOf("up", "down"))), listOf("direction")))
        .put(fn("tap_xy", "Screen par ek point par tap karo. x,y 0-1000 scale par (x left->right, y upar->neeche).",
            JSONObject().put("x", num("0-1000")).put("y", num("0-1000")), listOf("x", "y")))
        .put(fn("swipe_xy", "Screen par ek point se doosre tak swipe karo. Sab values 0-1000 scale par.",
            JSONObject().put("x1", num("start x")).put("y1", num("start y")).put("x2", num("end x")).put("y2", num("end y")),
            listOf("x1", "y1", "x2", "y2")))
        .put(fn("hold_xy", "Ek point ko dabaye rakho (milliseconds tak). 0-1000 scale.",
            JSONObject().put("x", num("0-1000")).put("y", num("0-1000")).put("ms", num("kitni der, ms")), listOf("x", "y", "ms")))
        .put(fn("wait", "Kuch second ruko (page load hone ke liye).",
            JSONObject().put("seconds", num("1 se 10")), listOf("seconds")))
        .put(fn("call_contact", "Contact ke naam ya phone number par seedha call lagao.",
            JSONObject().put("name_or_number", str("contact ka naam ya number")), listOf("name_or_number")))
        .put(fn("send_whatsapp", "WhatsApp par kisi ko message bhejo (naam ya number se).",
            JSONObject().put("name_or_number", str("contact ka naam ya number")).put("text", str("message")),
            listOf("name_or_number", "text")))
        .put(fn("send_sms", "SMS bhejo (naam ya number se).",
            JSONObject().put("name_or_number", str("contact ka naam ya number")).put("text", str("message")),
            listOf("name_or_number", "text")))
        .put(fn("open_url", "Browser me link kholo.",
            JSONObject().put("url", str("poora link")), listOf("url")))
        .put(fn("flashlight", "Torch on ya off karo.",
            JSONObject().put("on", bool("true=on, false=off")), listOf("on")))
        .put(fn("media_control", "Chal rahe gaane/video ko play-pause, next ya previous karo.",
            JSONObject().put("action", str("action", listOf("play_pause", "next", "previous"))), listOf("action")))
        .put(fn("answer_call", "Jo call abhi ring ho rahi hai use utha lo (receive karo)."))
        .put(fn("end_call", "Ring ho rahi call ko reject karo ya chal rahi call kaat do."))
        .put(fn("see_photo", "Camera se photo kheench kar khud dekho (taaki bata sako ki usme kya hai).",
            JSONObject().put("camera", str("kaun sa camera", listOf("front", "back"))), listOf("camera")))
        .put(fn("crop_doctor", "Fasal / sabzi / ped-paudhe ki photo kheench kar bimari, keet, dawa (naam, matra, kimat) pata karo.",
            JSONObject().put("camera", str("kaun sa camera", listOf("back", "front")))
                .put("question", str("user ka sawaal, jaise 'is patte par kya bimari hai'")), listOf("camera")))
        .put(fn("game_mode", "Game mode on/off. On hone par har ~1.5 sec me screenshot milta hai aur tum tap/swipe se game khelti ho.",
            JSONObject().put("on", bool("true=shuru, false=band")), listOf("on")))

    private fun setupMessage(): String {
        val decls = tools()
        val setup = JSONObject()
            .put("model", "models/" + models[modelIdx])
            .put(
                "generationConfig", JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .also {
                        // soch-vichar (thinking) band: jawab turant shuru
                        if (models[modelIdx].contains("native-audio"))
                            it.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
                    }
                    .put(
                        "speechConfig", JSONObject().put(
                            "voiceConfig", JSONObject().put(
                                "prebuiltVoiceConfig", JSONObject().put("voiceName", "Aoede")
                            )
                        )
                    )
            )
            .put(
                "systemInstruction", JSONObject().put(
                    "parts", JSONArray().put(JSONObject().put("text", Persona.text(ctx)))
                )
            )
            .put(
                "realtimeInputConfig", JSONObject().put(
                    "automaticActivityDetection", JSONObject()
                        .put("startOfSpeechSensitivity", "START_SENSITIVITY_HIGH")
                        .put("endOfSpeechSensitivity", "END_SENSITIVITY_HIGH")
                        .put("prefixPaddingMs", 10)
                        .put("silenceDurationMs", 250)
                )
            )
            .put("tools", JSONArray().put(JSONObject().put("functionDeclarations", decls)))
        return JSONObject().put("setup", setup).toString()
    }

    private fun handle(msg: String) {
        val j = try { JSONObject(msg) } catch (e: Exception) { return }

        if (j.has("setupComplete")) {
            ready = true
            ctx.getSharedPreferences("neya_prefs", Context.MODE_PRIVATE).edit().putString("live_ok_model", models[modelIdx]).apply()
            lastAudio = System.currentTimeMillis()
            onStatus("Bolo, main sun rahi hoon…")
            startMic()
            Thread {
                while (running) {
                    try {
                        if (LiveController.gameMode) {
                            NeyaAccessibilityService.instance?.screenshotJpeg { b -> if (b != null) sendFrame(b) }
                        }
                        Thread.sleep(1500)
                    } catch (e: Exception) { }
                }
            }.start()
            return
        }

        j.optJSONObject("serverContent")?.let { sc ->
            if (sc.optBoolean("interrupted")) flushTrack()
            val parts = sc.optJSONObject("modelTurn")?.optJSONArray("parts")
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val data = parts.optJSONObject(i)?.optJSONObject("inlineData")?.optString("data")
                    if (!data.isNullOrEmpty()) {
                        lastAudio = System.currentTimeMillis()
                        activeUntil = lastAudio + 1500
                        val bytes = Base64.decode(data, Base64.DEFAULT)
                        try { track?.write(bytes, 0, bytes.size) } catch (e: Exception) { }
                    }
                }
            }
        }

        j.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { calls ->
            for (i in 0 until calls.length()) {
                val c = calls.getJSONObject(i)
                val id = c.optString("id")
                val name = c.optString("name")
                val args = c.optJSONObject("args")
                // lamba kaam audio rokta na ho isliye alag thread me
                Thread {
                    val result = try { Actions.run(ctx, name, args, this) } catch (e: Exception) { "error: ${e.message}" }
                    val resp = JSONObject().put("id", id).put("name", name)
                        .put("response", JSONObject().put("result", result))
                    ws?.send(
                        JSONObject().put(
                            "toolResponse",
                            JSONObject().put("functionResponses", JSONArray().put(resp))
                        ).toString()
                    )
                }.start()
            }
        }
    }

    fun sendContext(text: String) {
        val turn = JSONObject().put("role", "user")
            .put("parts", JSONArray().put(JSONObject().put("text", text)))
        ws?.send(
            JSONObject().put(
                "clientContent",
                JSONObject().put("turns", JSONArray().put(turn)).put("turnComplete", false)
            ).toString()
        )
    }

    fun sendFrame(jpeg: ByteArray) {
        val b64 = Base64.encodeToString(jpeg, Base64.NO_WRAP)
        ws?.send("{\"realtimeInput\":{\"video\":{\"data\":\"$b64\",\"mimeType\":\"image/jpeg\"}}}")
    }

    private fun flushTrack() {
        try {
            track?.pause()
            track?.flush()
            track?.play()
        } catch (e: Exception) { }
    }

    private fun startMic() {
        if (micThread != null) return
        val rate = 16000
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 4096) * 2
            )
        } catch (e: Exception) {
            onStatus("Mic nahi khula")
            stop()
            return
        }
        try {
            if (AcousticEchoCanceler.isAvailable()) {
                AcousticEchoCanceler.create(rec.audioSessionId)?.enabled = true
            }
        } catch (e: Exception) { }
        record = rec
        try {
            rec.startRecording()
        } catch (e: Exception) {
            onStatus("Mic nahi khula")
            stop()
            return
        }
        micThread = Thread {
            val buf = ByteArray(640)
            while (running) {
                if (!alwaysOn && ready && System.currentTimeMillis() - lastAudio > 45000) {
                    stop()
                    break
                }
                val n = rec.read(buf, 0, buf.size)
                if (n > 0 && alwaysOn) {
                    // bolne par hi screen ka glow chale (user ya neya jab bol rahe hon)
                    var peak = 0
                    var i = 0
                    while (i + 1 < n) {
                        val v = Math.abs(((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xFF)).toShort().toInt())
                        if (v > peak) peak = v
                        i += 2
                    }
                    val now = System.currentTimeMillis()
                    if (peak > 3000) activeUntil = maxOf(activeUntil, now + 2500)
                    glow(now < activeUntil)
                }
                if (n > 0 && ready) {
                    val b64 = Base64.encodeToString(buf, 0, n, Base64.NO_WRAP)
                    ws?.send(
                        "{\"realtimeInput\":{\"audio\":{\"data\":\"$b64\",\"mimeType\":\"audio/pcm;rate=16000\"}}}"
                    )
                } else if (n < 0) break
            }
        }.also { it.start() }
    }
}

/** Text chat / photo ke liye REST (busy/503 par dusre model se retry). */
object GeminiChat {
    private val MODELS = listOf("gemini-flash-latest", "gemini-2.5-flash", "gemini-2.0-flash", "gemini-flash-lite-latest")

    fun ask(ctx: Context, history: List<Pair<Boolean, String>>): String {
        val contents = JSONArray()
        history.forEach { (me, t) ->
            contents.put(
                JSONObject().put("role", if (me) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", t)))
            )
        }
        return post(ctx, Persona.text(ctx), contents)
    }

    fun askImage(ctx: Context, jpeg: ByteArray, prompt: String, system: String): String {
        val parts = JSONArray()
            .put(
                JSONObject().put(
                    "inline_data",
                    JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))
                )
            )
            .put(JSONObject().put("text", prompt))
        val contents = JSONArray().put(JSONObject().put("role", "user").put("parts", parts))
        return post(ctx, system, contents)
    }

    private fun post(ctx: Context, system: String, contents: JSONArray): String {
        val key = Prefs.geminiKey(ctx)
        if (key.isBlank()) return "Pehle Settings me Gemini key daalo, dost."
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", contents)
            .toString()
        var lastCode = 0
        var lastMsg = ""
        for (round in 0..1) {
            for (m in MODELS) {
                try {
                    val req = Request.Builder()
                        .url("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$key")
                        .post(body.toRequestBody("application/json".toMediaType()))
                        .build()
                    Http.client.newCall(req).execute().use { r ->
                        val s = r.body?.string().orEmpty()
                        if (r.isSuccessful) {
                            return JSONObject(s).getJSONArray("candidates").getJSONObject(0)
                                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
                        }
                        lastCode = r.code
                        lastMsg = try { JSONObject(s).getJSONObject("error").getString("message") } catch (e: Exception) { "" }
                        if (r.code == 400 || r.code == 401 || r.code == 403) {
                            return "Gemini error ${r.code}: ${lastMsg.take(120)}"
                        }
                    }
                } catch (e: Exception) {
                    lastMsg = e.message.orEmpty()
                }
                try { Thread.sleep(500) } catch (e: Exception) { }
            }
            try { Thread.sleep(1500) } catch (e: Exception) { }
        }
        return "Gemini abhi busy hai ($lastCode). Thodi der baad dobara try karo."
    }
}
