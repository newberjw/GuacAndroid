package dev.guacandroid

import android.content.Context
import org.json.JSONObject

/** Local display preference only; never a Guacamole connection configuration change. */
data class DesktopSettings(val automatic: Boolean = true, val width: Int = 1280, val height: Int = 720) {
    init { require(width in 320..4096 && height in 240..4096) }
    fun json() = JSONObject().put("type", "configure").put("automatic", automatic).put("width", width).put("height", height)
    companion object {
        fun fromJson(value: String): DesktopSettings = runCatching {
            val j=JSONObject(value); DesktopSettings(j.getBoolean("automatic"),j.getInt("width"),j.getInt("height"))
        }.getOrDefault(DesktopSettings())
    }
}

class DesktopSettingsStore(context: Context) {
    private val prefs=context.getSharedPreferences("desktop-display",Context.MODE_PRIVATE)
    private fun key(server: String, connection: RemoteConnection) = org.json.JSONArray()
        .put(server).put(connection.source).put(connection.type).put(connection.id).toString()
    fun read(server: String, connection: RemoteConnection) = DesktopSettings.fromJson(prefs.getString(key(server,connection),"{}").orEmpty())
    fun write(server: String, connection: RemoteConnection, settings: DesktopSettings) {
        prefs.edit().putString(key(server,connection),settings.json().toString()).apply()
    }
}

/** Guacamole 1.6.0 RDP/VNC required/argv credentials. No arbitrary connection edits. */
object RemoteCredentials {
    val supported=setOf("username", "password", "domain")
    fun fields(json: org.json.JSONArray): List<String> {
        require(json.length() in 1..3)
        return (0 until json.length()).map {json.getString(it)}.distinct().also {require(it.all(supported::contains))}
    }
}
