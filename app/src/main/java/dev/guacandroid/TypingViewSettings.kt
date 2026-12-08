package dev.guacandroid

import android.content.SharedPreferences
import org.json.JSONObject

data class TypingViewSettings(val opening:Boolean=true,val following:Boolean=false,val restore:Boolean=true) {
    val disabled get()=!opening&&!following
    fun json()=JSONObject().put("type","typingSettings").put("opening",opening).put("following",following).put("restore",restore).put("debug",BuildConfig.DEBUG)
    fun save(prefs:SharedPreferences){prefs.edit().putBoolean("typing-opening",opening).putBoolean("typing-following",following).putBoolean("typing-restore",restore).apply()}
    companion object {
        fun read(prefs:SharedPreferences)=TypingViewSettings(prefs.getBoolean("typing-opening",true),prefs.getBoolean("typing-following",false),prefs.getBoolean("typing-restore",true))
    }
}
