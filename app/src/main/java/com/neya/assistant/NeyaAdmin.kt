package com.neya.assistant

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent

/** Galat password par: 2 baar galat -> aage ke camera se photo + chetavani. */
class NeyaAdmin : DeviceAdminReceiver() {
    override fun onPasswordFailed(context: Context, intent: Intent) {
        if (!Prefs.alertOn(context, "intruder")) return
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val n = try { dpm.currentFailedPasswordAttempts } catch (e: Exception) { 2 }
        if (n < 2) return
        Speaker.speak(context, "intruder", "आपका फ़ोन नहीं है, आप रख दीजिए।", 4000)
        try {
            context.startActivity(
                Intent(context, CameraActivity::class.java)
                    .putExtra("camera", "front").putExtra("auto", true).putExtra("intruder", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) { }
    }
}
