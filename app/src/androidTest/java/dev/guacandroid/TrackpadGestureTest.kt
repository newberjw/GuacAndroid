package dev.guacandroid

import android.content.Context
import android.graphics.PointF
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Real Android multi-touch -> WebView -> unchanged Apache helper -> synthetic tunnel. */
class TrackpadGestureTest {
    private val instrument=InstrumentationRegistry.getInstrumentation()
    private val device=UiDevice.getInstance(instrument)
    private val context get()=instrument.targetContext
    private lateinit var scenario:ActivityScenario<MainActivity>
    private lateinit var model:AppModel
    private val output get()=File(context.getExternalFilesDir(null),"v053-trackpad").apply{mkdirs()}
    private fun state()=URL("${TestEndpoint.base}fixture/state").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
    private fun waitFor(message:String,check:()->Boolean){val end=SystemClock.elapsedRealtime()+12000;while(SystemClock.elapsedRealtime()<end){if(runCatching(check).getOrDefault(false))return;SystemClock.sleep(100)};fail(message)}
    private fun geometry():JSONObject {
        val ref=AtomicReference<String>();val latch=CountDownLatch(1)
        scenario.onActivity{it.activeRemote!!.web.evaluateJavascript("""(()=>{const s=document.getElementById('stage'),v=document.getElementById('viewport');return JSON.stringify({x:parseFloat(s.style.left),y:parseFloat(s.style.top),w:parseFloat(s.style.width),h:parseFloat(s.style.height),vw:v.clientWidth,vh:v.clientHeight,dpr:devicePixelRatio});})()"""){s->ref.set(s);latch.countDown()}}
        assertTrue(latch.await(5,TimeUnit.SECONDS));return JSONObject(JSONTokener(ref.get()).nextValue().toString())
    }
    private fun snapshot(label:String){
        val latch=CountDownLatch(1)
        scenario.onActivity{it.activeRemote!!.captureDiagnostics{report->File(output,"input-$label.txt").writeText(report);latch.countDown()}}
        assertTrue("Diagnostic snapshot stalled",latch.await(4,TimeUnit.SECONDS))
    }
    private fun cmd(type:String,field:String?=null,value:Any?=null){scenario.onActivity{it.activeRemote!!.command(JSONObject().put("type",type).apply{if(field!=null)put(field,value)})};SystemClock.sleep(150)}
    private fun masks(start:Int):List<Int>{val events=state().getJSONArray("mouse");return(start until events.length()).map{events.getJSONArray(it).getInt(2)}}
    private fun noPress(start:Int){assertTrue("Pinch leaked remote input: ${masks(start)}",masks(start).all{it==0})}
    private fun points(span:Float,y:Float=.5f,vertical:Boolean=false):List<PointF>{
        val origin=IntArray(2);var w=0;var h=0
        scenario.onActivity{it.activeRemote!!.web.apply{getLocationOnScreen(origin);w=width;h=height}}
        val center=PointF(origin[0]+w*.5f,origin[1]+h*y)
        return if(vertical)listOf(PointF(center.x,center.y-w*span/2),PointF(center.x,center.y+w*span/2))
        else listOf(PointF(center.x-w*span/2,center.y),PointF(center.x+w*span/2,center.y))
    }
    private fun gesture(start:List<PointF>,end:List<PointF>,steps:Int=20,trailing:Boolean=false){
        val down=SystemClock.uptimeMillis()
        fun send(action:Int,points:List<PointF>){
            val properties=Array(points.size){i->MotionEvent.PointerProperties().apply{id=i;toolType=MotionEvent.TOOL_TYPE_FINGER}}
            val coords=Array(points.size){i->MotionEvent.PointerCoords().apply{x=points[i].x;y=points[i].y;pressure=1f;size=.05f}}
            val event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,points.size,properties,coords,0,0,1f,1f,0,0,InputDevice.SOURCE_TOUCHSCREEN,0)
            assertTrue(instrument.uiAutomation.injectInputEvent(event,true));event.recycle();SystemClock.sleep(12)
        }
        send(MotionEvent.ACTION_DOWN,listOf(start[0]));send(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),start)
        for(i in 1..steps){val t=i.toFloat()/steps;send(MotionEvent.ACTION_MOVE,start.indices.map{j->PointF(start[j].x+(end[j].x-start[j].x)*t,start[j].y+(end[j].y-start[j].y)*t)})}
        send(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),end)
        if(trailing)send(MotionEvent.ACTION_MOVE,listOf(PointF(end[0].x+20,end[0].y+80)))
        send(MotionEvent.ACTION_UP,listOf(end[0]));SystemClock.sleep(400)
    }
    @Test fun trackpadPinchScrollAndRightClickRemainSeparate(){
        (URL("${TestEndpoint.base}fixture/reset").openConnection() as java.net.HttpURLConnection).apply{requestMethod="POST";connectTimeout=3000;readTimeout=3000}.inputStream.close()
        val prefs=context.getSharedPreferences("session-controls",Context.MODE_PRIVATE);val original=prefs.all.toMap()
        val servers=context.getSharedPreferences("servers",0);val selected=servers.getString("selected-profile",null)
        prefs.edit().putBoolean("show-system-bars",false).putFloat("pointer-speed",1f).commit()
        device.setOrientationNatural();scenario=ActivityScenario.launch(MainActivity::class.java)
        try {
            scenario.onActivity{a->model=a.model;model.select(ServerProfile("v053-gestures","Gesture test fixture",TestEndpoint.base,"fixture-user"))}
            waitFor("Gateway discovery"){var ready=false;scenario.onActivity{ready=model.gateState=="none"};ready}
            scenario.onActivity{model.login("fixture-user","fixture-password")}
            waitFor("Fixture login"){var ready=false;scenario.onActivity{ready=model.session!=null&&!model.busy};ready}
            scenario.onActivity{model.open(RemoteConnection("fixture","1","Geometry desktop","rdp"))}
            waitFor("Renderer not ready"){geometry().getDouble("w")>1&&state().getInt("active")==1}
            if(device.wait(Until.hasObject(By.text("Got it")),1000))device.findObject(By.text("Got it")).click()
            scenario.onActivity{it.activeRemote!!.configure(DesktopSettings(false,1920,1080))}
            SystemClock.sleep(1000);cmd("fit");cmd("mode","mode","trackpad")
            val opens=state().getInt("opens");val resizes=state().getJSONArray("resizes").length()
            val results=mutableListOf<String>()
            for(landscape in listOf(false,true)){
                if(landscape){device.setOrientationLeft();SystemClock.sleep(1000);cmd("fit")}
                val label=if(landscape)"landscape"else"portrait"
                snapshot("$label-before");var initial=geometry();var count=state().getJSONArray("mouse").length()
                gesture(points(.24f),points(.64f),trailing=true)
                snapshot("$label-after");val enlarged=geometry();assertTrue("Trackpad pinch did not enlarge $label",enlarged.getDouble("w")>initial.getDouble("w")*2);noPress(count)
                if(InstrumentationRegistry.getArguments().getString("screenshots")!="false")device.takeScreenshot(File(output,"$label-pinch-in.png"))
                count=state().getJSONArray("mouse").length();gesture(points(.64f),points(.30f))
                assertTrue("Trackpad pinch did not shrink $label",geometry().getDouble("w")<enlarged.getDouble("w")*.6);noPress(count)
                initial=geometry();count=state().getJSONArray("mouse").length()
                gesture(points(.3f,.35f),points(.32f,.7f))
                assertEquals("Scrolling changed zoom",initial.getDouble("w"),geometry().getDouble("w"),.1)
                assertTrue("Two-finger scroll down missing",masks(count).contains(16));assertTrue(masks(count).all{it==0||it==16})
                count=state().getJSONArray("mouse").length();gesture(points(.3f,.7f),points(.32f,.35f))
                assertTrue("Two-finger scroll up missing",masks(count).contains(8));assertTrue(masks(count).all{it==0||it==8})
                count=state().getJSONArray("mouse").length();gesture(points(.3f),points(.3f),1)
                assertEquals("Two-finger right-click count",1,masks(count).count{it==4});assertEquals(0,masks(count).last())
                assertEquals("Right-click changed zoom",initial.getDouble("w"),geometry().getDouble("w"),.1)
                cmd("click","right",true);waitFor("Toolbar right-click regressed"){masks(count).count{it==4}==2}
                cmd("drag");count=state().getJSONArray("mouse").length()
                gesture(points(.12f,vertical=true),points(.28f,vertical=true),6,trailing=true);noPress(count)
                // Verify the direct helper still targets the right remote pixel after pinch.
                cmd("mode","mode","direct");val g=geometry();val scale=g.getDouble("w")/1920.0
                val center=points(0f)[0];count=state().getJSONArray("mouse").length();device.click(center.x.toInt(),center.y.toInt());SystemClock.sleep(450)
                val moves=state().getJSONArray("mouse");val press=(count until moves.length()).map{moves.getJSONArray(it)}.firstOrNull{it.getInt(2)==1}
                assertNotNull("Direct click after pinch missing",press)
                assertEquals((g.getDouble("vw")/2-g.getDouble("x"))/scale,press!!.getDouble(0),5.0)
                assertEquals((g.getDouble("vh")/2-g.getDouble("y"))/scale,press.getDouble(1),5.0)
                cmd("mode","mode","trackpad");count=state().getJSONArray("mouse").length()
                device.swipe(center.x.toInt(),center.y.toInt(),center.x.toInt()+80,center.y.toInt(),15);SystemClock.sleep(350)
                assertTrue("Trackpad pointer did not resume",state().getJSONArray("mouse").length()>count)
                results+="PASS $label: pinch in/out, trailing finger suppressed, vertical pinch releases drag, two-finger scroll up/down, two-finger tap/toolbar right-click, pointer resumes, inverse coordinates after zoom."
            }
            // Sensitivity uses the same native command path as the slider; direct touch shares the wheel accumulator.
            device.setOrientationNatural();SystemClock.sleep(800);cmd("mode","mode","trackpad")
            val wheelCounts=mutableListOf<Int>()
            for(speed in listOf(.25,1.0,3.0)){
                cmd("scrollSpeed","value",speed)
                val count=state().getJSONArray("mouse").length()
                gesture(points(.3f,.32f),points(.3f,.70f),50)
                val events=masks(count);wheelCounts+=events.count{it==16}
                assertTrue("Scroll generated a click",events.all{it==0||it==16})
            }
            assertTrue("Minimum/default/maximum sensitivity did not change actual wheel output: $wheelCounts",wheelCounts[0]<wheelCounts[1]&&wheelCounts[1]<wheelCounts[2])
            cmd("mode","mode","direct");cmd("scrollSpeed","value",1.0)
            val directStart=state().getJSONArray("mouse").length()
            gesture(points(.3f,.3f),points(.3f,.7f),40)
            assertTrue(masks(directStart).contains(16));assertTrue("Direct scroll leaked a click",masks(directStart).all{it==0||it==16})
            cmd("mode","mode","trackpad")
            device.findObject(By.desc("Session controls")).click();SystemClock.sleep(300)
            val pointerSlider=device.findObject(By.desc("Pointer speed"));val scrollSlider=device.findObject(By.desc("Scroll speed"))
            assertNotNull(scrollSlider);assertTrue(scrollSlider.visibleBounds.top>=pointerSlider.visibleBounds.bottom)
            val box=scrollSlider.visibleBounds;device.click(box.right-12,box.centerY());SystemClock.sleep(500)
            assertTrue("Slider not persisted",prefs.getFloat("scroll-speed",0f)>2.5f)
            assertEquals("Scroll setting altered cursor speed",1f,prefs.getFloat("pointer-speed",0f))
            if(InstrumentationRegistry.getArguments().getString("screenshots")!="false")device.takeScreenshot(File(output,"scroll-speed-controls.png"))
            results+="PASS wheel sensitivity min/default/max=$wheelCounts; direct scrolling has no clicks; independent persistent slider directly below Pointer speed."
            device.findObject(By.text("Close")).click()
            assertEquals("Local gestures resized remote desktop",resizes,state().getJSONArray("resizes").length())
            assertEquals("Local gestures opened another tunnel",opens,state().getInt("opens"));assertEquals(1,state().getInt("active"))
            results+="PASS: one tunnel stayed active; no remote resolution requests from local gestures. Synthetic protocol fixture; physical-touch feel and a real Guacamole session not asserted."
            File(output,"results.txt").writeText(results.joinToString("\n"));scenario.onActivity{File(output,"diagnostics.txt").writeText(it.activeRemote!!.diagnostics())}
        } catch(failure:Throwable) {
            runCatching{snapshot("failure");val s=state();File(output,"fixture-failure.txt").writeText(listOf("opens","active","syncSent","syncAcks").joinToString{ "$it=${s.optInt(it)}" })}
            throw failure
        } finally {
            scenario.onActivity{if(::model.isInitialized&&model.session!=null)model.logout()};SystemClock.sleep(300);scenario.close();device.setOrientationNatural();device.unfreezeRotation()
            prefs.edit().clear().apply{original.forEach{(k,v)->when(v){is String->putString(k,v);is Int->putInt(k,v);is Float->putFloat(k,v);is Boolean->putBoolean(k,v);is Long->putLong(k,v)}}}.commit()
            servers.edit().putString("selected-profile",selected).commit()
        }
    }
}
