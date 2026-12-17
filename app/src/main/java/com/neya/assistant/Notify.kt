package com.neya.assistant

import android.app.Notification
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Kin apps ke call/message neya bolkar batayegi — Settings se on/off. */
object Msg {
    data class App(val id: String, val label: String, val spoken: String, val pkgs: List<String>)

    val APPS = listOf(
        App("sms", "SMS / Messages", "एसएमएस", listOf(
            "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging", "com.miui.mms"
        )),
        App("whatsapp", "WhatsApp", "व्हाट्सएप", listOf("com.whatsapp")),
        App("whatsapp_biz", "WhatsApp Business", "व्हाट्सएप बिज़नेस", listOf("com.whatsapp.w4b")),
        App("telegram", "Telegram", "टेलीग्राम", listOf("org.telegram.messenger", "org.telegram.messenger.web")),
        App("instagram", "Instagram", "इंस्टाग्राम", listOf("com.instagram.android")),
        App("messenger", "Messenger", "मैसेंजर", listOf("com.facebook.orca")),
        App("gmail", "Gmail", "जीमेल", listOf("com.google.android.gm")),
        App("signal", "Signal", "सिग्नल", listOf("org.thoughtcrime.securesms"))
    )

    fun appFor(ctx: Context, pkg: String): App? {
        APPS.firstOrNull { pkg in it.pkgs }?.let { return it }
        val sms = try { Telephony.Sms.getDefaultSmsPackage(ctx) } catch (e: Exception) { null }
        return if (pkg == sms) APPS.first { it.id == "sms" } else null
    }

    fun installed(ctx: Context, app: App): Boolean {
        if (app.id == "sms") return true
        return app.pkgs.any {
            try { ctx.packageManager.getPackageInfo(it, 0); true } catch (e: Exception) { false }
        }
    }
}

object Callers {
    /** Saved contact ka naam (na mile to null). */
    fun nameFor(ctx: Context, number: String): String? {
        if (number.isBlank()) return null
        try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            ctx.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) return it.getString(0)
            }
        } catch (e: Exception) { }
        return null
    }

    fun looksLikeNumber(s: String): Boolean {
        val t = s.trim()
        return t.isNotEmpty() && t.count { it.isDigit() } >= 5 && t.all { it.isDigit() || it in "+ -()" }
    }

    /** "+91 98010 62569" -> "9 8 0 1 0 6 2 5 6 9" (TTS har ank alag bole). */
    fun spokenNumber(n: String): String {
        var d = n.filter { it.isDigit() }
        if (d.length == 12 && d.startsWith("91")) d = d.substring(2)
        return d.toList().joinToString(" ")
    }

    /** Naam ya number — jo bhi bolne layak ho. */
    fun who(ctx: Context, raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return "कोई अनजान"
        if (!looksLikeNumber(t)) return t
        return nameFor(ctx, t) ?: spokenNumber(t)
    }
}

class NeyaNotificationListener : NotificationListenerService() {
    private val recent = HashMap<String, Long>()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try { handle(sbn) } catch (e: Exception) { }
    }

    private fun handle(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg == packageName) return
        if (!Prefs.alertOn(this, "incoming")) return
        val app = Msg.appFor(this, pkg) ?: return
        if (!Prefs.msgAppOn(this, app.id)) return

        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isEmpty() || title.equals("WhatsApp", true) || title.equals("WhatsApp Business", true)) return

        val now = System.currentTimeMillis()
        val key = sbn.key + "|" + title + "|" + text
        if (now - (recent[key] ?: 0L) < 30000L) return
        recent[key] = now
        if (recent.size > 100) recent.entries.removeAll { now - it.value > 60000L }

        val low = text.lowercase()
        val isCallNotif = n.category == Notification.CATEGORY_CALL ||
            (app.id.startsWith("whatsapp") && (low.contains("call") || text.contains("कॉल")))
        if (isCallNotif) {
            val incoming = n.fullScreenIntent != null || low.contains("incoming") || text.contains("इनकमिंग")
            val missedOrOngoing = low.contains("missed") || low.contains("ongoing") || text.contains("मिस")
            if (incoming && !missedOrOngoing) {
                val kind = if (low.contains("video") || text.contains("वीडियो")) "वीडियो कॉल" else "कॉल"
                Speaker.speak(this, null, "${Callers.who(this, title)} का ${app.spoken} $kind आ रहा है।")
            }
            return
        }

        val label = if (app.id == "sms") "एसएमएस" else "${app.spoken} मैसेज"
        Speaker.speak(this, null, "${Callers.who(this, title)} का $label आया।")
    }
}
