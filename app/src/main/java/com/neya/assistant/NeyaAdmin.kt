package com.neya.assistant

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/** Galat PIN/password dalne par bolti hai. Sahi PIN par kuch nahi bolti. */
class NeyaAdmin : DeviceAdminReceiver() {
    override fun onPasswordFailed(context: Context, intent: Intent) {
        Speaker.speak(context, "wrongpin", "आपका फ़ोन नहीं है, प्लीज़ इसे रख दीजिए।", 3000)
    }
}
