package com.neya.assistant

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.view.KeyEvent
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Gemini ke function calls yahin chalte hain: doosre apps control, call, camera, torch, media. */
object Actions {
    private const val NEED_A11Y =
        "Accessibility service chalu nahi hai. Settings me neya ko Accessibility me ON karo."

    fun run(ctx: Context, name: String, args: JSONObject?, live: GeminiLive? = null): String {
        val a = args ?: JSONObject()
        return try {
            when (name) {
                "take_photo" -> {
                    val cam = a.optString("camera").ifBlank { "back" }
                    ctx.startActivity(
                        Intent(ctx, CameraActivity::class.java)
                            .putExtra("camera", cam).putExtra("auto", true)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    "photo kheench li gayi"
                }
                "open_app" -> openApp(ctx, a.optString("app_name"))
                "youtube_search" -> youtube(ctx, a.optString("query"))
                "click_nth_video" -> {
                    val s = NeyaAccessibilityService.instance ?: return NEED_A11Y
                    if (s.clickNthVideo(a.optInt("index", 1))) "video chala diya" else "wo video nahi mila"
                }
                "look_screen" -> look(live)
                "answer_call" -> {
                    val tm = ctx.getSystemService(TelecomManager::class.java)
                    tm.acceptRingingCall()
                    "call utha li"
                }
                "end_call" -> {
                    val tm = ctx.getSystemService(TelecomManager::class.java)
                    @Suppress("DEPRECATION")
                    tm.endCall()
                    "call kaat di"
                }
                "see_photo" -> {
                    val b = capture(ctx, a.optString("camera", "back")) ?: return "photo nahi aayi"
                    live?.sendFrame(b)
                    "photo kheench kar tumhe bhej di, ab usse dekh kar batao"
                }
                "crop_doctor" -> {
                    val b = capture(ctx, a.optString("camera", "back")) ?: return "photo nahi aayi"
                    val q = a.optString("question").ifBlank { Agri.QUESTION }
                    GeminiChat.askImage(ctx, b, q, Agri.PROMPT)
                }
                "tap_xy" -> {
                    val s = NeyaAccessibilityService.instance ?: return NEED_A11Y
                    s.tapNorm(a.optDouble("x"), a.optDouble("y")); "tap kiya"
                }
                "swipe_xy" -> {
                    val s = NeyaAccessibilityService.instance ?: return NEED_A11Y
                    s.swipeNorm(a.optDouble("x1"), a.optDouble("y1"), a.optDouble("x2"), a.optDouble("y2")); "swipe kiya"
                }
                "hold_xy" -> {
                    val s = NeyaAccessibilityService.instance ?: return NEED_A11Y
                    s.holdNorm(a.optDouble("x"), a.optDouble("y"), a.optLong("ms", 600)); "dabaye rakha"
                }
                "wait" -> {
                    Thread.sleep((a.optDouble("seconds", 1.0) * 1000).toLong().coerceIn(200, 10000)); "ruk gayi"
                }
                "send_whatsapp" -> whatsapp(ctx, a.optString("name_or_number"), a.optString("text"))
                "send_sms" -> sms(ctx, a.optString("name_or_number"), a.optString("text"))
                "open_url" -> {
                    ctx.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(a.optString("url"))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    "link khol diya"
                }
                "game_mode" -> {
                    val on = a.optBoolean("on", true)
                    if (on && !Prefs.gameAllowed(ctx)) "Settings me Game helper band hai, pehle use ON karo"
                    else { LiveController.gameMode = on; if (on) "game mode shuru, ab look_screen/tap se khelo" else "game mode band" }
                }
                "read_screen" -> NeyaAccessibilityService.instance?.readScreen() ?: NEED_A11Y
                "click_text" -> {
                    val s = NeyaAccessibilityService.instance ?: return NEED_A11Y
                    if (s.clickText(a.optString("text"))) "click ho gaya" else "screen par ye text nahi mila"
                }
                "type_text" -> {
                    val s = NeyaAccessibilityService.instance ?: return NEED_A11Y
                    if (s.typeText(a.optString("text"), a.optBoolean("submit", false))) "likh diya"
                    else "koi text box nahi mila"
                }
                "press_key" -> {
                    val s = NeyaAccessibilityService.instance ?: return NEED_A11Y
                    if (s.press(a.optString("key"))) "ho gaya" else "ye key nahi chali"
                }
                "scroll" -> {
                    val s = NeyaAccessibilityService.instance ?: return NEED_A11Y
                    s.scroll(a.optString("direction", "down") != "up")
                    "scroll kar diya"
                }
                "call_contact" -> callContact(ctx, a.optString("name_or_number"))
                "flashlight" -> {
                    val cm = ctx.getSystemService(CameraManager::class.java)
                    val id = cm.cameraIdList.firstOrNull() ?: return "torch nahi mili"
                    cm.setTorchMode(id, a.optBoolean("on", true))
                    "ho gaya"
                }
                "media_control" -> media(ctx, a.optString("action"))
                else -> "unknown function"
            }
        } catch (e: Exception) {
            "error: ${e.message}"
        }
    }

    private fun openApp(ctx: Context, label: String): String {
        val q = label.trim().lowercase()
        if (q.isEmpty()) return "app ka naam batao"
        val pm = ctx.packageManager
        val list = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        )
        val hit = list.firstOrNull { it.loadLabel(pm).toString().lowercase() == q }
            ?: list.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(q) }
            ?: return "app nahi mila: $label"
        val intent = pm.getLaunchIntentForPackage(hit.activityInfo.packageName) ?: return "app nahi khul paya"
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "$label khul gaya"
    }

    private fun youtube(ctx: Context, q: String): String {
        if (q.isBlank()) return "kya search karna hai?"
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_SEARCH).setPackage("com.google.android.youtube")
                    .putExtra("query", q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        val s = NeyaAccessibilityService.instance ?: return NEED_A11Y
        var list = emptyList<String>()
        repeat(5) {
            if (list.isEmpty()) {
                Thread.sleep(1500)
                list = s.videoResults()
            }
        }
        if (list.isEmpty()) return "search khul gaya par results nahi dikhe; read_screen ya look_screen se dekho"
        return "YouTube results (sahi wala chuno, phir click_nth_video):\n" +
            list.take(8).mapIndexed { i, t -> "${i + 1}. $t" }.joinToString("\n")
    }

    /** Camera kholkar auto photo, phir chhoti JPEG bytes. */
    private fun capture(ctx: Context, cam: String): ByteArray? {
        CameraActivity.lastUri = null
        ctx.startActivity(
            Intent(ctx, CameraActivity::class.java)
                .putExtra("camera", if (cam == "front") "front" else "back")
                .putExtra("auto", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        val t0 = System.currentTimeMillis()
        while (CameraActivity.lastUri == null && System.currentTimeMillis() - t0 < 15000) Thread.sleep(200)
        val u = CameraActivity.lastUri ?: return null
        return Vision.jpegFromUri(ctx, u)
    }

    private fun look(live: GeminiLive?): String {
        val s = NeyaAccessibilityService.instance ?: return NEED_A11Y
        var jpg: ByteArray? = null
        val latch = CountDownLatch(1)
        s.screenshotJpeg { jpg = it; latch.countDown() }
        latch.await(4, TimeUnit.SECONDS)
        val b = jpg ?: return "screenshot nahi mila (Android 11+ aur Accessibility chahiye)"
        live?.sendFrame(b)
        return "screenshot bhej diya, ab usse dekh kar aage badho"
    }

    private fun resolveNumber(ctx: Context, who: String): String? {
        val key = who.trim()
        if (key.isEmpty()) return null
        if (key.any { it.isDigit() } && key.all { it.isDigit() || it in "+ -" }) return key.filter { it.isDigit() || it == '+' }
        var number: String? = null
        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$key%"), null
        )?.use { c -> if (c.moveToFirst()) number = c.getString(0) }
        return number
    }

    private fun whatsapp(ctx: Context, who: String, text: String): String {
        val raw = resolveNumber(ctx, who) ?: return "contact nahi mila: $who"
        var d = raw.filter { it.isDigit() }
        if (d.length == 10) d = "91$d"
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$d?text=" + Uri.encode(text)))
                .setPackage("com.whatsapp").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        val s = NeyaAccessibilityService.instance ?: return "WhatsApp khol diya, par bhejne ke liye Accessibility chalu karo"
        Thread.sleep(4000)
        repeat(3) {
            if (s.clickExactDesc("Send", "भेजें", "भेजो")) return "$who ko WhatsApp message bhej diya"
            Thread.sleep(1200)
        }
        return "message likh diya par Send button nahi mila; look_screen se dekho"
    }

    private fun sms(ctx: Context, who: String, text: String): String {
        val num = resolveNumber(ctx, who) ?: return "contact nahi mila: $who"
        val sm = ctx.getSystemService(android.telephony.SmsManager::class.java)
        sm.sendMultipartTextMessage(num, null, sm.divideMessage(text), null, null)
        return "$who ko SMS bhej diya"
    }

    private fun callContact(ctx: Context, who: String): String {
        val key = who.trim()
        if (key.isEmpty()) return "kisko call karna hai?"
        var number = if (key.any { it.isDigit() } && key.all { it.isDigit() || it in "+ -" }) key else ""
        if (number.isEmpty()) {
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$key%"), null
            )?.use { c -> if (c.moveToFirst()) number = c.getString(0) }
        }
        if (number.isEmpty()) return "contact nahi mila: $key"
        ctx.startActivity(
            Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(number))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return "$key ko call laga rahi hoon"
    }

    private fun media(ctx: Context, action: String): String {
        val code = when (action) {
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        val am = ctx.getSystemService(AudioManager::class.java)
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return "ho gaya"
    }
}
