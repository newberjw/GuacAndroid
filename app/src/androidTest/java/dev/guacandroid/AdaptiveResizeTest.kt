package dev.guacandroid

import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Restores its own emulator override in finally; never changes the normal package/data. */
class AdaptiveResizeTest {
    private val instrument=InstrumentationRegistry.getInstrumentation()
    private val device=UiDevice.getInstance(instrument)
    private fun ui(f:()->Unit)=instrument.runOnMainSync(f)
    private fun shell(command:String)=instrument.uiAutomation.executeShellCommand(command).use{android.os.ParcelFileDescriptor.AutoCloseInputStream(it).bufferedReader().readText().trim()}
    private fun waitFor(message:String,f:()->Boolean){val end=SystemClock.elapsedRealtime()+20000;while(SystemClock.elapsedRealtime()<end){if(runCatching(f).getOrDefault(false))return;SystemClock.sleep(100)};fail(message)}
    private fun state()=URL("${TestEndpoint.base}fixture/state").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
    @Test fun narrowSplitWindowWhenSupported(){
        check(instrument.targetContext.packageName.endsWith(".releasecheck"))
        val original=shell("wm size");val override=Regex("Override size: (\\d+x\\d+)").find(original)?.groupValues?.get(1)
        val scene=ActivityScenario.launch(MainActivity::class.java);var task=0;var density=1f
        val wm="dumpsys activity service com.android.systemui/.SystemUIService WMShell splitscreen"
        try{
            scene.onActivity{it.model.logout();it.model.backToServers();task=it.taskId;density=it.resources.displayMetrics.density}
            shell("wm size ${(640*density).toInt()}x${(400*density).toInt()}");SystemClock.sleep(700)
            // Commands verified from this emulator's WMShell help. Only this verifier task is moved.
            shell("$wm moveToSideStage $task 0");SystemClock.sleep(1200)
            var multi=false;var width=0;var height=0
            scene.onActivity{multi=it.isInMultiWindowMode;width=it.window.decorView.width;height=it.window.decorView.height}
            val result=JSONObject().put("multiWindow",multi).put("windowWidthDp",width/density).put("windowHeightDp",height/density)
                .put("narrowWindowDemonstrated",multi&&width/density<400)
            instrument.sendStatus(0,android.os.Bundle().apply{putString("narrowWindowResult",result.toString())})
            org.junit.Assume.assumeTrue("Window manager did not enable a narrow split task; ordinary 320 dp window tests are separate",multi&&width/density<400)
            waitFor("Add server remains reachable"){device.hasObject(androidx.test.uiautomator.By.text("Add server"))}
            device.findObject(androidx.test.uiautomator.By.text("Add server")).click()
            waitFor("Narrow window editor"){device.hasObject(androidx.test.uiautomator.By.text("Guacamole base URL"))}
            device.pressBack()
        }finally{
            shell("$wm exitSplitScreen $task")
            shell(if(override==null)"wm size reset" else "wm size $override")
            scene.close()
        }
    }
    @Test fun resizeRotateKeyboardAndBackgroundKeepTheSameAccountAndTunnel(){
        check(instrument.targetContext.packageName.endsWith(".releasecheck"))
        val original=shell("wm size");val override=Regex("Override size: (\\d+x\\d+)").find(original)?.groupValues?.get(1)
        val scenario=ActivityScenario.launch(MainActivity::class.java);lateinit var model:AppModel
        try{
            scenario.onActivity{model=it.model;model.logout();model.select(ServerProfile("adaptive-resize-fixture","Resize fixture",TestEndpoint.base,"fixture-user"))}
            waitFor("Discovery"){model.gateState=="none"};ui{model.login("fixture-user","fixture-password")};waitFor("Login"){model.session!=null&&!model.busy}
            ui{model.open(RemoteConnection("fixture","1","Resize desktop","rdp"))};waitFor("Display"){model.live.controller?.sessionState=="connected"}
            val c=model.live.controller!!;val account=model.session
            fun js(code:String):JSONObject{val latch=CountDownLatch(1);var raw="";ui{c.web.evaluateJavascript(code){raw=it;latch.countDown()}};assertTrue(latch.await(5,TimeUnit.SECONDS));return JSONObject(org.json.JSONTokener(raw).nextValue().toString())}
            ui{c.configure(DesktopSettings(false,1920,1080));c.command("fill");c.command(JSONObject().put("type","zoom").put("factor",1.25))};SystemClock.sleep(800)
            fun scale()=js("JSON.stringify({scale:parseFloat(document.getElementById('screen').firstChild.style.zoom)})").getDouble("scale")
            val zoom=scale();val start=state();val sizes=start.getJSONArray("resizes").length()
            for(size in listOf("945x1680","1575x2520","2520x1575")){
                shell("wm size $size");SystemClock.sleep(900)
                assertSame(account,model.session);assertSame(c,model.live.controller);assertEquals(zoom,scale(),.02)
                assertEquals(start.getInt("opens"),state().getInt("opens"));assertEquals(sizes,state().getJSONArray("resizes").length())
                ui{c.keyboard()};SystemClock.sleep(650);ui{c.hideKeyboard()};SystemClock.sleep(650)
                assertSame(c,model.live.controller)
            }
            ui{c.configure(DesktopSettings())};SystemClock.sleep(900);val auto=state().getJSONArray("resizes").length()
            shell("wm size 1080x1920");waitFor("Optional automatic sizing remains active"){state().getJSONArray("resizes").length()>auto}
            device.setOrientationLeft();SystemClock.sleep(800);device.setOrientationNatural();SystemClock.sleep(800)
            assertSame(c,model.live.controller);assertEquals(start.getInt("opens"),state().getInt("opens"))
            device.pressHome();SystemClock.sleep(500)
            instrument.targetContext.startActivity(android.content.Intent(instrument.targetContext,MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
            SystemClock.sleep(700);assertSame(account,model.session);assertSame(c,model.live.controller)
            ui{model.live.disconnect()};waitFor("Authenticated connection list"){model.remote==null&&!model.remoteClosing};assertSame(account,model.session)
        }finally{shell(if(override==null)"wm size reset" else "wm size $override");device.unfreezeRotation();ui{model.logout()};scenario.close()}
    }
}
