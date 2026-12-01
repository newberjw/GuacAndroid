package dev.guacandroid

import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Real stock VNC pixels. No screenshots, text or pixel buffers leave WebView memory. */
class CaretLabTest {
    private val instrument=InstrumentationRegistry.getInstrumentation()
    private val device=UiDevice.getInstance(instrument)
    private lateinit var controller:RemoteController
    private fun ui(action:()->Unit)=instrument.runOnMainSync(action)
    private fun waitFor(message:String,check:()->Boolean){val end=SystemClock.elapsedRealtime()+45000;while(SystemClock.elapsedRealtime()<end){if(runCatching(check).getOrDefault(false))return;SystemClock.sleep(120)};fail(message)}
    private fun js(code:String):JSONObject{val latch=CountDownLatch(1);val raw=AtomicReference<String>();ui{controller.web.evaluateJavascript(code){raw.set(it);latch.countDown()}};assertTrue(latch.await(10,TimeUnit.SECONDS));return JSONObject(JSONTokener(raw.get()).nextValue().toString())}
    private fun key(value:Int)=ui{controller.command(JSONObject().put("type","key").put("key",value))}
    private fun text(value:String)=ui{controller.command(JSONObject().put("type","text").put("text",value))}
    private fun measure(label:String):JSONObject {
        // Independent full-display temporal oracle: on an otherwise idle test application,
        // the ONLY changed pixels must form one small blinking rectangle. This oracle
        // never supplies coordinates to production detection or viewing geometry.
        js("""(()=>{const t=window.__typing;let previous=null,minX=Infinity,minY=Infinity,maxX=-1,maxY=-1,n=0;const c=document.createElement('canvas');window.__result=null;
            const timer=setInterval(()=>{const w=t.display.getWidth(),h=t.display.getHeight(),a=GuacCaret.capture(t.display,{x:0,y:0,w,h},c).data;
            if(previous)for(let i=0;i<a.length;i+=4)if(Math.abs(a[i]-previous[i])+Math.abs(a[i+1]-previous[i+1])+Math.abs(a[i+2]-previous[i+2])>100){const p=i/4,x=p%w,y=Math.floor(p/w);minX=Math.min(minX,x);maxX=Math.max(maxX,x);minY=Math.min(minY,y);maxY=Math.max(maxY,y);}previous=a;
            if(++n===12){clearInterval(timer);previous=null;c.width=c.height=0;const g=t.geometry,bw=maxX-minX+1,bh=maxY-minY+1,valid=bw>0&&bw<=28&&bh>0&&bh<=48;
            window.__result={oracle:valid,state:t.state,kind:t.detector.target?.kind||'none',scale:g.scale*dprSafe(),width:g.vw,height:g.vh,barWidth:Math.max(0,bw),barHeight:Math.max(0,bh),remoteWidth:g.w,remoteHeight:g.h,errorX:valid?Math.abs(g.x+(minX+maxX+1)/2*g.scale-g.vw/2):-1,errorY:valid?Math.abs(g.y+(minY+maxY+1)/2*g.scale-g.vh/2):-1};}
            },220);function dprSafe(){return devicePixelRatio;}return JSON.stringify({started:true});})()""")
        waitFor("Ephemeral caret measurement"){js("JSON.stringify({ready:!!window.__result})").optBoolean("ready")}
        return js("JSON.stringify(window.__result)").also{android.util.Log.i("CaretLab","$label $it")}
    }
    @Test fun realApplicationCaretAssessment() {
        val context=instrument.targetContext;check(context.packageName=="dev.guacandroid.releasecheck")
        val args=InstrumentationRegistry.getArguments();val application=args.getString("caretApp")?:return
        require(application in setOf("browser","editor","terminal","textarea"))
        device.setOrientationNatural();val scenario=ActivityScenario.launch(MainActivity::class.java);lateinit var model:AppModel
        val profile=ServerProfile("caret-stock-lab","Disposable caret lab","https://10.0.2.2:18786/guacamole/","labuser")
        val results=mutableListOf<String>()
        try{
            scenario.onActivity{model=it.model;model.logout();model.select(profile)}
            waitFor("Lab discovery"){model.gateState=="none"};ui{model.login(profile.username,File(context.getExternalFilesDir(null),"stock-account").readText().trim())}
            waitFor("Lab listing"){model.session!=null&&!model.busy};ui{model.open(model.folders.flatMap{it.connections}.single{it.name=="Lab VNC prompt"})}
            waitFor("VNC authentication"){device.hasObject(By.text("Remote sign-in"))};device.findObject(By.clazz("android.widget.EditText")).text=File(context.getExternalFilesDir(null),"stock-desktop").readText().trim();device.findObject(By.text("Continue")).click()
            waitFor("Rendered desktop"){model.live.controller?.sessionState=="connected"&&!device.hasObject(By.text("Remote sign-in"))};controller=model.live.controller!!
            ui{controller.configure(DesktopSettings(args.getString("automatic")=="true",1920,1080));controller.command("fit")}
            js("""(()=>{const original=GuacTyping.prototype.tick;GuacTyping.prototype.tick=function(){window.__typing=this;return original.call(this);};return JSON.stringify({ok:true});})()""")
            SystemClock.sleep(600)
            // Ordinary remote click at the known test application's field, only a search
            // seed. The oracle above independently measures the ACTUAL rendered caret.
            val x=args.getString("clickX")?.toInt()?:200;val y=args.getString("clickY")?.toInt()?:100
            js("""(()=>{const t=window.__typing,g=t.geometry,p=document.querySelector('.input-plane'),r=p.getBoundingClientRect();const x=g.x+$x*g.scale,y=g.y+$y*g.scale;for(const type of ['mousemove','mousedown','mouseup'])p.dispatchEvent(new MouseEvent(type,{bubbles:true,clientX:x,clientY:y,button:0,buttons:type==='mousedown'?1:0}));return JSON.stringify({ok:true});})()""")
            if(application=="browser"){ui{controller.command(JSONObject().put("type","keyDown").put("key",0xFFE3))};key(108);ui{controller.command(JSONObject().put("type","keyUp").put("key",0xFFE3))};key(0xFF53)}
            val mode=args.getString("viewMode")?:"fit";ui{controller.command(when(mode){"actual"->"one";"custom"->"fill";else->mode});if(mode=="custom")controller.command(JSONObject().put("type","zoom").put("factor",2));controller.command(JSONObject().put("type","typingExperimental").put("enabled",true));controller.keyboard()}
            SystemClock.sleep(4000);results+="opening "+measure("$application opening")
            text("caret sample ");SystemClock.sleep(700);results+="text "+measure("$application text")
            for(k in listOf(0xFF51,0xFF51,0xFF50,0xFF57,0xFF08))key(k)
            SystemClock.sleep(400);results+="navigation "+measure("$application navigation")
            if(application!="browser"){key(0xFF0D);text("second line ");results+="newline "+measure("$application newline")}
            text("readable local typing ".repeat(12));SystemClock.sleep(500);results+="long "+measure("$application long")
            ui{controller.command(JSONObject().put("type","pan").put("x",1).put("y",0))};SystemClock.sleep(300)
            assertEquals("paused",js("JSON.stringify({state:window.__typing.state})").getString("state"))
            ui{controller.keyboard()};SystemClock.sleep(3000);results+="resume "+measure("$application resume")
            ui{controller.hideKeyboard()};SystemClock.sleep(800);assertEquals("closed",js("JSON.stringify({state:window.__typing.state})").getString("state"))
            ui{model.live.disconnect()};waitFor("Authenticated Connections"){model.remote==null&&!model.remoteClosing};assertNotNull(model.session)
        }finally{
            // Sanitized numeric measurements only. Never save a rendered frame or text.
            File(context.getExternalFilesDir(null),"caret-results-$application.txt").writeText(results.joinToString("\n"))
            ui{model.logout()};scenario.close();device.unfreezeRotation()
        }
    }
}
