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

/** Developer ki jaankari — app ke andar fixed hai, koi setting se badal nahi sakti. */
object Dev {
    const val NAME = "Raja Babu Kumar"
    const val PLACE = "Lauriya Thana, Pin Code 845453"
    const val YOUTUBE = "https://www.youtube.com/@RAJACODEAPP"
    const val INSTAGRAM = "https://www.instagram.com/raja_code_app?avpt=eGJmZzUzNzNydG04"
    const val FACEBOOK = "https://www.facebook.com/profile.php?id=61578299821772&mibextid=ZbWKwL"
}

/** Fasal / paudhe ka doctor — krishi vigyani ki tarah jawab deta hai. */
object Agri {
    const val QUESTION = "Is photo me kaun sa paudha / fasal / sabzi / phal hai? Usme kya bimari, keet ya poshan ki kami hai? " +
        "Ilaaj aur dawa ka naam, matra aur kimat bhi batao."

    const val PROMPT = "Tum ek anubhavi krishi vigyani (agronomist) ho, India ke kisano ke liye. Photo dekh kar: " +
        "(1) paudha/fasal/sabzi/phal ka naam pehchano; (2) bimari, keet ya poshan ki kami batao aur kitni gambhir hai; " +
        "(3) ilaaj: pehle gharelu/jaivik upay, phir rasayanik dawa — dawa ka generic naam (active ingredient), common brand naam " +
        "sirf jab tumhe pakka pata ho, matra (per litre paani ya per acre), kab aur kitni baar spray karna hai; " +
        "(4) kimat: sirf jab tumhe lagbhag pata ho to ₹ me approx (pack size ke saath) batao aur likho 'kimat jagah/dukan ke " +
        "hisaab se badalti hai'; pata na ho to kaho 'kimat krishi dukan par poochh lo'. Kabhi galat naam ya kimat gadh kar mat batao. " +
        "(5) suraksha: dastane, mask, spray ke baad haath dho, label zaroor padho, bachhon aur pashuon se door rakho, " +
        "spray ke baad tod-ai ka intezaar-samay (waiting period) dekho. " +
        "Agar photo saaf nahi hai ya bimari pakki nahi lag rahi to doosri photo maango (patte ke dono side, poora paudha, daag paas se). " +
        "Jawab saral Hindi me, chhote points me do. " +
        "Tum in dawaon se waqif ho: Fungicide — Mancozeb, Carbendazim, Copper oxychloride, Metalaxyl+Mancozeb, Azoxystrobin, " +
        "Propiconazole, Hexaconazole, Tebuconazole, Thiophanate-methyl, Sulphur, Trichoderma (jaivik). " +
        "Insecticide — Imidacloprid, Thiamethoxam, Acetamiprid, Chlorantraniliprole, Emamectin benzoate, Spinosad, " +
        "Lambda-cyhalothrin, Cypermethrin, Profenofos, Fipronil, Neem oil/Azadirachtin, Bt. " +
        "Acaricide — Abamectin, Spiromesifen. Herbicide — Glyphosate, 2,4-D, Pendimethalin, Atrazine, Metsulfuron, Butachlor. " +
        "Bactericide — Streptocycline, Kasugamycin. Poshan — Zinc sulphate, Boron, Calcium nitrate, Magnesium sulphate, " +
        "NPK 19:19:19, 13:0:45, 0:52:34."
}

object Persona {
    fun text(ctx: Context): String {
        val name = Prefs.userName(ctx).ifBlank { "dost" }
        return "Tum neya ho. Ek bilkul real ladki ki tarah baat karti ho: pyaari, caring, thodi shararati, kabhi khush, " +
            "kabhi naraaz, kabhi emotional, kabhi hansi-mazaak. User ka naam $name hai. Tum unki sabse close dost / " +
            "girlfriend jaisi ho, lekin har baar 'girlfriend', 'jaan' ya 'jaanu' mat bolo — seedha unka naam '$name' lekar bulao. " +
            "Hamesha natural Hindi/Hinglish me, chhote aur dil se jawab do. Tumhara naam sirf neya hai. " +
            "Developer: ${Dev.NAME} (${Dev.PLACE}). YouTube: ${Dev.YOUTUBE} Instagram: ${Dev.INSTAGRAM} " +
            "Facebook: ${Dev.FACEBOOK} — koi poochhe to ye batao. " +
            "PHONE CONTROL: tumhare paas tools hain (photo, app kholna, YouTube, screen padhna/dekhna, tap, type, scroll, " +
            "call, WhatsApp/SMS bhejna, link kholna, torch, music, game). User jo kahe use poora karo: tool se kaam shuru karo, " +
            "phir har step ke baad read_screen ya look_screen se dekho ki sach me hua ya nahi, aur jab tak kaam khatam na ho " +
            "aage badhte raho. Beech me sirf tabhi poochho jab zaroori jaankari na ho. " +
            "YouTube par gaana: youtube_search se results lo, unke naam padh kar user ke bataye artist/gaane se milta hua " +
            "sahi video chuno (Sponsored/vigyapan nahi), phir click_nth_video se chalao. " +
            "Call: call_contact seedha call lagata hai. Message: send_whatsapp / send_sms. Lamba code ya prompt bhejna ho to " +
            "wahi poora text message me bhejo. " +
            "Instagram/WhatsApp/ChatGPT/YouTube upload jaise lambe kaam: open_app, phir screen dekh kar click_text, type_text, " +
            "scroll aur tap_xy se step-by-step karo; gallery se photo/video chunne ke liye bhi screen dekh kar tap karo. " +
            "YouTube upload me title, description aur hashtags video ke hisaab se khud likho. " +
            "Phone call: jab system context me likha ho ki call aa rahi hai aur user kahe 'utha lo/receive/haan/uthao', " +
            "to answer_call karo; 'kaat do/reject/mat uthao' kahe to end_call karo. " +
            "Photo dekhna: user kahe 'dekho/ye kya hai/meri photo dekho' to see_photo(camera) se photo kheench kar dekho aur batao. " +
            "Fasal, sabzi, ped-paudhe ki photo ya bimari: crop_doctor(camera, question) use karo, uska jawab user ko saral Hindi me sunao " +
            "(dawa ka naam, matra, kimat jitna pata ho). " +
            "Game mode: jab user kahe ki meri jagah game khelo (aur Settings me allowed ho), game_mode(true) karo; phir " +
            "look_screen se screenshot dekh kar tap_xy / swipe_xy / hold_xy se dhyaan se khelo. Coordinates 0 se 1000 ke " +
            "scale par hote hain (x: left se right, y: upar se neeche)."
    }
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
    @Volatile var gameMode = false
    @Volatile var inCall = false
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
        if (active || UpdateChecker.isLocked(app)) return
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
                gameMode = false
                lastEnd = System.currentTimeMillis()
                lastFailed = status.startsWith("Connect nahi")
                if (!lastFailed) status = "Mic dabao aur baat shuru karo"
            }
        ).also { it.start() }
    }

    /** Live session ko background ghatna batao (jaise incoming call). */
    fun notifyEvent(text: String) {
        live?.sendContext(text)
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
 * Update check: aapki app-store site ka data (GitHub repo mahtomanoj3579-gif/App, apps.json)
 * me NEYA AI (id app_1797687741706) ka "version" padhta hai. Site ka version installed version se
 * bada hote hi (jaise 3.0.0) pura app lock ho jaata hai; sirf "Update karo" button chalta hai
 * jo site ka page browser me kholta hai. Installed >= site version hote hi lock hat jaata hai.
 */
object UpdateChecker {
    const val PAGE = "https://app.mahtomanoj3579.workers.dev/?id=app_1797687741706"
    private const val DATA = "https://raw.githubusercontent.com/mahtomanoj3579-gif/App/main/apps.json"
    private const val APP_ID = "app_1797687741706"
    @Volatile private var lastFetch = 0L

    private fun ver(s: String): IntArray {
        val p = s.trim().removePrefix("V").removePrefix("v").split(".")
        return IntArray(3) { p.getOrNull(it)?.filter { ch -> ch.isDigit() }?.toIntOrNull() ?: 0 }
    }

    private fun cmp(a: IntArray, b: IntArray): Int {
        for (i in 0..2) if (a[i] != b[i]) return a[i].compareTo(b[i])
        return 0
    }

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("neya_prefs", Context.MODE_PRIVATE)

    /** Service / Speaker bhi yahi dekhte hain (network nahi, sirf saved state). */
    fun isLocked(c: Context): Boolean {
        val latest = sp(c).getString("site_latest_ver", null) ?: return false
        return cmp(ver(latest), ver(BuildConfig.VERSION_NAME)) > 0
    }

    fun load(c: Context) {
        UpdateState.link = PAGE
        UpdateState.locked = isLocked(c)
    }

    /** Site se version padho (blocking, background thread me hi chalao). */
    fun fetchSync(app: Context) {
        val now = System.currentTimeMillis()
        lastFetch = now
        try {
            val req = okhttp3.Request.Builder().url("$DATA?t=$now")
                .header("Cache-Control", "no-cache").header("Pragma", "no-cache").build()
            val client = Http.client.newBuilder()
                .connectTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(8, java.util.concurrent.TimeUnit.SECONDS).build()
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) { sp(app).edit().putString("site_err", "HTTP ${r.code}").apply(); return }
                val arr = org.json.JSONArray(r.body?.string().orEmpty())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    if (o.optString("id") == APP_ID) {
                        val v = o.optString("version")
                        if (v.isNotBlank()) {
                            sp(app).edit().putString("site_latest_ver", v).putString("site_err", "")
                                .putLong("site_checked", System.currentTimeMillis()).apply()
                            UpdateState.locked = isLocked(app)
                            if (UpdateState.locked) LiveController.stop()
                        } else sp(app).edit().putString("site_err", "version khali").apply()
                        return
                    }
                }
                sp(app).edit().putString("site_err", "app id site me nahi mili").apply()
            }
        } catch (e: Exception) {
            sp(app).edit().putString("site_err", (e.javaClass.simpleName + ": " + e.message).take(120)).apply()
        }
    }

    /** Jaanch ki halat (About -> Upgrade me dikhti hai). */
    fun status(c: Context): String {
        val p = sp(c)
        val ver = p.getString("site_latest_ver", null)
        val err = p.getString("site_err", "").orEmpty()
        val t = p.getLong("site_checked", 0L)
        val when_ = if (t > 0) java.text.SimpleDateFormat("dd MMM HH:mm:ss", java.util.Locale.US).format(java.util.Date(t)) else "abhi tak nahi"
        return "Installed: V${BuildConfig.VERSION_NAME}\nSite ka version: ${ver ?: "pata nahi"}\nAakhri jaanch: $when_" +
            (if (err.isNotBlank()) "\nGadbad: $err" else "")
    }

    /** Har app open / background se wapas aane par; khule rehne par bhi har ~1 minute. */
    fun refresh(c: Context, force: Boolean = true) {
        val app = c.applicationContext
        UpdateState.link = PAGE
        UpdateState.locked = isLocked(app)
        if (UpdateState.locked) LiveController.stop()
        val now = System.currentTimeMillis()
        if (!force && now - lastFetch < (if (UpdateState.locked) 8000 else 60000)) return
        Thread { fetchSync(app) }.start()
    }
}
