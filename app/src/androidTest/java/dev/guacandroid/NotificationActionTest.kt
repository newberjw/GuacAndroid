package dev.guacandroid

import android.app.NotificationManager
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

/** An old notification must never disconnect a replacement remote session. */
class NotificationActionTest {
    @Test fun obsoleteDisconnectCannotOperateOnReplacementSession() {
        val instrument=InstrumentationRegistry.getInstrumentation()
        val context=instrument.targetContext
        check(context.packageName.endsWith(".releasecheck"))
        val scenario=ActivityScenario.launch(MainActivity::class.java)
        lateinit var model:AppModel
        var initialized=false
        fun ui(block:()->Unit)=instrument.runOnMainSync(block)
        fun await(label:String,check:()->Boolean) {
            val end=SystemClock.elapsedRealtime()+16000
            while(SystemClock.elapsedRealtime()<end){var ok=false;ui{ok=check()};if(ok)return;SystemClock.sleep(100)}
            fail(label)
        }
        val manager=context.getSystemService(NotificationManager::class.java)
        fun action()=manager.activeNotifications.single{it.id==RemoteSessionService.NOTIFICATION}.notification.actions.first().actionIntent
        try {
            scenario.onActivity{model=it.model;initialized=true;model.logout();model.select(ServerProfile("notification-fixture","Example server",TestEndpoint.base,"fixture-user"))}
            await("Gateway ready"){model.gateState=="none"}
            ui{model.login("fixture-user","fixture-password")}
            await("Account ready"){model.session!=null&&!model.busy}
            ui{model.open(RemoteConnection("fixture","1","Example desktop","rdp"))}
            await("First session ready"){model.live.controller?.sessionState=="connected"&&manager.activeNotifications.any{it.id==RemoteSessionService.NOTIFICATION}}
            val obsolete=action()
            val oldId=model.live.notificationSessionId
            ui{model.live.reconnect()}
            await("Replacement ready"){!model.live.closing&&model.live.controller?.sessionState=="connected"&&manager.activeNotifications.any{it.id==RemoteSessionService.NOTIFICATION}}
            val replacement=model.live.controller
            // Cancellation is also safe; successful delivery must be rejected by session binding.
            runCatching{obsolete.send()}
            context.startService(android.content.Intent(context,RemoteSessionService::class.java)
                .setAction(RemoteSessionService.DISCONNECT).putExtra(RemoteSessionService.SESSION_ID,oldId))
            context.startService(android.content.Intent(context,RemoteSessionService::class.java)
                .setAction(RemoteSessionService.DISCONNECT))
            SystemClock.sleep(1000)
            ui{assertSame("Stale notification changed the live client",replacement,model.live.controller);assertTrue("Stale notification ended the replacement",model.live.serviceWanted);assertNotNull(model.remote)}
            action().send()
            await("Current notification must still disconnect"){model.remote==null&&!model.live.serviceWanted}
            assertNotNull("Disconnect must retain the account",model.session)
        } finally {ui{if(initialized)model.logout()};SystemClock.sleep(300);scenario.close()}
    }
}
