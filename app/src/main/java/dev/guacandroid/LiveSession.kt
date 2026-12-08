package dev.guacandroid

import android.app.Application
import android.content.Intent
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import org.json.JSONObject

/** Process lifetime, never Activity lifetime. One retained client and tunnel per explicit attempt. */
class LiveSession(private val app:Application, private val model:AppModel) {
    private val prefs=app.getSharedPreferences("session-lifetime",0)
    val previousProcessEnded=prefs.getBoolean("active",false)
    init {prefs.edit().putBoolean("active",false).apply()}
    var controller:RemoteController?=null;private set
    var attempt by mutableIntStateOf(0);private set
    var serviceWanted=false;private set
    var closing=false;private set
    private var visible=true
    var generation=0;private set
    // Process-local capability for this exact session, never saved or exposed in diagnostics.
    var notificationSessionId:String?=null;private set
    fun acquire(auth:LoginSession,connection:RemoteConnection,desktop:DesktopSettings):RemoteController {
        controller?.let{return it}
        val epoch=++generation
        notificationSessionId=java.util.UUID.randomUUID().toString()
        val created=RemoteController(app,model.api,auth,connection,desktop,"sticky") { j ->
            if(epoch==generation) {
                if(j.optString("type")=="authCheck" || (j.optString("type")=="status" && j.optString("state")=="error" && j.optInt("code") in setOf(0x301,0x303)))model.checkSession(auth)
                if(j.optString("type")=="status" && j.optString("state") in setOf("error","disconnected")) {
                    controller?.stopTransport();stopService()
                }
            }
        }
        controller=created
        if(!created.running)return created
        prefs.edit().putBoolean("active",true).apply()
        serviceWanted=true
        try {ContextCompat.startForegroundService(app,Intent(app,RemoteSessionService::class.java))}
        catch(_:Exception){serviceWanted=false;created.halt("Android could not start the visible session service. Return to the app and reconnect.")}
        created.foreground(visible)
        return created
    }
    fun visible(value:Boolean){visible=value;controller?.foreground(value)}
    private fun stopService(){serviceWanted=false;prefs.edit().putBoolean("active",false).apply();app.stopService(Intent(app,RemoteSessionService::class.java))}
    fun close(done:()->Unit={}) {
        val old=controller
        ++generation;notificationSessionId=null;stopService()
        if(old==null){done();return}
        closing=true
        old.dispose{if(controller===old)controller=null;closing=false;done()}
    }
    fun reconnect(done:()->Unit={}){close{attempt++;done()}}
    fun disconnect(){close{model.closeRemote()}}
    fun serviceStopped(epoch:Int){if(serviceWanted && epoch==generation){serviceWanted=false;controller?.halt("Android stopped the background session. Reconnect explicitly.");prefs.edit().putBoolean("active",false).apply()}}
}
