package com.neya.assistant

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityEvent

/** Home screen / dialer khulne par bolne ke liye system events track karta hai. */
class NeyaAccessibilityService : AccessibilityService() {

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
        Speaker.init(this)
        if (Prefs.onboarded(this)) startAlertService(this)
    }
}
