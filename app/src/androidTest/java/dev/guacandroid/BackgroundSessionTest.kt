package dev.guacandroid

import android.app.NotificationManager
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.io.File

/** Actual Activity, retained WebView and WebSocket against a bounded synthetic protocol peer. */
class BackgroundSessionTest {
    private val instrument=InstrumentationRegistry.getInstrumentation()
    private val device=UiDevice.getInstance(instrument)
    private val context get()=instrument.targetContext
    private fun await(message:String,predicate:()->Boolean){val end=SystemClock.elapsedRealtime()+16000;while(SystemClock.elapsedRealtime()<end){if(android.os.Build.VERSION.SDK_INT>=33)instrument.uiAutomation.clearCache();if(predicate())return;SystemClock.sleep(100)};fail(message)}
    private fun state()=URL("${TestEndpoint.base}fixture/state").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
    private fun post(path:String){(URL("${TestEndpoint.base}fixture/$path").openConnection() as HttpURLConnection).apply{requestMethod="POST";connectTimeout=3000;readTimeout=3000}.inputStream.close()}
    @Test fun sameTunnelSurvivesBackgroundRecreationAndTaskRemoval(){
        check(context.packageName.endsWith(".releasecheck"))
        var scenario=ActivityScenario.launch(MainActivity::class.java)
        lateinit var model:AppModel;lateinit var original:RemoteController
        val notes=mutableListOf<String>()
        val folder=File(context.getExternalFilesDir(null),"background-patch").apply{mkdirs()}
        fun ui(block:()->Unit)=instrument.runOnMainSync(block)
        fun ready(){await("Remote renderer not ready"){var good=false;ui{good=model.live.controller?.sessionState=="connected"&&model.live.controller?.running==true};good}}
        fun same(label:String,acks:Int){ready();assertEquals(1,state().getInt("active"));assertTrue("Renderer did not ack sync while $label",state().getInt("syncAcks")>acks);ui{assertSame(original,model.live.controller)};notes+="PASS same client/tunnel and continued sync ACKs: $label"}
        try {
            post("auth-mode/normal")
            scenario.onActivity{model=it.model;model.logout();model.select(ServerProfile("background-fixture","Background fixture",TestEndpoint.base,"fixture-user"))}
            await("Gateway"){model.gateState=="none"}
            ui{model.login("fixture-user","fixture-password")};await("Login"){model.session!=null&&!model.busy}
            val account=model.session
            ui{model.open(RemoteConnection("fixture","1","Geometry desktop","rdp"))};ready()
            ui{original=model.live.controller!!;original.command(JSONObject().put("type","zoom").put("factor",2));original.command(JSONObject().put("type","modifier").put("key",0xFFE3));original.command("drag")}
            val opens=state().getInt("opens");val manager=context.getSystemService(NotificationManager::class.java)
            await("No ongoing session notification"){manager.activeNotifications.any{it.id==RemoteSessionService.NOTIFICATION}}
            var acks=state().getInt("syncAcks");device.pressHome();SystemClock.sleep(5500);same("Home",acks)
            assertEquals("Background left held mouse button",0,state().getJSONArray("mouse").let{it.getJSONArray(it.length()-1).getInt(2)})
            assertTrue("Background did not release Ctrl",state().getJSONArray("keys").toString().contains("[65507,0]"))
            manager.activeNotifications.first{it.id==RemoteSessionService.NOTIFICATION}.notification.contentIntent.send();SystemClock.sleep(1000)
            assertFalse(device.hasObject(By.textStartsWith("Establishing remote session")))
            acks=state().getInt("syncAcks");device.executeShellCommand("am start -a android.settings.SETTINGS");SystemClock.sleep(3000);same("another app",acks)
            manager.activeNotifications.first{it.id==RemoteSessionService.NOTIFICATION}.notification.contentIntent.send();SystemClock.sleep(800)
            acks=state().getInt("syncAcks");device.pressRecentApps();SystemClock.sleep(2500);device.pressBack();same("Recents overview",acks)
            acks=state().getInt("syncAcks");device.openNotification();SystemClock.sleep(2500);device.pressBack();same("notification shade",acks)
            acks=state().getInt("syncAcks");device.sleep();SystemClock.sleep(7000);same("screen off",acks);device.wakeUp();device.executeShellCommand("wm dismiss-keyguard");SystemClock.sleep(700)
            acks=state().getInt("syncAcks");device.pressHome();SystemClock.sleep(65000);same("65 seconds background",acks)
            manager.activeNotifications.first{it.id==RemoteSessionService.NOTIFICATION}.notification.contentIntent.send();SystemClock.sleep(1000)
            scenario.recreate();SystemClock.sleep(1700);same("Activity recreation",acks)
            assertSame(account,model.session)
            acks=state().getInt("syncAcks");scenario.onActivity{it.finishAndRemoveTask()};SystemClock.sleep(2500);same("task removed",acks)
            scenario.close();scenario=ActivityScenario.launch(MainActivity::class.java);SystemClock.sleep(1700);same("return after task removal",acks)
            assertEquals("A replacement tunnel was opened",opens,state().getInt("opens"))
            if(InstrumentationRegistry.getArguments().getString("screenshots")!="false")device.takeScreenshot(File(folder,"retained-session.png"))
            ui{File(folder,"retained-diagnostics.txt").writeText(original.diagnostics())}
            // The notification's real Disconnect pending intent ends only the remote desktop.
            manager.activeNotifications.first{it.id==RemoteSessionService.NOTIFICATION}.notification.actions.first().actionIntent.send()
            await("Disconnect did not return to Connections"){model.remote==null&&device.hasObject(By.text("Connections"))}
            await("Tunnel or foreground service survived Disconnect"){state().getInt("active")==0&&manager.activeNotifications.none{it.id==RemoteSessionService.NOTIFICATION}}
            assertSame(account,model.session);notes+="PASS notification Disconnect: service/tunnel ended, account retained"
            ui{model.open(RemoteConnection("fixture","1","Geometry desktop","rdp"))};ready();val beforeDrop=state().getInt("opens")
            post("drop");await("Network loss not reported"){device.hasObject(By.text("Connection failed"))||device.hasObject(By.text("Session disconnected"))}
            SystemClock.sleep(1800);assertEquals(beforeDrop,state().getInt("opens"));assertFalse(model.live.serviceWanted)
            ui{model.live.reconnect()};ready();assertEquals(beforeDrop+1,state().getInt("opens"));assertEquals(1,state().getInt("active"))
            notes+="PASS controlled socket loss: no retry loop; explicit reconnect opens exactly one new tunnel"
            device.findObject(By.desc("Session controls")).click();SystemClock.sleep(300);device.findObject(By.text("Session")).click();SystemClock.sleep(300)
            // This control may sit below the fold on a denser emulator configuration.
            val exitLabel=By.text("Disconnect and exit")
            repeat(8){
                if(android.os.Build.VERSION.SDK_INT>=33)instrument.uiAutomation.clearCache()
                val button=device.findObject(exitLabel)
                if(button==null||button.visibleBounds.height()<30){
                    val region=device.findObject(By.scrollable(true))?.visibleBounds
                    if(region!=null)device.swipe(region.centerX(),region.top+region.height()*8/10,region.centerX(),region.top+region.height()*2/10,25)
                    SystemClock.sleep(250)
                }
            }
            val exit=device.findObject(exitLabel);assertNotNull("Disconnect and exit control",exit);exit.click();SystemClock.sleep(300)
            await("Disconnect confirmation"){device.hasObject(By.text("Disconnect from this desktop?"))};device.findObject(By.text("Disconnect")).click()
            await("Explicit exit left a tunnel"){model.remote==null&&state().getInt("active")==0&&!model.live.serviceWanted}
            notes+="PASS explicit Disconnect and exit"
            File(folder,"background-results.txt").writeText(notes.joinToString("\n"))
        }finally{device.wakeUp();device.executeShellCommand("wm dismiss-keyguard");ui{model.logout()};SystemClock.sleep(300);scenario.close()}
    }
}
