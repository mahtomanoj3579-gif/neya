package com.neya.assistant

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Phone restart ya app update ke baad 24x7 service dobara chalu. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Prefs.onboarded(context)) startAlertService(context)
    }
}
