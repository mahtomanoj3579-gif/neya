package com.neya.assistant

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.ContactsContract
import android.view.KeyEvent
import org.json.JSONObject

/** Gemini ke function calls yahin chalte hain: doosre apps control, call, camera, torch, media. */
object Actions {
    private const val NEED_A11Y =
        "Accessibility service chalu nahi hai. Settings me neya ko Accessibility me ON karo."

    fun run(ctx: Context, name: String, args: JSONObject?): String {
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
                "youtube_search" -> youtube(ctx, a.optString("query"), a.optBoolean("play", true))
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

    private fun youtube(ctx: Context, q: String, play: Boolean): String {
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
        if (play) {
            Thread {
                try {
                    Thread.sleep(4500)
                    NeyaAccessibilityService.instance?.playFirstVideo()
                } catch (e: Exception) { }
            }.start()
        }
        return "YouTube par '$q' search kiya" + if (play) ", pehla video chala rahi hoon" else ""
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
