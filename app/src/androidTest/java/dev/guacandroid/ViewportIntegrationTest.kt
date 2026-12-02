package dev.guacandroid

import android.os.SystemClock
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import androidx.activity.compose.setContent
import androidx.compose.material3.*
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Requires the bounded --geometry loopback fixture. Never uses a real saved server or credential. */
class ViewportIntegrationTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val device=UiDevice.getInstance(instrumentation)
    private lateinit var scenario:ActivityScenario<MainActivity>
    private lateinit var model:AppModel
    private fun freshUi(){if(android.os.Build.VERSION.SDK_INT>=33)instrumentation.uiAutomation.clearCache()}
    private fun waitFor(message:String,condition:()->Boolean) {
        val end=SystemClock.elapsedRealtime()+12000
        while(SystemClock.elapsedRealtime()<end){freshUi();if(condition())return;SystemClock.sleep(150)}
        capture("failure-wait");fail(message)
    }
    private fun tap(text:String){
        freshUi()
        if(!device.wait(Until.hasObject(By.text(text)),5000)){
            capture("failure");device.dumpWindowHierarchy(File(instrumentation.targetContext.getExternalFilesDir(null),"v05-validation/failure.xml"));fail("Missing control: $text")
        }
        device.findObject(By.text(text)).click();device.waitForIdle(1000);SystemClock.sleep(100)
    }
    private fun latch(text:String){
        waitFor("Missing modifier control: $text"){
            if(device.hasObject(By.text(text)))true
            else{device.findObject(By.scrollable(true))?.scroll(Direction.UP,.7f);false}
        }
        device.findObject(By.text(text)).longClick()
    }
    private fun shortTouch(x:Int,y:Int){
        val down=SystemClock.uptimeMillis()
        for(action in listOf(android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_UP)) {
            val e=android.view.MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x.toFloat(),y.toFloat(),0)
            e.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
            assertTrue(instrumentation.uiAutomation.injectInputEvent(e,true));e.recycle();SystemClock.sleep(10)
        }
    }
    private fun cmd(type:String,field:String?=null,value:Any?=null){scenario.onActivity{it.activeRemote!!.command(JSONObject().put("type",type).apply{if(type=="pan")put("y",0);if(field!=null)put(field,value)})};SystemClock.sleep(100)}
    private fun js(code:String):JSONObject {
        val result=AtomicReference<String>();val latch=CountDownLatch(1)
        scenario.onActivity{it.activeRemote!!.web.evaluateJavascript(code){value->result.set(value);latch.countDown()}}
        assertTrue(latch.await(5,TimeUnit.SECONDS));return JSONObject(JSONTokener(result.get()).nextValue().toString())
    }
    private fun geometry()=js("""(()=>{const s=document.getElementById('stage'),v=document.getElementById('viewport'),d=document.getElementById('screen').firstChild,r=v.getBoundingClientRect();return JSON.stringify({x:parseFloat(s.style.left),y:parseFloat(s.style.top),w:parseFloat(s.style.width),h:parseFloat(s.style.height),rw:parseFloat(d.style.width),rh:parseFloat(d.style.height),vw:r.width,vh:r.height,dpr:devicePixelRatio});})()""")
    private fun state():JSONObject=URL("${TestEndpoint.base}fixture/state").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
    private fun showMenu(section:String){assertTrue(device.wait(Until.hasObject(By.desc("Session controls")),4000));device.findObject(By.desc("Session controls")).click();tap(section)}
    private fun capture(name:String){if(InstrumentationRegistry.getArguments().getString("screenshots")=="false")return;val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"v05-validation").apply{mkdirs()};assertTrue(device.takeScreenshot(File(folder,"$name.png")))}
    private fun close(a:Double,b:Double){assertEquals(a,b,.8)}
    private fun configure(width:Int,height:Int){scenario.onActivity{it.activeRemote!!.configure(DesktopSettings(false,width,height))};waitFor("Remote size $width x $height not applied"){val g=geometry();kotlin.math.abs(g.getDouble("w")/g.getDouble("h")-width.toDouble()/height)<.002};SystemClock.sleep(500)}
    private fun assertNoPressSince(before:Int){val m=state().getJSONArray("mouse");for(i in before until m.length())assertEquals("Overlay leaked a mouse press",0,m.getJSONArray(i).getInt(2) and 31)}
    private fun keyEvents(start:Int):List<Pair<Int,Int>> {val a=state().getJSONArray("keys");return(start until a.length()).map{a.getJSONArray(it).let{v->v.getInt(0) to v.getInt(1)}}}
    private fun assertKeys(start:Int,expected:List<Pair<Int,Int>>){waitFor("Expected keyboard events did not arrive"){keyEvents(start).size>=expected.size};SystemClock.sleep(100);assertEquals(expected,keyEvents(start))}
    private fun assertAutoSize(){waitFor("Remote resolution did not match the automatic physical viewport"){
        val g=geometry()
        // Received desktop dimensions, independent of local typing magnification.
        val width=(g.getDouble("vw")*g.getDouble("dpr")).coerceIn(320.0,4096.0)
        val height=(g.getDouble("vh")*g.getDouble("dpr")).coerceIn(240.0,4096.0)
        kotlin.math.abs(g.getDouble("rw")-width)<4&&kotlin.math.abs(g.getDouble("rh")-height)<4
    }}
    @Test fun geometryControlsAndImeRunThroughRealWebViewWithoutDuplicateTunnels() {
        val servers=instrumentation.targetContext.getSharedPreferences("servers",android.content.Context.MODE_PRIVATE)
        val selectedId=servers.getString("selected-profile",null)
        (URL("${TestEndpoint.base}fixture/reset").openConnection() as java.net.HttpURLConnection).apply{requestMethod="POST";connectTimeout=3000;readTimeout=3000}.inputStream.close()
        val beforeOpens=state().getInt("opens")
        val prefs=instrumentation.targetContext.getSharedPreferences("session-controls",android.content.Context.MODE_PRIVATE)
        val originalCorner=if(prefs.contains("corner"))prefs.getInt("corner",3) else null
        val originalPolicy=prefs.getString("modifier-policy",null)
        val originalSpeed=if(prefs.contains("pointer-speed"))prefs.getFloat("pointer-speed",1f)else null
        val originalEdge=if(prefs.contains("edge-y"))prefs.getFloat("edge-y",1f) else null
        val originalBars=if(prefs.contains("show-system-bars"))prefs.getBoolean("show-system-bars",false) else null
        prefs.edit().putBoolean("show-system-bars",false).remove("edge-y").commit()
        val displayPrefs=instrumentation.targetContext.getSharedPreferences("desktop-display",android.content.Context.MODE_PRIVATE)
        val displayKey=org.json.JSONArray().put(TestEndpoint.base).put("fixture").put("c").put("1").toString()
        val originalDisplay=displayPrefs.getString(displayKey,null)
        device.setOrientationNatural()
        scenario=ActivityScenario.launch(MainActivity::class.java)
        try {
            scenario.onActivity {activity->
                model=activity.model
                model.select(ServerProfile("v04-fixture","Geometry test fixture",TestEndpoint.base,"fixture-user"))
                activity.setContent {GuacTheme{Surface{App(activity,model)}}}
            }
            waitFor("Fixture access check failed"){var ready=false;scenario.onActivity{ready=model.gateState=="none"};ready}
            scenario.onActivity{model.login("fixture-user","fixture-password")}
            assertTrue(device.wait(Until.hasObject(By.text("Geometry desktop")),10000))
            assertTrue(device.hasObject(By.text("Second desktop")));assertFalse(device.hasObject(By.text("empty")))
            capture("v05-regression-01-connection-browser")
            tap("▸  Work");assertTrue(device.hasObject(By.text("Nested desktop")));tap("‹ Back")
            tap("Geometry desktop")
            waitFor("Renderer did not connect"){runCatching{geometry().getDouble("w")>0}.getOrDefault(false)}
            if(device.wait(Until.hasObject(By.text("Got it")),1500))tap("Got it")
            SystemClock.sleep(400)
            assertFalse(device.hasObject(By.text("Connected · WebSocket")))
            capture("v05-regression-02-floating-control")
            // Each corner is a real native drag, followed by a tap to open and close the panel.
            for((i,target) in listOf(130 to 210,950 to 210,130 to 2200,950 to 2200).withIndex()) {
                val before=state().getJSONArray("mouse").length()
                val button=device.findObject(By.desc("Session controls")).visibleBounds
                device.swipe(button.centerX(),button.centerY(),target.first,target.second,20);SystemClock.sleep(250)
                val after=device.findObject(By.desc("Session controls")).visibleBounds
                capture("corner-$i");assertEquals("Corner $i x=$after",i%2==1,after.centerX()>device.displayWidth/2);assertEquals("Corner $i y=$after",i>=2,after.centerY()>device.displayHeight/2)
                assertEquals("Corner preference was not saved",i,prefs.getInt("corner",-1))
                assertNoPressSince(before)
            }
            showMenu("Mouse")
            val slider=device.findObject(By.desc("Pointer speed"));assertNotNull("Pointer speed slider missing",slider)
            val sliderBounds=slider.visibleBounds;val inputCount=state().getJSONArray("mouse").length()
            device.swipe(sliderBounds.centerX(),sliderBounds.centerY(),sliderBounds.right-12,sliderBounds.centerY(),16)
            SystemClock.sleep(250);assertTrue("Pointer speed not remembered",prefs.getFloat("pointer-speed",1f)>2f);assertNoPressSince(inputCount)
            capture("v052-mouse-controls");tap("Close");showMenu("Keys")
            assertFalse("One-shot chooser must be removed",device.hasObject(By.text("One-shot")))
            capture("v052-keys-controls");tap("Close");showMenu("Clip");capture("v052-clipboard-controls");tap("Close")
            showMenu("Display");capture("v05-regression-03-display-controls");tap("Close")
            // Portrait 1920, portrait 1280 and landscape 1920, using actual WebView dimensions.
            for((index,size) in listOf(1920 to 1080,1280 to 720,1920 to 1080).withIndex()) {
                if(index==2){device.setOrientationLeft();SystemClock.sleep(800)}
                configure(size.first,size.second)
                val resolutionRequests=state().getJSONArray("resizes").length()
                for(view in listOf("fit","fill","one")) {
                    cmd(view);val g=geometry();val scale=g.getDouble("w")/size.first
                    if(view=="fit"){assertTrue(g.getDouble("w")<=g.getDouble("vw")+.8);assertTrue(g.getDouble("h")<=g.getDouble("vh")+.8);close(g.getDouble("x"),(g.getDouble("vw")-g.getDouble("w"))/2);close(g.getDouble("y"),(g.getDouble("vh")-g.getDouble("h"))/2)}
                    if(view=="fill")close(g.getDouble("h"),g.getDouble("vh"))
                    if(view=="one")close(scale*g.getDouble("dpr"),1.0)
                    val before=geometry();showMenu("Session");tap("Close");val after=geometry()
                    for(key in listOf("x","y","w","h","vw","vh"))close(before.getDouble(key),after.getDouble(key))
                    // Real Android touch reaches the official direct helper and native tunnel.
                    cmd("mode","mode","direct")
                    val current=geometry();val rx=(current.getDouble("vw")/2-current.getDouble("x"))/scale;val ry=(current.getDouble("vh")/2-current.getDouble("y"))/scale
                    val location=IntArray(2);scenario.onActivity{it.activeRemote!!.web.getLocationOnScreen(location)}
                    val n=state().getJSONArray("mouse").length()
                    device.click(location[0]+(current.getDouble("vw")*current.getDouble("dpr")/2).toInt(),location[1]+(current.getDouble("vh")*current.getDouble("dpr")/2).toInt())
                    waitFor("Pointer did not arrive"){state().getJSONArray("mouse").length()>n}
                    SystemClock.sleep(350);val moves=state().getJSONArray("mouse");val press=(n until moves.length()).map{moves.getJSONArray(it)}.firstOrNull{it.getInt(2)==1}
                    assertNotNull("Direct click missing",press);assertEquals(rx,press!!.getDouble(0),4.0);assertEquals(ry,press.getDouble(1),4.0)
                }
                assertEquals("Local viewing controls changed remote resolution",resolutionRequests,state().getJSONArray("resizes").length())
            }
            device.setOrientationNatural();SystemClock.sleep(800);configure(1920,1080);cmd("fill");cmd("mode","mode","pan")
            val beforePan=geometry();val n=state().getJSONArray("mouse").length()
            device.swipe(800,1200,300,1200,20);SystemClock.sleep(250)
            assertTrue(geometry().getDouble("x")<beforePan.getDouble("x"));assertNoPressSince(n)
            val location=IntArray(2);scenario.onActivity{it.activeRemote!!.web.getLocationOnScreen(location)}
            device.findObject(By.clazz("android.webkit.WebView")).pinchOpen(.4f);SystemClock.sleep(250)
            assertTrue("Pinch did not zoom",geometry().getDouble("w")>beforePan.getDouble("w"));assertNoPressSince(n)
            capture("v05-regression-04-fill-and-pan")
            // Both horizontal extremes remain reachable after fill-height/pinch.
            for(direction in listOf(-100,100)) {
                cmd("pan","x",direction);val g=geometry()
                if(direction<0)assertTrue(g.getDouble("x")>=0) else assertTrue(g.getDouble("x")<=g.getDouble("vw")-g.getDouble("w"))
            }
            cmd("mode","mode","trackpad");cmd("fit")
            var mouseStart=state().getJSONArray("mouse").length()
            device.swipe(440,1100,600,1200,15);SystemClock.sleep(200)
            val motion=state().getJSONArray("mouse");assertTrue("Trackpad movement missing",motion.length()>mouseStart)
            assertTrue((mouseStart until motion.length()).any{motion.getJSONArray(it).getInt(0)!=motion.getJSONArray(mouseStart).getInt(0)})
            mouseStart=motion.length();device.click(500,1000);SystemClock.sleep(400)
            var clicks=state().getJSONArray("mouse");assertEquals(1,(mouseStart until clicks.length()).count{clicks.getJSONArray(it).getInt(2)==1})
            mouseStart=clicks.length();shortTouch(500,1000);SystemClock.sleep(30);shortTouch(500,1000);SystemClock.sleep(400)
            clicks=state().getJSONArray("mouse");assertEquals("Double tap duplicated clicks",2,(mouseStart until clicks.length()).count{clicks.getJSONArray(it).getInt(2)==1})
            showMenu("Mouse");mouseStart=state().getJSONArray("mouse").length();tap("Right Click");tap("Scroll ↑");tap("Scroll ↓");tap("Drag Lock");tap("Close")
            device.swipe(450,1100,550,1100,15);showMenu("Mouse") // Opening controls releases drag.
            val buttons=state().getJSONArray("mouse");val masks=(mouseStart until buttons.length()).map{buttons.getJSONArray(it).getInt(2)}
            assertTrue(masks.containsAll(listOf(4,8,16,1)));assertEquals(0,masks.last());tap("Close")
            // Auto sizing responds to native IME and rotation; local zoom never opens another tunnel.
            showMenu("Display")
            for(i in 0..5){if(device.hasObject(By.desc("Auto-resize remote desktop")))break;device.findObject(By.scrollable(true))?.scroll(Direction.DOWN,.55f);SystemClock.sleep(150)}
            val auto=device.findObject(By.desc("Auto-resize remote desktop"));assertNotNull("Auto-resize switch missing",auto)
            if(auto.isChecked){auto.click();device.waitForIdle(1000)}
            auto.click();device.waitForIdle(1000)
            tap("Close");SystemClock.sleep(900)
            cmd("fit");assertAutoSize();showMenu("Keys");latch("Ctrl");tap("Show Keyboard")
            val input=AtomicReference<android.view.inputmethod.InputConnection>()
            scenario.onActivity{input.set(it.activeRemote!!.ime.onCreateInputConnection(EditorInfo()))}
            val keyStart=state().getJSONArray("keys").length()
            instrumentation.runOnMainSync{input.get().commitText("c",1)};SystemClock.sleep(250)
            val keys=state().getJSONArray("keys");val suffix=(keyStart until keys.length()).map{keys.getJSONArray(it).let{a->a.getInt(0) to a.getInt(1)}}
            assertEquals(listOf(99 to 1,99 to 0),suffix)
            SystemClock.sleep(700);assertAutoSize();val keyboard=geometry();capture("v05-regression-05-keyboard")
            device.pressBack();SystemClock.sleep(1000);assertTrue(geometry().getDouble("vh")>keyboard.getDouble("vh"))
            assertAutoSize();showMenu("Keys");tap("Release all keys (recovery)")
            val altStart=state().getJSONArray("keys").length();latch("Alt")
            assertTrue(device.wait(Until.hasObject(By.text("Held: Alt")),3000));tap("Tab")
            assertKeys(altStart,listOf(0xFFE9 to 1,0xFF09 to 1,0xFF09 to 0));tap("Alt");SystemClock.sleep(150)
            assertEquals(0xFFE9 to 0,keyEvents(altStart).last())
            latch("Ctrl");tap("Show Keyboard")
            val shortcutStart=state().getJSONArray("keys").length()
            instrumentation.runOnMainSync{input.get().commitText("cv",1)};SystemClock.sleep(200)
            assertKeys(shortcutStart,listOf(99 to 1,99 to 0,118 to 1,118 to 0))
            device.pressBack();SystemClock.sleep(700);showMenu("Keys");tap("Release all keys (recovery)")
            assertEquals(0xFFE3 to 0,keyEvents(shortcutStart).last())
            val cadStart=state().getJSONArray("keys").length();tap("Ctrl+Alt+Delete");tap("Send")
            assertKeys(cadStart,listOf(0xFFE3 to 1,0xFFE9 to 1,0xFFFF to 1,0xFFFF to 0,0xFFE9 to 0,0xFFE3 to 0))
            tap("Release all keys (recovery)");tap("Show Keyboard")
            val typingStart=state().getJSONArray("keys").length()
            instrumentation.runOnMainSync{input.get().commitText("A b.!",1);input.get().deleteSurroundingText(1,0);input.get().sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_ENTER));input.get().sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_ENTER))}
            assertKeys(typingStart,listOf(65,32,98,46,33,0xFF08,0xFF0D).flatMap{listOf(it to 1,it to 0)})
            device.pressBack();SystemClock.sleep(800)
            device.setOrientationLeft();SystemClock.sleep(1000);val landscape=geometry();assertTrue(landscape.getDouble("vw")>landscape.getDouble("vh"))
            assertAutoSize();showMenu("Session");capture("v05-regression-06-session-info")
            for(i in 0..6){
                freshUi()
                var target=device.findObject(By.text("Copy Diagnostics"))
                // Wait for the complete clickable cell; a wrapped label can be partially
                // visible while its center still falls outside the clipped scroll region.
                while(target!=null&&!target.isClickable)target=target.parent
                if(target!=null&&target.visibleBounds.height()>=47*instrumentation.targetContext.resources.displayMetrics.density)break
                val r=device.findObject(By.scrollable(true)).visibleBounds
                device.swipe(r.centerX(),r.top+(r.height()*.85).toInt(),r.centerX(),r.top+(r.height()*.25).toInt(),24)
                device.waitForIdle(800)
            }
            // UiAutomator's idle signal does not guarantee a Compose fling has settled.
            var lastBounds:android.graphics.Rect?=null;var stableBounds=0
            waitFor("Copy button did not settle"){
                val current=device.findObject(By.text("Copy Diagnostics"))?.visibleBounds
                stableBounds=if(current!=null&&current==lastBounds)stableBounds+1 else 0
                lastBounds=current;stableBounds>=4
            }
            device.waitForIdle(1200);freshUi()
            var copyButton=device.findObject(By.text("Copy Diagnostics"))
            while(copyButton!=null&&!copyButton.isClickable)copyButton=copyButton.parent
            assertNotNull("Copy diagnostics button missing",copyButton)
            val copyBounds=copyButton!!.visibleBounds
            File(instrumentation.targetContext.getExternalFilesDir(null),"v05-validation/copy-button-bounds.txt").writeText(copyBounds.toString())
            instrumentation.uiAutomation.executeShellCommand("input tap ${copyBounds.centerX()} ${copyBounds.centerY()}").close()
            waitFor("Diagnostics copy feedback missing"){device.hasObject(By.text("Diagnostics Copied"))};capture("v05-regression-07-landscape-controls");tap("Close")
            assertEquals("Unexpected duplicate tunnel",beforeOpens+1,state().getInt("opens"))
            device.setOrientationNatural();SystemClock.sleep(700)
            showMenu("Session");tap("Reconnect")
            waitFor("Explicit reconnect failed"){state().getInt("opens")==beforeOpens+2&&runCatching{geometry().getDouble("w")>0}.getOrDefault(false)}
            val restoredButton=device.findObject(By.desc("Session controls")).visibleBounds
            assertTrue(restoredButton.centerX()>device.displayWidth/2&&restoredButton.centerY()>device.displayHeight/2)
            showMenu("Session");tap("Disconnect");tap("Disconnect")
            assertTrue(device.wait(Until.hasObject(By.text("Geometry desktop")),5000))
        } finally {
            scenario.onActivity{if(::model.isInitialized)model.logout()};SystemClock.sleep(300);scenario.close();device.setOrientationNatural();device.unfreezeRotation()
            prefs.edit().apply{if(originalSpeed==null)remove("pointer-speed")else putFloat("pointer-speed",originalSpeed);if(originalEdge==null)remove("edge-y")else putFloat("edge-y",originalEdge);if(originalBars==null)remove("show-system-bars")else putBoolean("show-system-bars",originalBars);if(originalCorner==null)remove("corner")else putInt("corner",originalCorner);if(originalPolicy==null)remove("modifier-policy")else putString("modifier-policy",originalPolicy)}.commit()
            displayPrefs.edit().apply{if(originalDisplay==null)remove(displayKey)else putString(displayKey,originalDisplay)}.commit()
            servers.edit().putString("selected-profile",selectedId).commit()
        }
    }
}
