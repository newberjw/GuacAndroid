package dev.guacandroid

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** User-started interactive remote desktop continuity, not synchronization or screen capture. */
class RemoteSessionService:Service() {
    companion object {const val CHANNEL="remote-session";const val NOTIFICATION=1002;const val DISCONNECT="dev.guacandroid.DISCONNECT_SESSION";internal const val SESSION_ID="notification-session"}
    private var epoch=-1
    private var disconnectAction:PendingIntent?=null
    private val live get()=(application as GuacApplication).account.live
    override fun onCreate(){
        super.onCreate();epoch=live.generation
        val sessionId=live.notificationSessionId
        if(!live.serviceWanted||sessionId==null){stopSelf();return}
        val manager=getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL,"Active remote session",NotificationManager.IMPORTANCE_LOW).apply{description="Return to or end your active remote desktop";setShowBadge(false)})
        val reopen=PendingIntent.getActivity(this,1,Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val disconnect=PendingIntent.getService(this,2,Intent(this,RemoteSessionService::class.java).setAction(DISCONNECT)
            .setData(android.net.Uri.Builder().scheme("guacandroid-notification").authority("session").appendPath(sessionId).build())
            .putExtra(SESSION_ID,sessionId),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        disconnectAction=disconnect
        val notification=Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.session_notification)
            .setContentTitle("GuacAndroid session active").setContentText("Tap to return. Disconnect when finished.")
            .setContentIntent(reopen).setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setCategory(Notification.CATEGORY_SERVICE).addAction(Notification.Action.Builder(null,"Disconnect",disconnect).build()).build()
        try {
            if(Build.VERSION.SDK_INT>=34)startForeground(NOTIFICATION,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(NOTIFICATION,notification)
        } catch(_:Exception){live.serviceStopped(epoch);stopSelf()}
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        epoch=live.generation
        if(intent?.action==DISCONNECT && live.serviceWanted &&
            intent.getStringExtra(SESSION_ID)?.let{it==live.notificationSessionId}==true)live.disconnect()
        if(!live.serviceWanted){stopForeground(STOP_FOREGROUND_REMOVE);stopSelf()}
        return START_NOT_STICKY // Process death never silently opens a replacement connection.
    }
    override fun onTaskRemoved(rootIntent:Intent?) { /* Recents removal is not Disconnect. */ }
    override fun onTimeout(startId:Int,fgsType:Int){live.serviceStopped(epoch);stopForeground(STOP_FOREGROUND_REMOVE);stopSelf()}
    override fun onDestroy(){disconnectAction?.cancel();disconnectAction=null;live.serviceStopped(epoch);super.onDestroy()}
    override fun onBind(intent:Intent?):IBinder?=null
}
