package dev.guacandroid

import android.content.Context
import android.os.SystemClock
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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

/** Recording 41093 sequence through the production Activity/ViewModel, synthetic desktop only. */
class RecordingRegressionTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val device=UiDevice.getInstance(instrumentation)
    private val context get()=instrumentation.targetContext
    private lateinit var scenario:ActivityScenario<MainActivity>
    private lateinit var model:AppModel
    private val folder get()=File(context.getExternalFilesDir(null),"v051-validation").apply{mkdirs()}
    private fun freshUi(){if(android.os.Build.VERSION.SDK_INT>=33)instrumentation.uiAutomation.clearCache()}
    private fun waitFor(message:String,condition:()->Boolean) {
        val end=SystemClock.elapsedRealtime()+15000
        while(SystemClock.elapsedRealtime()<end){freshUi();if(condition())return;SystemClock.sleep(120)}
        device.takeScreenshot(File(folder,"failure.png"));fail(message)
    }
    private fun state()=URL("${TestEndpoint.base}fixture/state").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
    private fun tap(text:String){waitFor("Missing $text"){device.hasObject(By.text(text))};device.waitForIdle(800);device.findObject(By.text(text)).click();device.waitForIdle(800);SystemClock.sleep(200)}
    private fun menu(tab:String){waitFor("Menu missing"){device.hasObject(By.desc("Session controls"))};device.findObject(By.desc("Session controls")).click();tap(tab)}
    private fun toggle(desc:String){
        val label=By.text(if(desc=="Show Android system bars")"Show System Bars" else "Auto-resize")
        var target:UiObject2?=null
        for(i in 0..8){
            device.waitForIdle(600)
            // Android's accessibility cache can retain pre-scroll Compose nodes after rotation.
            // The test must inspect the current layout, not click stale offscreen bounds.
            freshUi()
            val text=device.findObject(label)
            val candidate=text?.let{t->device.findObjects(By.checkable(true)).minByOrNull{kotlin.math.abs(it.visibleBounds.centerY()-t.visibleBounds.centerY())}}
            val density=context.resources.displayMetrics.density
            if(candidate!=null&&candidate.visibleBounds.height()>24*density&&kotlin.math.abs(candidate.visibleBounds.centerY()-text!!.visibleBounds.centerY())<64*density){target=candidate;break}
            val scroll=device.findObject(By.scrollable(true))?.visibleBounds
            assertNotNull("Controls scroll region missing",scroll)
            device.swipe(scroll!!.centerX(),scroll.top+(scroll.height()*.85).toInt(),scroll.centerX(),scroll.top+(scroll.height()*.2).toInt(),24);SystemClock.sleep(250)
        }
        if(target==null){device.takeScreenshot(File(folder,"missing-switch.png"));device.dumpWindowHierarchy(File(folder,"missing-switch.xml"))}
        assertNotNull("Missing switch $desc",target)
        val checked=target!!.isChecked;target.click();SystemClock.sleep(600)
        if(desc=="Show Android system bars")assertEquals("System bar toggle did not change preference",!checked,context.getSharedPreferences("session-controls",0).getBoolean("show-system-bars",false))
    }
    private fun checkModel(test:()->Boolean):Boolean{var result=false;scenario.onActivity{result=test()};return result}
    private fun connected(){waitFor("Not connected"){state().getInt("active")==1&&runCatching{geometry().getDouble("w")>0}.getOrDefault(false)};SystemClock.sleep(500)}
    private fun js(code:String):JSONObject{
        val value=AtomicReference<String>();val done=CountDownLatch(1)
        scenario.onActivity{it.activeRemote!!.web.evaluateJavascript(code){v->value.set(v);done.countDown()}}
        assertTrue(done.await(5,TimeUnit.SECONDS));return JSONObject(JSONTokener(value.get()).nextValue().toString())
    }
    private fun geometry()=js("""(()=>{const v=document.getElementById('viewport'),s=document.getElementById('stage'),d=document.getElementById('screen').firstChild;const rect=e=>{const r=e.getBoundingClientRect();return {x:r.x,y:r.y,w:r.width,h:r.height};};return JSON.stringify({x:parseFloat(s.style.left),y:parseFloat(s.style.top),w:parseFloat(s.style.width),h:parseFloat(s.style.height),vw:v.clientWidth,vh:v.clientHeight,dpr:devicePixelRatio,viewport:rect(v),stage:rect(s),display:rect(d),innerHeight,visualHeight:visualViewport.height,scrollX,scrollY});})()""")
    private fun native():JSONObject {
        val j=JSONObject()
        scenario.onActivity{a->
            val web=a.activeRemote!!.web;val frame=a.activeRemote!!.view;val root=a.window.decorView
            val p=IntArray(2);web.getLocationInWindow(p)
            val ins=ViewCompat.getRootWindowInsets(root)!!
            val bars=ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime=ins.getInsets(WindowInsetsCompat.Type.ime())
            j.put("rootWidth",root.width).put("rootHeight",root.height).put("webWidth",web.width).put("webHeight",web.height)
                .put("webX",p[0]).put("webY",p[1]).put("frameWidth",frame.width).put("frameHeight",frame.height)
                .put("safeLeft",bars.left).put("safeTop",bars.top).put("safeRight",bars.right).put("safeBottom",bars.bottom)
                .put("imeBottom",ime.bottom).put("imeVisible",ins.isVisible(WindowInsetsCompat.Type.ime()))
                .put("webScrollX",web.scrollX).put("webScrollY",web.scrollY)
        };return j
    }
    private fun record(name:String){
        val g=geometry();val n=native()
        File(folder,"recording-measurements.jsonl").appendText(JSONObject().put("case",name).put("native",n).put("css",g).toString()+"\n")
        device.takeScreenshot(File(folder,"$name.png"))
    }
    private fun surface(showBars:Boolean=false){waitFor("Native/CSS viewport has unexplained reserved area"){
        val n=native();val g=geometry();val top=if(showBars)n.getInt("safeTop")else 0;val bottom=if(showBars)n.getInt("safeBottom")else 0
        val left=if(showBars)n.getInt("safeLeft")else 0;val right=if(showBars)n.getInt("safeRight")else 0
        n.getInt("webX")==left&&n.getInt("webWidth")==n.getInt("rootWidth")-left-right&&n.getInt("webY")==top&&n.getInt("webHeight")==n.getInt("rootHeight")-top-bottom&&
            kotlin.math.abs(g.getDouble("vh")*g.getDouble("dpr")-n.getInt("webHeight"))<=g.getDouble("dpr")&&
            g.getJSONObject("viewport").getDouble("y")==0.0&&g.getInt("scrollY")==0&&n.getInt("webScrollY")==0
    }}
    private fun mode(name:String,showBars:Boolean=false){
        menu("Display");tap(name);tap("Close");SystemClock.sleep(350);surface(showBars)
        val g=geometry()
        when(name){
            "Fit Screen"->{assertTrue(g.getDouble("w")<=g.getDouble("vw")+1);assertTrue(g.getDouble("h")<=g.getDouble("vh")+1);assertEquals((g.getDouble("vh")-g.getDouble("h"))/2,g.getDouble("y"),1.0)}
            "Fill Height"->{assertEquals(g.getDouble("vh"),g.getDouble("h"),1.0);assertEquals(0.0,g.getDouble("y"),1.0)}
        }
    }
    private fun configure(w:Int,h:Int){scenario.onActivity{it.activeRemote!!.configure(DesktopSettings(false,w,h))};waitFor("Resolution not applied"){val s=state().getJSONArray("resizes");s.length()>0&&s.getJSONArray(s.length()-1).getInt(0)==w&&s.getJSONArray(s.length()-1).getInt(1)==h};SystemClock.sleep(400)}
    private fun corners(w:Int,h:Int) {
        for((rx,ry) in listOf(32 to 32,w-33 to 32,32 to h-33,w-33 to h-33)) {
            scenario.onActivity{a->
                a.activeRemote!!.command(JSONObject().put("type","pan").put("x",if(rx<w/2)-100000 else 100000).put("y",if(ry<h/2)-100000 else 100000))
                a.activeRemote!!.command(JSONObject().put("type","mode").put("mode","direct"))
            };SystemClock.sleep(160)
            val g=geometry();val n=native();val scale=g.getDouble("w")/w;val dpr=g.getDouble("dpr")
            val x=((g.getDouble("x")+rx*scale)*dpr).toInt()+n.getInt("webX")
            val y=((g.getDouble("y")+ry*scale)*dpr).toInt()+n.getInt("webY")
            assertTrue("Corner offscreen ($x,$y)",x in 0 until device.displayWidth&&y in 0 until device.displayHeight)
            val count=state().getJSONArray("mouse").length();device.click(x,y)
            waitFor("Corner click missing") {val m=state().getJSONArray("mouse");(count until m.length()).any{m.getJSONArray(it).getInt(2)==1}}
            val m=state().getJSONArray("mouse");val hit=(count until m.length()).map{m.getJSONArray(it)}.first{it.getInt(2)==1}
            assertEquals(rx.toDouble(),hit.getDouble(0),4.0);assertEquals(ry.toDouble(),hit.getDouble(1),4.0)
        }
    }
    private fun disconnect(){menu("Session");tap("Disconnect");tap("Disconnect");waitFor("Did not return to computer list"){device.hasObject(By.text("Geometry desktop"))&&state().getInt("active")==0}}

    @Test fun recordedSequenceUsesProductionActivityAndRetainsAccount() {
        folder.listFiles()?.filter{it.isFile}?.forEach{it.delete()}
        (URL("${TestEndpoint.base}fixture/reset").openConnection() as java.net.HttpURLConnection).apply {
            requestMethod="POST";connectTimeout=3000;readTimeout=3000
        }.inputStream.use{it.readBytes()}
        val prefs=context.getSharedPreferences("session-controls",Context.MODE_PRIVATE);val original=prefs.all.toMap()
        val servers=context.getSharedPreferences("servers",Context.MODE_PRIVATE);val selectedId=servers.getString("selected-profile",null)
        val displays=context.getSharedPreferences("desktop-display",Context.MODE_PRIVATE);val originalDisplays=displays.all.toMap()
        val displayKey=org.json.JSONArray().put(TestEndpoint.base).put("fixture").put("c").put("1").toString()
        displays.edit().putString(displayKey,DesktopSettings(false,2560,1440).json().toString()).commit()
        prefs.edit().putBoolean("show-system-bars",false).commit()
        device.setOrientationNatural();scenario=ActivityScenario.launch(MainActivity::class.java)
        try {
            scenario.onActivity{a->model=a.model;model.select(ServerProfile("v051-fixture","Recording regression",TestEndpoint.base,"fixture-user"))}
            waitFor("Gateway discovery"){checkModel{model.gateState=="none"}}
            scenario.onActivity{model.login("fixture-user","fixture-password")}
            tap("Geometry desktop");connected();val initial=state();val auth=arrayOfNulls<LoginSession>(1)
            scenario.onActivity{auth[0]=model.session}
            configure(2560,1440);mode("Fit Screen");record("01-initial-1440p")
            menu("Display");toggle("Auto-resize remote desktop");tap("Close");SystemClock.sleep(900);surface();record("02-auto-portrait")
            menu("Display");tap("Choose Resolution");tap("1920 × 1080");tap("Apply");tap("Close");SystemClock.sleep(700)
            waitFor("Floating menu absent after resolution dialog"){device.hasObject(By.desc("Session controls"))}
            val menuButton=device.findObject(By.desc("Session controls")).visibleBounds
            device.swipe(menuButton.centerX(),menuButton.centerY(),device.displayWidth-120,device.displayHeight/2,25)
            val fixedRequests=state().getJSONArray("resizes").length()
            for(name in listOf("Fit Screen","Fill Height","Actual Size")){
                mode(name);record("03-"+name.replace(' ','-'));corners(1920,1080)
            }
            assertEquals("Local view changed remote resolution",fixedRequests,state().getJSONArray("resizes").length())
            menu("Display");tap("Zoom +");tap("Close");val before=geometry()
            menu("Session");tap("Close");val after=geometry();assertEquals(before.getDouble("w"),after.getDouble("w"),.01);assertEquals(before.getDouble("y"),after.getDouble("y"),.01)
            mode("Fill Height");corners(1920,1080)
            menu("Display");toggle("Auto-resize remote desktop");tap("Close");SystemClock.sleep(900);surface()
            assertEquals("Old safety overscroll left a bottom strip after auto-resize",0.0,geometry().getDouble("y"),1.0)
            record("04-auto-again");mode("Fit Screen")
            menu("Display");toggle("Show Android system bars");tap("Close");SystemClock.sleep(600);surface(true);record("05-visible-bars")
            menu("Display");toggle("Show Android system bars");tap("Close");surface();record("06-closed-controls")
            menu("Keys");tap("Show Keyboard");waitFor("IME did not resize viewport"){val n=native();n.getBoolean("imeVisible")&&n.getInt("webHeight")==n.getInt("rootHeight")-n.getInt("imeBottom")};SystemClock.sleep(650);record("06-keyboard")
            device.pressBack();SystemClock.sleep(600);surface()
            if(BuildConfig.DEBUG) {
            menu("Session");tap("Show Viewport Diagnostics");SystemClock.sleep(650);record("06-diagnostics")
            scenario.onActivity{File(folder,"viewport-diagnostics.txt").writeText(it.activeRemote!!.diagnostics()+"\n"+model.navigationDiagnostics())}
            // The diagnostic text refreshes twice a second; tap its known safe overlay region
            // instead of retaining an accessibility node across a text replacement.
            val diagnosticPresses=state().getJSONArray("mouse").length()
            device.click(device.displayWidth/2,native().getInt("safeTop")+(48*context.resources.displayMetrics.density).toInt())
            SystemClock.sleep(250)
            val diagnosticMouse=state().getJSONArray("mouse")
            for(i in diagnosticPresses until diagnosticMouse.length())assertEquals("Diagnostic overlay passed a click through",0,diagnosticMouse.getJSONArray(i).getInt(2))
            } else {
                menu("Session");assertFalse(device.hasObject(By.text("Show Viewport Diagnostics")));tap("Close")
                scenario.onActivity{File(folder,"viewport-diagnostics.txt").writeText(it.activeRemote!!.diagnostics()+"\n"+model.navigationDiagnostics())}
            }
            device.setOrientationLeft();SystemClock.sleep(800);surface();record("07-landscape")
            menu("Display");toggle("Show Android system bars");tap("Close");surface(true);record("07-landscape-visible-bars")
            menu("Display");toggle("Show Android system bars");tap("Close");surface()
            device.setOrientationNatural();SystemClock.sleep(800);surface()
            val b=device.findObject(By.desc("Session controls")).visibleBounds;device.swipe(b.centerX(),b.centerY(),120,device.displayHeight/2,25);SystemClock.sleep(300);surface()
            menu("Session");tap("Disconnect");tap("Cancel");tap("Close")
            assertTrue(checkModel{model.session===auth[0]});assertEquals(initial.getInt("logouts"),state().getInt("logouts"))
            disconnect();assertTrue(checkModel{model.session===auth[0]&&model.selected?.id=="v051-fixture"});device.takeScreenshot(File(folder,"08-after-disconnect.png"))
            // Configuration recreation must retain the real Activity-owned account model.
            scenario.recreate();waitFor("Recreation lost Connections"){device.hasObject(By.text("Second desktop"))}
            scenario.onActivity{assertSame(model,it.model)}
            scenario.close();SystemClock.sleep(600);scenario=ActivityScenario.launch(MainActivity::class.java)
            waitFor("Activity replacement lost the authenticated computer list"){device.hasObject(By.text("Second desktop"))}
            tap("Second desktop");connected();assertEquals("second",state().getJSONObject("lastConnection").getString("source"))
            assertEquals(initial.getInt("logins"),state().getInt("logins"))
            menu("Session");tap("Reconnect");connected();assertEquals(1,state().getInt("maxActive"))
            scenario.close();SystemClock.sleep(600);scenario=ActivityScenario.launch(MainActivity::class.java)
            waitFor("Destroying the desktop window lost the account or opened a duplicate tunnel"){device.hasObject(By.text("Second desktop"))&&state().getInt("active")==0}
            assertTrue(checkModel{model.session===auth[0]});assertEquals(initial.getInt("logins"),state().getInt("logins"))
            tap("Log out");waitFor("Explicit logout did not revoke token"){state().getInt("logouts")==initial.getInt("logouts")+1}
            assertTrue(checkModel{model.session==null&&model.selected==null})
        } catch(e:Throwable) {
            runCatching{record("failure-state")};device.dumpWindowHierarchy(File(folder,"failure-state.xml"));throw e
        } finally {
            scenario.onActivity{if(::model.isInitialized&&model.session!=null)model.logout()};SystemClock.sleep(350);scenario.close()
            device.setOrientationNatural();device.unfreezeRotation()
            prefs.edit().clear().apply{original.forEach{(k,v)->when(v){is String->putString(k,v);is Int->putInt(k,v);is Float->putFloat(k,v);is Boolean->putBoolean(k,v);is Long->putLong(k,v)}}}.commit()
            displays.edit().clear().apply{originalDisplays.forEach{(k,v)->if(v is String)putString(k,v)}}.commit()
            servers.edit().putString("selected-profile",selectedId).commit()
        }
    }
}
