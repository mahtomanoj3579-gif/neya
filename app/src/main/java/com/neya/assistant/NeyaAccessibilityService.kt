package com.neya.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 1) Dialer / home screen events track karta hai.
 * 2) Doosre apps (YouTube, WhatsApp, ...) ko control karta hai: click, type, scroll, screen padhna.
 */
class NeyaAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: NeyaAccessibilityService? = null
    }

    private var lastPkg: String? = null

    private val dialerPkgs = setOf(
        "com.android.dialer", "com.google.android.dialer", "com.samsung.android.dialer",
        "com.android.contacts", "com.miui.contacts", "com.oneplus.dialer", "com.coloros.dialer"
    )

    private fun homePkg(): String? =
        packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0
        )?.activityInfo?.packageName

    private fun isDialer(pkg: String): Boolean {
        if (pkg in dialerPkgs) return true
        return try {
            (getSystemService(TELECOM_SERVICE) as TelecomManager).defaultDialerPackage == pkg
        } catch (e: Exception) {
            false
        }
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null || e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == "com.android.systemui" || pkg == packageName) return
        if (pkg == lastPkg) return
        lastPkg = pkg
        when {
            pkg == homePkg() -> Speaker.speak(this, "desktop", "डेस्कटॉप चालू है।", 60000)
            isDialer(pkg) -> Speaker.speak(this, "call", "कॉल की जा रही है।", 4000)
        }
    }

    override fun onInterrupt() {}

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Speaker.init(this)
        if (Prefs.onboarded(this)) startAlertService(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    // ------------------------------------------------------------ helpers

    private fun findFirst(n: AccessibilityNodeInfo?, pred: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (n == null) return null
        if (pred(n)) return n
        for (i in 0 until n.childCount) {
            val r = findFirst(n.getChild(i), pred)
            if (r != null) return r
        }
        return null
    }

    fun tap(x: Float, y: Float): Boolean {
        val p = Path().apply { moveTo(x, y) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, 70)).build()
        return dispatchGesture(g, null, null)
    }

    private fun swipe(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        val p = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, 350)).build()
        return dispatchGesture(g, null, null)
    }

    private fun clickNode(n: AccessibilityNodeInfo): Boolean {
        var c: AccessibilityNodeInfo? = n
        while (c != null) {
            if (c.isClickable && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            c = c.parent
        }
        val r = Rect()
        n.getBoundsInScreen(r)
        return tap(r.centerX().toFloat(), r.centerY().toFloat())
    }

    // ------------------------------------------------------------ actions

    /** Screen par dikh rahe text/buttons ki list (model ko dikhane ke liye). */
    fun readScreen(): String {
        val root = rootInActiveWindow ?: return "screen padh nahi payi"
        val out = ArrayList<String>()
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null || out.size >= 70) return
            val t = n.text?.toString()?.trim().orEmpty()
            val d = n.contentDescription?.toString()?.trim().orEmpty()
            val label = if (t.isNotEmpty()) t else d
            if (label.isNotEmpty()) out.add((if (n.isClickable) "[tap] " else "") + label.take(80))
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        return "app: ${root.packageName}\n" + out.joinToString("\n")
    }

    fun clickText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val t = text.trim().lowercase()
        val node = root.findAccessibilityNodeInfosByText(text).firstOrNull()
            ?: findFirst(root) {
                (it.text?.toString()?.lowercase()?.contains(t) == true) ||
                    (it.contentDescription?.toString()?.lowercase()?.contains(t) == true)
            }
        return node != null && clickNode(node)
    }

    fun typeText(text: String, submit: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findFirst(root) { it.isEditable }
            ?: return false
        val b = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)
        if (ok && submit && Build.VERSION.SDK_INT >= 30) {
            target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return ok
    }

    fun press(key: String): Boolean = when (key.lowercase()) {
        "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
        "home" -> performGlobalAction(GLOBAL_ACTION_HOME)
        "recents" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
        "notifications" -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
        else -> false
    }

    fun scroll(down: Boolean): Boolean {
        val root = rootInActiveWindow
        val node = findFirst(root) { it.isScrollable }
        if (node != null) {
            return node.performAction(
                if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            )
        }
        val m = resources.displayMetrics
        val x = m.widthPixels / 2f
        return if (down) swipe(x, m.heightPixels * 0.72f, x, m.heightPixels * 0.28f)
        else swipe(x, m.heightPixels * 0.28f, x, m.heightPixels * 0.72f)
    }

    /** YouTube search results me pehla video chalata hai. */
    fun playFirstVideo(): Boolean {
        repeat(4) {
            val root = rootInActiveWindow
            if (root != null) {
                val node = findFirst(root) {
                    val d = it.contentDescription?.toString()?.lowercase().orEmpty()
                    d.contains("play video") || d.contains("वीडियो चलाएं") || d.contains("वीडियो चलाएँ")
                }
                if (node != null && clickNode(node)) return true
            }
            Thread.sleep(1200)
        }
        val m = resources.displayMetrics
        return tap(m.widthPixels / 2f, m.heightPixels * 0.30f)
    }
}
