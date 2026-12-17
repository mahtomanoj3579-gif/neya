package com.neya.assistant

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.Manifest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

object Persona {
    const val TEXT = "Tum neya ho — ek pyaari, caring, meethi ladki, jo user ki girlfriend jaisi close dost hai. " +
        "Hamesha natural Hindi/Hinglish me, chhote, mithe aur dostana jawab do; kabhi kabhi 'jaan' ya 'dost' bolo. " +
        "Tumhara naam sirf neya hai. Tumhare paas phone control karne ke tools hain: photo (front/back camera), " +
        "koi bhi app kholna, YouTube par gaana search karke chalana (youtube_search), screen padhna, click, type, scroll, " +
        "call lagana, torch, aur music play/pause/next. User kuch bhi karne ko kahe to pehle tool use karo, phir " +
        "ek chhote vaakya me batao ki kya kiya. Kisi app me aage badhna ho to read_screen se dekho aur click_text/type_text use karo."
}

object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(70, TimeUnit.SECONDS)
        .build()

    fun get(url: String): String {
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            return r.body?.string().orEmpty()
        }
    }
}

fun startAlertService(c: Context) {
    try {
        ContextCompat.startForegroundService(c, Intent(c, AlertService::class.java))
    } catch (e: Exception) { }
}

object ChatSeed {
    var text by mutableStateOf("")
}

/** Live call ka state — UI ka mic button yahin se chalta hai. */
object LiveController {
    var active by mutableStateOf(false)
    var status by mutableStateOf("Mic dabao aur baat shuru karo")
    private var live: GeminiLive? = null

    /** User ne mic button se band kiya hai — dobara dabane tak auto-start nahi hoga. */
    @Volatile var pausedByUser = false
    @Volatile var lastEnd = 0L
    @Volatile var lastFailed = false

    fun toggle(ctx: Context) {
        if (active) {
            pausedByUser = true
            stop()
        } else {
            pausedByUser = false
            start(ctx)
        }
    }

    fun start(ctx: Context, alwaysOn: Boolean = false) {
        val app = ctx.applicationContext
        if (active) return
        if (Prefs.geminiKey(app).isBlank()) {
            status = "Pehle Settings me Gemini key daalo"
            return
        }
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            status = "Mic permission chahiye"
            return
        }
        active = true
        status = "Connect ho rahi hoon…"
        live = GeminiLive(
            app,
            alwaysOn,
            { s -> status = s },
            {
                active = false
                lastEnd = System.currentTimeMillis()
                lastFailed = status.startsWith("Connect nahi")
                if (!lastFailed) status = "Mic dabao aur baat shuru karo"
            }
        ).also { it.start() }
    }

    fun stop() {
        val l = live
        live = null
        l?.stop()
        active = false
    }
}

object UpdateState {
    var locked by mutableStateOf(false)
    var link by mutableStateOf(UpdateChecker.PAGE)
}

/**
 * apk-update-site.onrender.com se latest version check.
 * Site par V3.0.0 (ya "Version 3") dikhte hi app permanent lock ho jaata hai,
 * jab tak installed version >= latest na ho.
 */
object UpdateChecker {
    const val PAGE = "https://apk-update-site.onrender.com/"
    private val MIN_FORCE = intArrayOf(3, 0, 0)

    private fun ver(s: String): IntArray {
        val p = s.trim().removePrefix("V").removePrefix("v").split(".")
        return IntArray(3) { p.getOrNull(it)?.toIntOrNull() ?: 0 }
    }

    private fun cmp(a: IntArray, b: IntArray): Int {
        for (i in 0..2) if (a[i] != b[i]) return a[i].compareTo(b[i])
        return 0
    }

    private fun latest(html: String): IntArray? {
        var best: IntArray? = null
        Regex("(?i)\\b(?:v|version\\s*)(\\d+)\\.(\\d+)\\.(\\d+)").findAll(html).forEach {
            val v = intArrayOf(it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toInt())
            if (best == null || cmp(v, best!!) > 0) best = v
        }
        if (Regex("(?i)\\bversion\\s*3\\b").containsMatchIn(html)) {
            val v = intArrayOf(3, 0, 0)
            if (best == null || cmp(v, best!!) > 0) best = v
        }
        return best
    }

    private fun apkLink(html: String): String {
        val m = Regex("(?i)href\\s*=\\s*[\"']([^\"']+?\\.apk[^\"']*)[\"']").find(html)
        return try {
            if (m != null) URI(PAGE).resolve(m.groupValues[1]).toString() else PAGE
        } catch (e: Exception) {
            PAGE
        }
    }

    /** App start par saved lock state load. */
    fun load(c: Context) {
        val cur = ver(BuildConfig.VERSION_NAME)
        if (Prefs.forceUpdate(c) && cmp(cur, MIN_FORCE) >= 0) {
            Prefs.setForceUpdate(c, false, "")
        }
        UpdateState.locked = Prefs.forceUpdate(c)
        UpdateState.link = Prefs.updateLink(c).ifBlank { PAGE }
    }

    /** Har app open / background se wapas aane par chalta hai. */
    fun refresh(c: Context) {
        val app = c.applicationContext
        Thread {
            try {
                val html = Http.get(PAGE)
                val latest = latest(html) ?: return@Thread
                val cur = ver(BuildConfig.VERSION_NAME)
                if (cmp(latest, MIN_FORCE) >= 0 && cmp(latest, cur) > 0) {
                    val link = apkLink(html)
                    Prefs.setForceUpdate(app, true, link)
                    UpdateState.link = link
                    UpdateState.locked = true
                } else if (cmp(cur, latest) >= 0) {
                    Prefs.setForceUpdate(app, false, "")
                    UpdateState.locked = false
                }
            } catch (e: Exception) { }
        }.start()
    }
}
