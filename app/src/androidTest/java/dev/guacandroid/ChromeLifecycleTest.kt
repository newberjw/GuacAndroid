package dev.guacandroid

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Synthetic loopback service only. No real profile, password, or desktop is accessed. */
class ChromeLifecycleTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val device=UiDevice.getInstance(instrumentation)
    private lateinit var scenario:ActivityScenario<MainActivity>
    private lateinit var model:AppModel
    private val context get()=instrumentation.targetContext
    private val folder get()=File(context.getExternalFilesDir(null),"v05-validation").apply{mkdirs()}
    private fun waitFor(message:String,condition:()->Boolean) {
        val end=SystemClock.elapsedRealtime()+12000
        while(SystemClock.elapsedRealtime()<end){if(condition())return;SystemClock.sleep(150)}
        capture("lifecycle-failure");device.dumpWindowHierarchy(File(folder,"lifecycle-failure.xml"));fail(message)
    }
    private fun state()=URL("${TestEndpoint.base}fixture/state").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
    private fun post(path:String){(URL("${TestEndpoint.base}fixture/$path").openConnection() as HttpURLConnection).apply{requestMethod="POST";connectTimeout=3000;readTimeout=3000}.inputStream.close()}
    private fun tap(text:String){
        waitFor("Missing $text"){device.hasObject(By.text(text))}
        device.findObject(By.text(text)).click();device.waitForIdle(800);SystemClock.sleep(150)
    }
    private fun showMenu(tab:String){device.findObject(By.desc("Session controls")).click();tap(tab)}
    private fun capture(name:String){assertTrue(device.takeScreenshot(File(folder,"$name.png")))}
    private fun modelCheck(predicate:()->Boolean):Boolean{var result=false;scenario.onActivity{result=predicate()};return result}
    private fun connected(){waitFor("Fixture tunnel did not become active"){state().getInt("active")==1&&device.hasObject(By.desc("Session controls"))};SystemClock.sleep(650)}
    private fun layout():JSONObject {
        val result=JSONObject()
        scenario.onActivity {activity->
            val web=activity.activeRemote!!.web;val root=activity.window.decorView
            val loc=IntArray(2);web.getLocationInWindow(loc)
            val insets=ViewCompat.getRootWindowInsets(root)!!
            val safe=insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            result.put("windowWidth",root.width).put("windowHeight",root.height)
                .put("webX",loc[0]).put("webY",loc[1]).put("webWidth",web.width).put("webHeight",web.height)
                .put("safeLeft",safe.left).put("safeTop",safe.top).put("safeRight",safe.right).put("safeBottom",safe.bottom)
        }
        return result
    }
    private fun fullWindow(){waitFor("Immersive WebView reserves hidden system-bar space"){val j=layout();j.getInt("webX")==0&&j.getInt("webY")==0&&j.getInt("webWidth")==j.getInt("windowWidth")&&j.getInt("webHeight")==j.getInt("windowHeight")}}
    private fun barToggle(){
        showMenu("Display")
        val control=By.desc("Show Android system bars")
        for(i in 0..5){if(device.hasObject(control))break;device.findObject(By.scrollable(true))?.scroll(Direction.DOWN,.65f);SystemClock.sleep(150)}
        assertTrue("System bar switch inaccessible",device.hasObject(control));device.findObject(control).click();tap("Close");SystemClock.sleep(700)
    }
    private fun foreground(){context.startActivity(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));SystemClock.sleep(800)}

    @Test fun immersiveChromeAndSeparateSessionLifecycles() {
        val servers=context.getSharedPreferences("servers",Context.MODE_PRIVATE)
        val selectedId=servers.getString("selected-profile",null)
        val prefs=context.getSharedPreferences("session-controls",Context.MODE_PRIVATE)
        val saved=prefs.all.toMap()
        prefs.edit().putBoolean("show-system-bars",false).putInt("corner",3).putFloat("edge-y",1f).commit()
        device.setOrientationNatural()
        scenario=ActivityScenario.launch(MainActivity::class.java)
        try {
            scenario.onActivity{activity->
                model=AppModel(activity.application)
                model.select(ServerProfile("v05-fixture","Refinement fixture",TestEndpoint.base,"fixture-user"))
                activity.setContent{GuacTheme{Surface{App(activity,model)}}}
            }
            waitFor("Fixture discovery failed"){modelCheck{model.gateState=="none"}}
            scenario.onActivity{model.login("fixture-user","fixture-password")}
            tap("Geometry desktop");connected();fullWindow()
            val auth= arrayOfNulls<LoginSession>(1)
            scenario.onActivity{auth[0]=model.session}
            val starting=state();val logouts=starting.getInt("logouts");val opens=starting.getInt("opens")
            File(folder,"v05-window-metrics.txt").writeText("Portrait immersive: ${layout()}\n")
            capture("v05-01-immersive-full-window")
            // A mid-edge preference survives reopening, rotation and keyboard layouts.
            val button=device.findObject(By.desc("Session controls")).visibleBounds
            val presses=state().getJSONArray("mouse").length()
            device.swipe(button.centerX(),button.centerY(),120,1200,30);SystemClock.sleep(350)
            val moved=device.findObject(By.desc("Session controls")).visibleBounds
            assertTrue(moved.centerX()<device.displayWidth/2)
            assertTrue(prefs.getFloat("edge-y",0f) in .3f.. .7f)
            val mouse=state().getJSONArray("mouse")
            for(i in presses until mouse.length())assertEquals("Floating drag clicked remote",0,mouse.getJSONArray(i).getInt(2))
            val preferred=prefs.getFloat("edge-y",0f)
            showMenu("Session");tap("Disconnect")
            capture("v05-02-disconnect-confirmation");tap("Cancel")
            assertTrue(modelCheck{model.session===auth[0]&&model.remote!=null})
            assertEquals(opens,state().getInt("opens"));assertEquals(logouts,state().getInt("logouts"));assertEquals(1,state().getInt("active"))
            tap("Close");fullWindow()
            barToggle()
            waitFor("Visible bars did not use remaining safe area"){val j=layout();j.getInt("webY")==j.getInt("safeTop")&&j.getInt("webHeight")==j.getInt("windowHeight")-j.getInt("safeTop")-j.getInt("safeBottom")&&j.getInt("webHeight")<j.getInt("windowHeight")}
            File(folder,"v05-window-metrics.txt").appendText("Portrait visible bars: ${layout()}\n")
            capture("v05-03-visible-system-bars")
            barToggle();fullWindow()
            // Transient bars overlay the full viewport without adding reserved space.
            scenario.onActivity{WindowCompat.getInsetsController(it.window,it.window.decorView).show(WindowInsetsCompat.Type.systemBars())}
            SystemClock.sleep(500);fullWindow();capture("v05-04-transient-bars")
            scenario.onActivity{it.setSessionBars(false)};SystemClock.sleep(400)
            device.setOrientationLeft();SystemClock.sleep(1000);fullWindow()
            File(folder,"v05-window-metrics.txt").appendText("Landscape immersive: ${layout()}\n")
            val rotated=device.findObject(By.desc("Session controls")).visibleBounds
            assertTrue(rotated.left>=0&&rotated.right<=device.displayWidth&&rotated.top>=0&&rotated.bottom<=device.displayHeight)
            assertEquals(preferred,prefs.getFloat("edge-y",0f),.001f)
            device.setOrientationNatural();SystemClock.sleep(800)
            showMenu("Keys");tap("Show Keyboard");SystemClock.sleep(700)
            val imeButton=device.findObject(By.desc("Session controls")).visibleBounds
            assertTrue(imeButton.bottom<=layout().getInt("webHeight"));assertEquals(preferred,prefs.getFloat("edge-y",0f),.001f)
            device.pressBack();SystemClock.sleep(800);fullWindow()
            showMenu("Session");tap("Disconnect");tap("Disconnect")
            waitFor("Disconnect did not return to authenticated browser"){device.hasObject(By.text("Geometry desktop"))&&state().getInt("active")==0}
            assertTrue(modelCheck{model.session===auth[0]&&model.selected?.id=="v05-fixture"&&model.remote==null})
            assertEquals(logouts,state().getInt("logouts"))
            capture("v05-05-authenticated-connections")
            device.pressBack();SystemClock.sleep(500);foreground()
            assertTrue("Back from browser logged out",modelCheck{model.session===auth[0]})
            tap("Second desktop");connected()
            assertEquals("second",state().getJSONObject("lastConnection").getString("source"))
            assertEquals("1",state().getJSONObject("lastConnection").getString("id"))
            showMenu("Keys");tap("Ctrl");tap("Close")
            device.pressHome();SystemClock.sleep(800);foreground()
            waitFor("Background did not close remote transport"){state().getInt("active")==0}
            assertTrue(modelCheck{model.session===auth[0]})
            val keys=state().getJSONArray("keys")
            assertEquals("Focus loss did not release Ctrl",0,keys.getJSONArray(keys.length()-1).getInt(1))
            tap("Reconnect");connected()
            showMenu("Session");tap("Reconnect");connected()
            assertEquals("Overlapping tunnels",1,state().getInt("maxActive"))
            showMenu("Session");tap("Disconnect");tap("Disconnect")
            waitFor("Connections missing after second disconnect"){device.hasObject(By.text("Second desktop"))}
            post("forbid");scenario.onActivity{model.refresh()}
            waitFor("Permission refresh incomplete"){modelCheck{!model.busy}}
            assertTrue("A connection permission error logged out a valid session",modelCheck{model.session===auth[0]})
            post("forbid");post("expire");scenario.onActivity{model.refresh()}
            waitFor("Expired server token was retained"){modelCheck{model.session==null&&!model.busy}}
            assertTrue(modelCheck{model.selected?.id=="v05-fixture"});assertEquals(logouts,state().getInt("logouts"))
            capture("v05-06-expired-sign-in")
            scenario.onActivity{model.login("fixture-user","fixture-password")}
            waitFor("Sign-in after expiry failed"){device.hasObject(By.text("Geometry desktop"))}
            tap("Log out")
            waitFor("Explicit logout was not revoked"){state().getInt("logouts")==logouts+1}
            assertTrue(modelCheck{model.session==null&&model.selected==null&&model.remote==null})
            File(folder,"v05-window-metrics.txt").appendText("PASS: cancel, disconnect, switch source, Back/background, focus release, reconnect, permission denial, expiry and explicit logout. Maximum simultaneous fixture tunnels: ${state().getInt("maxActive")}\n")
        } finally {
            scenario.onActivity{if(::model.isInitialized&&model.session!=null)model.logout()};SystemClock.sleep(400)
            scenario.close();device.setOrientationNatural();device.unfreezeRotation()
            prefs.edit().clear().apply{saved.forEach{(key,value)->when(value){is String->putString(key,value);is Boolean->putBoolean(key,value);is Int->putInt(key,value);is Float->putFloat(key,value);is Long->putLong(key,value)}}}.commit()
            servers.edit().putString("selected-profile",selectedId).commit()
            if(state().optBoolean("forbidden"))post("forbid")
        }
    }
}
