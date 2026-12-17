package com.neya.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.app.ServiceCompat

/** 24x7 foreground service: torch, flight mode, network, battery, screen/desktop, call alerts. */
class AlertService : Service() {

    private val main = Handler(Looper.getMainLooper())
    private var lastTorch: Boolean? = null
    private var lastNet: Boolean? = null
    private var lastCallState = TelephonyManager.CALL_STATE_IDLE
    private var telCb: Any? = null
    private var registered = false

    private val torchCb = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            val prev = lastTorch
            lastTorch = enabled
            if (prev != null && prev != enabled) {
                Speaker.speak(
                    this@AlertService, "torch",
                    if (enabled) "फ्लैशलाइट ऑन है।" else "फ्लैशलाइट ऑफ हो गई है।"
                )
            }
        }
    }

    private val netCb = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            main.post { netChanged(true) }
        }

        override fun onLost(network: Network) {
            // wifi <-> mobile data switch par galat "off" na bole
            main.postDelayed({ if (!hasNet()) netChanged(false) }, 2500)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_AIRPLANE_MODE_CHANGED -> {
                    val on = i.getBooleanExtra("state", false)
                    Speaker.speak(
                        c, "airplane",
                        if (on) "फ्लाइट मोड ऑन हो गया है।" else "फ्लाइट मोड ऑफ हो गया है।"
                    )
                }
                Intent.ACTION_BATTERY_CHANGED -> battery(c, i)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Speaker.init(this)
        startForegroundCompat()
        registerAll()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundCompat() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("neya_bg", "neya background", NotificationManager.IMPORTANCE_LOW)
        )
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n: Notification = Notification.Builder(this, "neya_bg")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("neya")
            .setContentText("neya 24x7 aapke saath hai")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        val micOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val special = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        val withMic = if (Build.VERSION.SDK_INT >= 34) special or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        try {
            ServiceCompat.startForeground(this, 1, n, if (micOk) withMic else special)
        } catch (e: Exception) {
            // boot ke baad mic-type allowed nahi hota; app ek baar kholne par wake word chalu ho jayega
            ServiceCompat.startForeground(this, 1, n, special)
        }
    }

    private fun registerAll() {
        if (registered) return
        registered = true

        try {
            getSystemService(CameraManager::class.java).registerTorchCallback(torchCb, main)
        } catch (e: Exception) { }

        lastNet = hasNet()
        try {
            getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(netCb)
        } catch (e: Exception) { }

        val f = IntentFilter().apply {
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        registerReceiver(receiver, f)

        registerCall()
        main.postDelayed(wakeTick, 2000)
    }

    private fun hasNet(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java)
        val nw = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(nw) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun netChanged(on: Boolean) {
        val prev = lastNet
        lastNet = on
        if (prev != null && prev != on) {
            Speaker.speak(this, "network", if (on) "नेटवर्क ऑन हो गया है।" else "नेटवर्क ऑफ हो गया है।")
        }
    }

    private fun battery(c: Context, i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return
        val pct = level * 100 / scale
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val charging = plugged || status == BatteryManager.BATTERY_STATUS_CHARGING

        // 10% — sirf ek baar
        if (pct <= 10 && !charging) {
            if (!Prefs.flag(c, "b10")) {
                Prefs.setFlag(c, "b10", true)
                Speaker.speak(c, "battery", "10% बैटरी हो गई है, प्लीज चार्ज करें।")
            }
        } else if (pct > 10) Prefs.setFlag(c, "b10", false)

        // 50% — sirf ek baar
        if (pct == 50 && !charging) {
            if (!Prefs.flag(c, "b50")) {
                Prefs.setFlag(c, "b50", true)
                Speaker.speak(c, "battery", "50% चार्ज हो गया है, प्लीज चार्ज में लगाओ।")
            }
        } else if (pct != 50) Prefs.setFlag(c, "b50", false)

        // 100% — sirf ek baar, repeat nahi
        if (pct >= 100 && (plugged || status == BatteryManager.BATTERY_STATUS_FULL)) {
            if (!Prefs.flag(c, "b100")) {
                Prefs.setFlag(c, "b100", true)
                Speaker.speak(c, "battery", "बैटरी 100% फुल हो गई है जान, अब चार्जर हटा लो।")
            }
        } else if (pct < 100) Prefs.setFlag(c, "b100", false)
    }

    private fun onCall(state: Int) {
        // IDLE -> OFFHOOK (bina RINGING ke) = outgoing call
        if (lastCallState == TelephonyManager.CALL_STATE_IDLE && state == TelephonyManager.CALL_STATE_OFFHOOK) {
            Speaker.speak(this, "call", "कॉल की जा रही है।", 4000)
        }
        lastCallState = state
    }

    private fun registerCall() {
        try {
            val tm = getSystemService(TelephonyManager::class.java)
            if (Build.VERSION.SDK_INT >= 31) {
                val cb = CallCb()
                telCb = cb
                tm.registerTelephonyCallback(mainExecutor, cb)
            } else {
                @Suppress("DEPRECATION")
                val l = object : PhoneStateListener() {
                    @Deprecated("legacy")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                        onCall(state)
                    }
                }
                telCb = l
                @Suppress("DEPRECATION")
                tm.listen(l, PhoneStateListener.LISTEN_CALL_STATE)
            }
        } catch (e: Exception) { }
    }

    @RequiresApi(31)
    private inner class CallCb : TelephonyCallback(), TelephonyCallback.CallStateListener {
        override fun onCallStateChanged(state: Int) {
            onCall(state)
        }
    }

    // ---------------------------------------------------------------- "neya" wake word

    private var recognizer: SpeechRecognizer? = null
    private val wakeWords = listOf("neya", "neyaa", "नेया", "नेआ", "निया", "नैया")

    private val wakeTick = object : Runnable {
        override fun run() {
            wakeCheck()
            main.postDelayed(this, 3000)
        }
    }

    private fun wakeCheck() {
        val micOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val want = micOk && Prefs.alertOn(this, "wake") && !LiveController.active
        if (want && recognizer == null) startWake()
        else if (!want && recognizer != null) stopWake()
    }

    private fun googleRecognizerInstalled(): Boolean = try {
        packageManager.getPackageInfo("com.google.android.googlequicksearchbox", 0)
        true
    } catch (e: Exception) {
        false
    }

    private fun startWake() {
        try {
            // neya ka apna stub recognizer nahi, Google ka asli recognizer use karo
            val r = if (googleRecognizerInstalled()) {
                SpeechRecognizer.createSpeechRecognizer(
                    this,
                    ComponentName(
                        "com.google.android.googlequicksearchbox",
                        "com.google.android.voicesearch.serviceapi.GoogleRecognitionService"
                    )
                )
            } else SpeechRecognizer.createSpeechRecognizer(this)
            r.setRecognitionListener(wakeListener)
            recognizer = r
            listenOnce()
        } catch (e: Exception) {
            recognizer = null
        }
    }

    private fun listenOnce() {
        val r = recognizer ?: return
        try {
            r.startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            )
        } catch (e: Exception) { }
    }

    private fun stopWake() {
        val r = recognizer ?: return
        recognizer = null
        try { r.cancel() } catch (e: Exception) { }
        try { r.destroy() } catch (e: Exception) { }
    }

    private fun heard(list: List<String>?) {
        if (list == null || recognizer == null) return
        val hit = list.any { t -> wakeWords.any { t.lowercase().contains(it) } }
        if (hit) {
            stopWake()
            LiveController.start(this)
        }
    }

    private val wakeListener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            heard(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
            main.postDelayed({ if (recognizer != null) listenOnce() }, 400)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            heard(partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
        }

        override fun onError(error: Int) {
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                stopWake()
                return
            }
            val delay = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 2000L else 700L
            main.postDelayed({ if (recognizer != null) listenOnce() }, delay)
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    override fun onDestroy() {
        main.removeCallbacks(wakeTick)
        stopWake()
        try { getSystemService(CameraManager::class.java).unregisterTorchCallback(torchCb) } catch (e: Exception) { }
        try { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(netCb) } catch (e: Exception) { }
        try { unregisterReceiver(receiver) } catch (e: Exception) { }
        try {
            val tm = getSystemService(TelephonyManager::class.java)
            val cb = telCb
            if (Build.VERSION.SDK_INT >= 31 && cb is TelephonyCallback) tm.unregisterTelephonyCallback(cb)
            else if (cb is PhoneStateListener) {
                @Suppress("DEPRECATION")
                tm.listen(cb, PhoneStateListener.LISTEN_NONE)
            }
        } catch (e: Exception) { }
        registered = false
        super.onDestroy()
    }
}
