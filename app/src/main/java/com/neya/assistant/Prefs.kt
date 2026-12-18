package com.neya.assistant

import android.content.Context
import org.json.JSONArray

object Prefs {
    /** Settings ke saare alert toggles — default hamesha ON. */
    val ALERTS = listOf(
        "torch" to "Flashlight alerts",
        "network" to "Network alerts",
        "airplane" to "Flight mode alerts",
        "call" to "Call alerts",
        "desktop" to "Desktop / home alerts",
        "incoming" to "Incoming call / message alerts",
        "radios" to "Bluetooth / Hotspot alerts",
        "camera" to "Camera chalu hone ka alert",
        "wake" to "Hamesha live sunna (hands-free)",
        "battery" to "Battery alerts",
        "intruder" to "Galat password par photo + chetavani"
    )

    private fun sp(c: Context) =
        c.applicationContext.getSharedPreferences("neya_prefs", Context.MODE_PRIVATE)

    fun alertOn(c: Context, key: String) = sp(c).getBoolean("alert_$key", key != "desktop")
    fun setAlert(c: Context, key: String, on: Boolean) =
        sp(c).edit().putBoolean("alert_$key", on).apply()

    fun msgAppOn(c: Context, id: String) =
        sp(c).getBoolean("msgapp_$id", id == "sms" || id == "whatsapp" || id == "whatsapp_biz")
    fun setMsgApp(c: Context, id: String, on: Boolean) = sp(c).edit().putBoolean("msgapp_$id", on).apply()

    fun userName(c: Context): String = sp(c).getString("user_name", "") ?: ""
    fun setUserName(c: Context, v: String) = sp(c).edit().putString("user_name", v.trim()).apply()
    fun gameAllowed(c: Context) = sp(c).getBoolean("game_allowed", false)
    fun setGameAllowed(c: Context, v: Boolean) = sp(c).edit().putBoolean("game_allowed", v).apply()

    fun geminiKey(c: Context): String = sp(c).getString("gemini_key", "") ?: ""
    fun setGeminiKey(c: Context, v: String) = sp(c).edit().putString("gemini_key", v.trim()).apply()

    fun liveModel(c: Context): String = sp(c).getString("live_model", "") ?: ""
    fun setLiveModel(c: Context, v: String) = sp(c).edit().putString("live_model", v.trim()).apply()

    fun onboarded(c: Context) = sp(c).getBoolean("onboarded", false)
    fun setOnboarded(c: Context, v: Boolean) = sp(c).edit().putBoolean("onboarded", v).apply()

    fun forceUpdate(c: Context) = sp(c).getBoolean("force_update", false)
    fun updateLink(c: Context): String = sp(c).getString("update_link", "") ?: ""
    fun setForceUpdate(c: Context, v: Boolean, link: String) =
        sp(c).edit().putBoolean("force_update", v).putString("update_link", link).apply()

    fun flag(c: Context, k: String) = sp(c).getBoolean("flag_$k", false)
    fun setFlag(c: Context, k: String, v: Boolean) = sp(c).edit().putBoolean("flag_$k", v).apply()

    fun memories(c: Context): List<String> {
        val arr = try { JSONArray(sp(c).getString("memories", "[]")) } catch (e: Exception) { JSONArray() }
        return List(arr.length()) { arr.getString(it) }
    }

    private fun saveMemories(c: Context, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        sp(c).edit().putString("memories", arr.toString()).apply()
    }

    fun addMemory(c: Context, text: String) = saveMemories(c, listOf(text) + memories(c))
    fun removeMemory(c: Context, index: Int) =
        saveMemories(c, memories(c).toMutableList().also { if (index in it.indices) it.removeAt(index) })
}
