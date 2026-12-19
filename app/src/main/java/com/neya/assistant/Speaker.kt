package com.neya.assistant

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.util.UUID

/** Offline Hindi female TTS — internet ho ya na ho, app khula ho ya band, neya bolegi. */
object Speaker : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val pending = ArrayList<String>()
    private val last = HashMap<String, Long>()

    @Synchronized
    fun init(ctx: Context) {
        if (tts == null) tts = TextToSpeech(ctx.applicationContext, this)
    }

    @Synchronized
    override fun onInit(status: Int) {
        val t = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            tts = null
            return
        }
        t.setLanguage(Locale("hi", "IN"))
        val offline = try {
            t.voices?.filter { it.locale.language == "hi" && !it.isNetworkConnectionRequired } ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
        val pick = offline.firstOrNull {
            it.name.contains("hia") || it.name.contains("hic") || it.name.contains("female", true)
        } ?: offline.firstOrNull()
        if (pick != null) t.setVoice(pick)
        t.setPitch(1.2f)
        t.setSpeechRate(0.95f)
        t.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        ready = true
        pending.forEach { say(it) }
        pending.clear()
    }

    private fun say(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_ADD, null, UUID.randomUUID().toString())
    }

    /** key = alert toggle ka naam (null = hamesha bolo). gapMs = same text dobara kitni der baad bol sakti hai. */
    @Synchronized
    fun speak(ctx: Context, key: String?, text: String, gapMs: Long = 0L) {
        if (UpdateChecker.isLocked(ctx)) return
        if (key != null && !Prefs.alertOn(ctx, key)) return
        val now = System.currentTimeMillis()
        if (gapMs > 0) {
            val prev = last[text] ?: 0L
            if (now - prev < gapMs) return
            last[text] = now
        }
        init(ctx)
        if (ready) say(text) else pending.add(text)
    }
}
