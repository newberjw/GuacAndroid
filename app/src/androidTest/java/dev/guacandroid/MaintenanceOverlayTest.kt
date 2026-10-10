package dev.guacandroid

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

class MaintenanceOverlayTest {
    private val device=UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private fun await(message:String,test:()->Boolean){val end=SystemClock.elapsedRealtime()+16000;while(SystemClock.elapsedRealtime()<end){if(test())return;SystemClock.sleep(100)};fail(message)}
    private fun post(path:String){(URL("${TestEndpoint.base}fixture/$path").openConnection() as HttpURLConnection).apply{requestMethod="POST";connectTimeout=3000;readTimeout=3000}.inputStream.close()}
    @Test fun synchronizedFramesClearOverlayAfterCredentialsAndRepeatedReconnects() {
        check(InstrumentationRegistry.getInstrumentation().targetContext.packageName.endsWith(".releasecheck"))
        val scenario=ActivityScenario.launch(MainActivity::class.java)
        lateinit var model:AppModel
        fun check(test:()->Boolean):Boolean{var result=false;scenario.onActivity{result=test()};return result}
        fun ready(){await("Rendered session retained its progress overlay"){
            check{model.remote!=null} && !device.hasObject(By.textStartsWith("Establishing remote session")) &&
                !device.hasObject(By.textStartsWith("Reconnecting")) && device.hasObject(By.desc("Session controls")) &&
                check{true}.let{var connected=false;scenario.onActivity{connected=it.activeRemote?.diagnostics()?.contains("Session state=connected")==true};connected}
        }}
        fun tap(text:String){device.waitForIdle(700);device.dumpWindowHierarchy(java.io.ByteArrayOutputStream());await("Missing $text"){device.hasObject(By.text(text))};device.findObject(By.text(text)).click();SystemClock.sleep(200)}
        fun menu(){device.findObject(By.desc("Session controls")).click();tap("Session")}
        try {
            post("auth-mode/normal")
            scenario.onActivity{model=it.model;model.logout();model.select(ServerProfile("overlay-fixture","Overlay fixture",TestEndpoint.base,"fixture-user"))}
            await("Gateway discovery"){check{model.gateState=="none"}}
            scenario.onActivity{model.login("fixture-user","fixture-password")}
            await("Fixture login"){check{model.session!=null&&!model.busy}}
            val login=model.session
            repeat(3){
                tap("Geometry desktop");ready()
                post("require")
                await("Remote credentials prompt missing"){device.hasObject(By.text("Remote sign-in"))}
                scenario.onActivity{a->a.activeRemote!!.command(JSONObject().put("type","arguments").put("values",JSONObject().put("username","fixture-user").put("password","fixture-password")))}
                ready();assertFalse(device.hasObject(By.textStartsWith("Completing remote sign")))
                assertFalse(device.hasObject(By.text("Waiting for the remote display…")))
                menu()
                scenario.onActivity{a->a.activeRemote!!.web.evaluateJavascript("setTimeout(()=>GuacBridge.postMessage(JSON.stringify({type:'status',state:'waiting'})),700)",null)}
                tap("Reconnect");ready();SystemClock.sleep(850)
                assertFalse(device.hasObject(By.textStartsWith("Establishing remote session")))
                menu();tap("Disconnect");tap("Cancel");tap("Close");ready()
                menu();tap("Disconnect");tap("Disconnect")
                await("Disconnect lost Connections"){device.hasObject(By.text("Connections"))}
                assertSame(login,model.session)
            }
        } catch(error:Throwable) {
            val folder=java.io.File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),"maintenance").apply{mkdirs()}
            scenario.onActivity{java.io.File(folder,"overlay-diagnostics.txt").writeText(it.activeRemote?.diagnostics()?:"No active controller; remote="+(model.remote!=null))}
            device.dumpWindowHierarchy(java.io.File(folder,"overlay-ui.xml"))
            throw error
        } finally {scenario.onActivity{model.logout()};SystemClock.sleep(400);scenario.close()}
    }
}
