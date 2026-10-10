package dev.guacandroid

import android.content.Context
import android.graphics.Color
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Real WebView raster/audio tests with synthetic protocol data; no Guacamole compatibility claim. */
class RenderingAudioTest {
    private val instrument=InstrumentationRegistry.getInstrumentation()
    private val device=UiDevice.getInstance(instrument)
    private val context get()=instrument.targetContext
    private lateinit var scenario:ActivityScenario<MainActivity>
    private lateinit var model:AppModel
    private val output get()=File(context.getExternalFilesDir(null),"v052-rendering").apply{mkdirs()}
    private fun state()=URL("${TestEndpoint.base}fixture/state").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
    private fun waitFor(message:String,check:()->Boolean){val end=SystemClock.elapsedRealtime()+12000;while(SystemClock.elapsedRealtime()<end){if(runCatching(check).getOrDefault(false))return;SystemClock.sleep(100)};fail(message)}
    private fun js(code:String):JSONObject {
        val ref=AtomicReference<String>();val latch=CountDownLatch(1)
        scenario.onActivity{it.activeRemote!!.web.evaluateJavascript(code){s->ref.set(s);latch.countDown()}}
        assertTrue(latch.await(5,TimeUnit.SECONDS));return JSONObject(JSONTokener(ref.get()).nextValue().toString())
    }
    private fun metrics()=js("""(()=>{const s=document.getElementById('stage'),b=document.getElementById('screen').firstChild,c=b.querySelector('canvas');const r=b.getBoundingClientRect();return JSON.stringify({x:r.x,y:r.y,width:r.width,height:r.height,zoom:r.width/parseFloat(b.firstChild.style.width),dpr:devicePixelRatio,alpha:c.getContext('2d').getImageData(32,parseInt(b.firstChild.style.height)-24,1,1).data[3],audioState:Guacamole.AudioContextFactory.singleton?.state||'none'});})()""")
    private fun capture(label:String,expectedBlue:Boolean):JSONObject {
        SystemClock.sleep(500)
        val m=metrics();val origin=IntArray(2);scenario.onActivity{it.activeRemote!!.web.getLocationOnScreen(origin)}
        val ratio=m.getDouble("zoom")*m.getDouble("dpr")
        val x=origin[0]+((m.getDouble("x")+32*m.getDouble("zoom"))*m.getDouble("dpr")).toInt()
        val y=origin[1]+((m.getDouble("y")+m.getDouble("height"))*m.getDouble("dpr")-24*ratio).toInt()
        val bitmap=instrument.uiAutomation.takeScreenshot();val pixel=bitmap.getPixel(x.coerceIn(0,bitmap.width-1),y.coerceIn(0,bitmap.height-1))
        m.put("sampleX",x).put("sampleY",y).put("sampleRed",Color.red(pixel)).put("sampleBlue",Color.blue(pixel))
        File(output,"$label.json").writeText(m.toString(2));device.takeScreenshot(File(output,"$label.png"));bitmap.recycle()
        if(expectedBlue)assertTrue("Actual composited bottom-left taskbar missing: $m",Color.blue(pixel)>180&&Color.red(pixel)<110)
        return m
    }
    @Test fun tallCanvasPixelsAndStockAudioPlayer() {
        val prefs=context.getSharedPreferences("session-controls",Context.MODE_PRIVATE);val original=prefs.all.toMap()
        val servers=context.getSharedPreferences("servers",0);val selected=servers.getString("selected-profile",null)
        prefs.edit().putBoolean("show-system-bars",false).putBoolean("remote-audio",true).commit()
        device.setOrientationNatural();scenario=ActivityScenario.launch(MainActivity::class.java)
        try {
            scenario.onActivity{a->model=a.model;model.select(ServerProfile("v052-raster","Raster/audio test",TestEndpoint.base,"fixture-user"))}
            waitFor("Gateway discovery"){var ready=false;scenario.onActivity{ready=model.gateState=="none"};ready}
            scenario.onActivity{model.login("fixture-user","fixture-password")}
            waitFor("Fixture login"){var ready=false;scenario.onActivity{ready=model.session!=null&&!model.busy};ready}
            scenario.onActivity{model.open(RemoteConnection("fixture","1","Geometry desktop","rdp"))}
            waitFor("Raster not ready"){metrics().getDouble("height")>1&&state().getInt("active")==1}
            scenario.onActivity{it.activeRemote!!.configure(DesktopSettings(true,1280,720));it.activeRemote!!.command("fit")}
            SystemClock.sleep(1000)
            val good=capture("layout-zoom-full-raster",true)
            assertEquals(255,good.getInt("alpha"))
            // Compare the former transform-only strategy on the same live canvas, without
            // changing protocol state, remote dimensions, native insets or touch mapping.
            js("""(()=>{const b=document.getElementById('screen').firstChild,d=b.firstChild,z=parseFloat(b.style.zoom);b.dataset.savedZoom=z;b.style.zoom='1';d.style.transform='scale('+z+')';b.style.width=(parseFloat(d.style.width)*z)+'px';b.style.height=(parseFloat(d.style.height)*z)+'px';return JSON.stringify({ok:true});})()""")
            val legacy=capture("legacy-transform-comparison",false)
            File(output,"comparison.txt").writeText("DPR=${good.getDouble("dpr")}; layout-zoom bottom blue=${good.getInt("sampleBlue")}; legacy bottom blue=${legacy.getInt("sampleBlue")}. Legacy failure is not required on every GPU.\n")
            scenario.onActivity{it.activeRemote!!.command("fit");it.activeRemote!!.command("inspectDisplay")}
            capture("restored-layout-zoom",true)
            val formats=state().getJSONArray("audioFormats");assertEquals(setOf("audio/L8","audio/L16"),(0 until formats.length()).map{formats.getString(it)}.toSet())
            waitFor("AudioContext did not run"){metrics().getString("audioState")=="running"}
            val before=state().getInt("audioAcks")
            (URL("${TestEndpoint.base}fixture/tone").openConnection() as java.net.HttpURLConnection).apply{requestMethod="POST";connectTimeout=3000;readTimeout=3000}.inputStream.close()
            waitFor("Official audio player did not acknowledge PCM stream"){state().getInt("audioAcks")>before}
            scenario.onActivity{it.activeRemote!!.command(JSONObject().put("type","audio").put("enabled",false))}
            SystemClock.sleep(250)
            val muted=js("""JSON.stringify({gain:Guacamole.AudioContextFactory.singleton.destination.gain.value,state:Guacamole.AudioContextFactory.singleton.state})""")
            assertEquals(0.0,muted.getDouble("gain"),0.0);assertEquals("running",muted.getString("state"))
            scenario.onActivity{it.activeRemote!!.command(JSONObject().put("type","audio").put("enabled",true))}
            val enabled=js("""JSON.stringify({gain:Guacamole.AudioContextFactory.singleton.destination.gain.value})""");assertEquals(1.0,enabled.getDouble("gain"),0.0)
            scenario.onActivity{File(output,"diagnostics.txt").writeText(it.activeRemote!!.diagnostics());it.activeRemote!!.command("disconnect")}
            waitFor("Audio context/tunnel not closed"){metrics().getString("audioState")=="closed"&&state().getInt("active")==0}
            File(output,"audio-result.txt").writeText("PASS: advertised PCM formats, running AudioContext, official audio stream ACK, gain mute/unmute without queued clock suspension, context closed on disconnect. Speaker audibility and real RDP audio not asserted.\n")
        } finally {
            scenario.onActivity{if(::model.isInitialized&&model.session!=null)model.logout()};SystemClock.sleep(300);scenario.close();device.unfreezeRotation()
            prefs.edit().clear().apply{original.forEach{(k,v)->when(v){is String->putString(k,v);is Int->putInt(k,v);is Float->putFloat(k,v);is Boolean->putBoolean(k,v);is Long->putLong(k,v)}}}.commit()
            servers.edit().putString("selected-profile",selected).commit()
        }
    }
}

