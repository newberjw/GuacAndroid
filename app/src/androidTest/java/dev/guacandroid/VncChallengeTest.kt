package dev.guacandroid

import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.URL
import java.io.File

class VncChallengeTest {
    private val instrument=InstrumentationRegistry.getInstrumentation()
    private val device=UiDevice.getInstance(instrument)
    private fun await(message:String,predicate:()->Boolean){val end=SystemClock.elapsedRealtime()+18000;while(SystemClock.elapsedRealtime()<end){if(predicate())return;SystemClock.sleep(100)};fail(message)}
    private fun state()=URL("${TestEndpoint.base}fixture/state").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
    @Test fun passwordOnlyChallengeBeforeFirstSyncAndSavedVncRender(){
        val context=instrument.targetContext;check(context.packageName.endsWith(".releasecheck"))
        val scenario=ActivityScenario.launch(MainActivity::class.java);lateinit var model:AppModel
        val before=context.getSharedPreferences("guacamole-passwords-v1",0).all.toMap()
        fun ui(block:()->Unit)=instrument.runOnMainSync(block)
        fun ready(){await("VNC image did not become ready"){var ready=false;ui{ready=model.live.controller?.sessionState=="connected"&&model.live.controller?.running==true};ready&&!device.hasObject(By.text("Remote sign-in"))}}
        fun close(){ui{model.live.disconnect()};await("Connections not restored"){model.remote==null&&state().getInt("active")==0}}
        try {
            scenario.onActivity{model=it.model;model.logout();model.select(ServerProfile("vnc-fixture","VNC fixture",TestEndpoint.base,"fixture-user"))}
            await("Gateway"){model.gateState=="none"};ui{model.login("fixture-user","fixture-password")};await("Login"){model.session!=null&&!model.busy}
            val account=model.session
            listOf("vnc-interactive","vnc-before-sync","vnc-repeat").forEach { identifier ->
                val argc=state().getInt("argumentsReceived")
                ui{model.open(RemoteConnection("fixture",identifier,"Interactive VNC fixture","vnc"))}
                await("Password prompt vanished on first sync"){device.hasObject(By.text("Remote sign-in"))};SystemClock.sleep(1300)
                assertTrue("First CONNECTED cleared challenge",device.hasObject(By.text("Remote sign-in")))
                assertEquals(1,device.findObjects(By.clazz("android.widget.EditText")).size)
                device.findObject(By.clazz("android.widget.EditText")).text="dummy-vnc-password"
                device.findObject(By.text("Continue")).click()
                if(identifier=="vnc-repeat"){
                    await("Fresh same-fields challenge"){state().getInt("argumentsReceived")==argc+1&&device.hasObject(By.text("Remote sign-in"))&&device.findObject(By.clazz("android.widget.EditText"))?.text.orEmpty().isEmpty()}
                    device.findObject(By.clazz("android.widget.EditText")).text="dummy-vnc-password"
                    device.findObject(By.text("Continue")).click()
                }
                ready()
                assertEquals(argc+if(identifier=="vnc-repeat")2 else 1,state().getInt("argumentsReceived"));assertFalse(device.hasObject(By.textStartsWith("Establishing remote")))
                assertFalse(device.hasObject(By.text("Waiting for the remote display…")))
                // Real touchscreen input immediately after the credential dialog, with letterboxing.
                val origin=IntArray(2);var width=0;var height=0
                ui{model.live.controller!!.web.apply{getLocationOnScreen(origin);width=this.width;height=this.height}}
                val x=origin[0]+width/2;val y=origin[1]+height/2
                val start=state().getJSONArray("mouse").length()
                device.swipe(x,y,x+100,y+50,25)
                await("Trackpad input missing after VNC password"){state().getJSONArray("mouse").length()>start}
                val moves=state().getJSONArray("mouse")
                assertTrue("Pointer must move after dialog",(start until moves.length()).any{moves.getJSONArray(it).getInt(0)>960})
                val clicks=state().getJSONArray("mouse").length();device.click(x,y)
                await("Tap click missing after VNC password"){val a=state().getJSONArray("mouse");(clicks until a.length()).any{a.getJSONArray(it).getInt(2)==1}}
                val keyCount=state().getJSONArray("keys").length()
                ui{model.live.controller!!.keyboard()};SystemClock.sleep(400)
                device.pressKeyCode(android.view.KeyEvent.KEYCODE_A)
                await("Keyboard input missing after VNC password"){val a=state().getJSONArray("keys");(keyCount until a.length()).any{a.getJSONArray(it).getInt(0)==97&&a.getJSONArray(it).getInt(1)==1}}
                ui{model.live.controller!!.hideKeyboard()};SystemClock.sleep(300)
                val folder=File(context.getExternalFilesDir(null),"background-patch").apply{mkdirs()}
                if(InstrumentationRegistry.getArguments().getString("screenshots")!="false")device.takeScreenshot(File(folder,"vnc-synthetic-connected.png"));ui{model.live.controller!!.captureDiagnostics{report->File(folder,"vnc-diagnostics.txt").writeText(report)}};await("Input snapshot missing"){val snapshot=File(folder,"vnc-diagnostics.txt");snapshot.exists()&&snapshot.readText().contains("Input mode=trackpad")};assertTrue(File(folder,"vnc-diagnostics.txt").readText().contains("ready=true"))
                close();assertSame(account,model.session)
            }
            ui{model.open(RemoteConnection("fixture","vnc-interactive","Wrong password VNC fixture","vnc"))}
            await("Wrong-password prompt"){device.hasObject(By.text("Remote sign-in"))}
            device.findObject(By.clazz("android.widget.EditText")).text="wrong-dummy-password";device.findObject(By.text("Continue")).click()
            await("Wrong VNC password should fail visibly"){device.hasObject(By.text("Connection failed"))};assertSame(account,model.session);close()
            ui{model.open(RemoteConnection("fixture","vnc-saved","Configured VNC fixture","vnc"))};ready();assertFalse(device.hasObject(By.text("Remote sign-in")));close()
            assertEquals("Remote password entered account password storage",before,context.getSharedPreferences("guacamole-passwords-v1",0).all)
        }catch(e:Throwable){
            val folder=File(context.getExternalFilesDir(null),"background-patch").apply{mkdirs()}
            ui{File(folder,"vnc-failure.txt").writeText(model.live.controller?.diagnostics()?:"No controller")}
            throw e
        }finally{ui{model.logout()};SystemClock.sleep(300);scenario.close()}
    }
}
