package dev.guacandroid

import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Synthetic moving pixels in real Android/WebView. Never supplies detector coordinates. */
class CaretTypingTest {
    private val instrument=InstrumentationRegistry.getInstrumentation()
    private val device=UiDevice.getInstance(instrument)
    private lateinit var controller:RemoteController
    private fun ui(action:()->Unit)=instrument.runOnMainSync(action)
    private fun waitFor(message:String,check:()->Boolean){val end=SystemClock.elapsedRealtime()+20000;while(SystemClock.elapsedRealtime()<end){if(runCatching(check).getOrDefault(false))return;SystemClock.sleep(100)};fail(message)}
    private fun js(code:String):JSONObject{val latch=CountDownLatch(1);val raw=AtomicReference<String>();ui{controller.web.evaluateJavascript(code){raw.set(it);latch.countDown()}};assertTrue(latch.await(5,TimeUnit.SECONDS));return JSONObject(JSONTokener(raw.get()).nextValue().toString())}
    private fun metrics()=js("""(()=>{const t=window.__typing,g=t.geometry,p=window.__image;return JSON.stringify({state:t.state,scale:g.scale,mode:g.mode,x:g.x,y:g.y,ex:Math.abs(g.x+(p.x+1)*g.scale-g.vw/2),ey:Math.abs(g.y+(p.y+9)*g.scale-g.vh/2)});})()""")
    private fun centered(){waitFor("Actual rendered moving caret must be centered"){val j=metrics();j.getString("state")=="tracking"&&j.getDouble("ex")<1&&j.getDouble("ey")<1}}
    @Test fun movingPixelsZoomCenterRestoreAndManualInterruption() {
        check(instrument.targetContext.packageName=="dev.guacandroid.releasecheck");device.setOrientationNatural()
        val scene=ActivityScenario.launch(MainActivity::class.java);lateinit var model:AppModel
        try{
            scene.onActivity{model=it.model;model.select(ServerProfile("caret-fixture","Caret fixture",TestEndpoint.base,"fixture-user"))}
            waitFor("Discovery"){model.gateState=="none"};ui{model.login("fixture-user","fixture-password")};waitFor("Login"){model.session!=null&&!model.busy};ui{model.open(RemoteConnection("fixture","1","Geometry desktop","rdp"))}
            waitFor("Display"){model.live.controller?.sessionState=="connected"};controller=model.live.controller!!
            ui{controller.configure(DesktopSettings(false,1920,1080))};SystemClock.sleep(700)
            js("""(()=>{const original=GuacTyping.prototype.tick;GuacTyping.prototype.tick=function(){window.__typing=this;return original.call(this);};
                window.__cost={capture:[],detect:[]};const capture=GuacCaret.capture,sample=GuacCaret.prototype.sample;
                GuacCaret.capture=function(){const start=performance.now();try{return capture.apply(this,arguments);}finally{const a=window.__cost.capture;if(a.length<512)a.push(performance.now()-start);}};
                GuacCaret.prototype.sample=function(){const start=performance.now();try{return sample.apply(this,arguments);}finally{const a=window.__cost.detect;if(a.length<512)a.push(performance.now()-start);}};
                return JSON.stringify({ok:true});})()""")
            SystemClock.sleep(200)
            // Only the independent renderer sees these known image coordinates.
            js("""(()=>{window.__image={x:80,y:60,on:false};window.__draw=()=>{const t=window.__typing,c=t.display.getDefaultLayer().getCanvas(),x=c.getContext('2d'),p=window.__image;x.fillStyle='white';x.fillRect(0,0,c.width,c.height);if(p.on){x.fillStyle='black';x.fillRect(p.x,p.y,2,18);}t.frame();};window.__blink=setInterval(()=>{window.__image.on=!window.__image.on;window.__draw();},350);return JSON.stringify({ok:true});})()""")
            for((i,mode) in listOf("fit","fill","one","custom").withIndex()){
                ui{controller.command(if(mode=="custom")"fill" else mode);if(mode=="custom")controller.command(JSONObject().put("type","zoom").put("factor",4))}
                val before=metrics().getDouble("scale")
                val x=if(i%2==0)2 else 1916;val y=if(i<2)2 else 1060
                js("""(()=>{window.__image.x=$x;window.__image.y=$y;window.__draw();const t=window.__typing,g=t.geometry;window.command({type:'fit'});const p=document.querySelector('.input-plane');for(const type of ['mousemove','mousedown','mouseup'])p.dispatchEvent(new MouseEvent(type,{bubbles:true,clientX:g.x+($x+1)*g.scale,clientY:g.y+($y+9)*g.scale,button:0,buttons:type==='mousedown'?1:0}));return JSON.stringify({ok:true});})()""")
                ui{controller.command(if(mode=="custom")"fill" else mode);if(mode=="custom")controller.command(JSONObject().put("type","zoom").put("factor",4));controller.command(JSONObject().put("type","typingExperimental").put("enabled",true));controller.keyboard()}
                centered();assertTrue(metrics().getDouble("scale")>=before-.001)
                // Position changes are pixel stimuli, not guessed from sent character count.
                js("""(()=>{window.__image.x+=${if(x<100)70 else -70};window.__image.y+=${if(y<100)40 else -40};window.__draw();return JSON.stringify({ok:true});})()""");centered()
                ui{controller.command(JSONObject().put("type","text").put("text","composition test"));controller.command(JSONObject().put("type","key").put("key",0xFF51))};centered()
                ui{controller.hideKeyboard()};waitFor("Keyboard close restores prior mode"){metrics().getString("state")=="closed"};assertEquals(if(mode=="one")"actual" else mode,metrics().getString("mode"))
            }
            ui{controller.keyboard()};centered();device.setOrientationLeft();SystemClock.sleep(700);device.setOrientationNatural();SystemClock.sleep(700)
            ui{controller.keyboard()};centered()
            ui{controller.command(JSONObject().put("type","pan").put("x",1).put("y",0))};waitFor("Manual interruption"){metrics().getString("state")=="paused"};val manual=metrics()
            js("""(()=>{window.__image.x-=30;window.__draw();return JSON.stringify({ok:true});})()""");SystemClock.sleep(600);assertEquals(manual.getDouble("x"),metrics().getDouble("x"),.01)
            ui{controller.keyboard()};centered()
            js("""(()=>{clearInterval(window.__blink);window.__image.on=false;window.__draw();return JSON.stringify({ok:true});})()""");waitFor("No caret must lose tracking"){metrics().getString("state")!="tracking"}
            ui{controller.hideKeyboard()};waitFor("Closed"){metrics().getString("state")=="closed"}
            val costs=js("""JSON.stringify(Object.fromEntries(Object.entries(window.__cost).map(([name,values])=>{const a=values.slice().sort((x,y)=>x-y);return [name,{samples:a.length,medianMs:a[Math.floor(a.length*.5)]||0,p95Ms:a[Math.floor(a.length*.95)]||0,maxMs:a.at(-1)||0,totalMs:a.reduce((s,v)=>s+v,0)}]})))""")
            instrument.sendStatus(0,android.os.Bundle().apply{putString("syntheticCaretTiming",costs.toString())})
            ui{model.live.disconnect()};waitFor("Connections"){model.remote==null&&!model.remoteClosing};assertNotNull(model.session)
        }finally{ui{model.logout()};scene.close();device.unfreezeRotation()}
    }
}
