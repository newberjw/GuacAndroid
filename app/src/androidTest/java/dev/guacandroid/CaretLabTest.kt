package dev.guacandroid

import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.net.URL

/** Real stock VNC pixels. No screenshots, text or pixel buffers leave WebView memory. */
class CaretLabTest {
    private val instrument=InstrumentationRegistry.getInstrumentation()
    private val device=UiDevice.getInstance(instrument)
    private lateinit var controller:RemoteController
    private val inputQueue=mutableListOf<Double>()
    private val inputCommit=mutableListOf<Double>()
    private fun measuredText(ch:Char){
        val queued=SystemClock.elapsedRealtimeNanos();val wall=System.currentTimeMillis()
        ui{
            inputQueue+=(SystemClock.elapsedRealtimeNanos()-queued)/1e6
            controller.web.evaluateJavascript("window.__probe.input($wall)",null)
            val start=SystemClock.elapsedRealtimeNanos()
            controller.ime.onCreateInputConnection(android.view.inputmethod.EditorInfo()).commitText(ch.toString(),1)
            inputCommit+=(SystemClock.elapsedRealtimeNanos()-start)/1e6
        }
    }
    private fun timings(values:List<Double>):JSONObject{
        val a=values.sorted();fun p(f:Double):Any=a.getOrNull(((a.size-1)*f).toInt())?:JSONObject.NULL
        return JSONObject().put("n",a.size).put("total",a.sum()).put("median",p(.5)).put("p95",p(.95)).put("p99",p(.99)).put("max",a.lastOrNull()?:JSONObject.NULL)
    }
    private fun ui(action:()->Unit)=instrument.runOnMainSync(action)
    private fun waitFor(message:String,check:()->Boolean){val end=SystemClock.elapsedRealtime()+45000;while(SystemClock.elapsedRealtime()<end){if(runCatching(check).getOrDefault(false))return;SystemClock.sleep(120)};fail(message)}
    private fun js(code:String):JSONObject{val latch=CountDownLatch(1);val raw=AtomicReference<String>();ui{controller.web.evaluateJavascript(code){raw.set(it);latch.countDown()}};assertTrue(latch.await(10,TimeUnit.SECONDS));return JSONObject(JSONTokener(raw.get()).nextValue().toString())}
    private fun key(value:Int)=ui{controller.command(JSONObject().put("type","key").put("key",value))}
    private fun text(value:String)=ui{controller.command(JSONObject().put("type","text").put("text",value))}
    private fun remoteClick(x:Int,y:Int)=js("""(()=>{const g=window.__typing.geometry,p=document.querySelector('.input-plane');for(const type of ['mousemove','mousedown','mouseup'])p.dispatchEvent(new MouseEvent(type,{bubbles:true,clientX:g.x+$x*g.scale,clientY:g.y+$y*g.scale,button:0,buttons:type==='mousedown'?1:0}));return JSON.stringify({ok:true});})()""")
    private fun navigation():JSONObject {
        val origin=IntArray(2);var w=0;var h=0;ui{controller.web.getLocationOnScreen(origin);w=controller.web.width;h=controller.web.height}
        repeat(8){device.swipe(origin[0]+w/4,origin[1]+h/3,origin[0]+w*3/4,origin[1]+h*2/3,25);SystemClock.sleep(80)}
        ui{assertTrue(controller.ime.hasFocus());assertTrue(ViewCompat.getRootWindowInsets(controller.web)!!.isVisible(WindowInsetsCompat.Type.ime()))}
        return js("""(()=>{const t=window.__typing,g=t.geometry,d=t.display,c=d.getCursorLayer(),b=c.getCanvas(),a=b.width&&b.height?b.getContext('2d').getImageData(0,0,b.width,b.height).data:[],x=g.x+d.cursorX*g.scale,y=g.y+d.cursorY*g.scale;return JSON.stringify({state:t.state,reachable:x>=0&&x<=g.vw&&y>=0&&y<=g.vh,cursorDrawn:c.getElement().parentElement!==null&&a.some((v,i)=>i%4===3&&v>0),input:window.inputDiagnostics().motionChanges>0});})()""").also{assertTrue(it.getBoolean("reachable"));assertTrue(it.getBoolean("cursorDrawn"));assertTrue(it.getBoolean("input"));assertEquals("paused",it.getString("state"))}
    }
    private fun continuous(label:String):JSONObject {
        // Test-only color oracle: measures the REAL native caret throughout entry.
        // The production detector has no knowledge of this color, oracle or coordinates.
        js("""(()=>{window.__continuous={samples:0,visible:0,centered:0,offscreen:0,maxError:0,maxDriftMs:0};let drift=0;const canvas=document.createElement('canvas');window.__continuousTimer=setInterval(()=>{const t=window.__typing,g=t.geometry,w=t.display.getWidth(),h=t.display.getHeight(),a=GuacCaret.capture(t.display,{x:0,y:0,w,h},canvas).data;const bars=[];
        for(let x=0;x<w;x++){let start=-1;for(let y=0;y<=h;y++){const i=(y*w+x)*4,on=y<h&&a[i]>180&&a[i+1]<80&&a[i+2]>180&&a[i+3]>200;if(on&&start<0)start=y;if(!on&&start>=0){if(y-start>=8&&y-start<=48){const prior=bars.find(b=>b.y===start&&b.h===y-start&&b.x+b.w===x);if(prior)prior.w++;else bars.push({x,y:start,w:1,h:y-start});}start=-1;}}}
        const candidates=bars.filter(b=>b.w<=4),r=window.__continuous;r.samples++;if(candidates.length===1){const b=candidates[0];r.visible++;const x=g.x+(b.x+b.w/2)*g.scale,y=g.y+(b.y+b.h/2)*g.scale,error=Math.hypot(x-g.vw/2,y-g.vh/2);r.maxError=Math.max(r.maxError,error);if(error<=2){r.centered++;drift=0;}else{if(!drift)drift=performance.now();r.maxDriftMs=Math.max(r.maxDriftMs,performance.now()-drift);}if(x<0||x>g.vw||y<0||y>g.vh)r.offscreen++;}else{r.unmeasurable=(r.unmeasurable||0)+1;r[candidates.length?"ambiguous":"absent"]=(r[candidates.length?"ambiguous":"absent"]||0)+1;drift=0;}
        },100);window.__disposeOracle=()=>{clearInterval(window.__continuousTimer);canvas.width=canvas.height=0;};return JSON.stringify({ok:true});})()""")
        for(ch in "readable caret ".repeat(12)){
            ui{controller.ime.onCreateInputConnection(android.view.inputmethod.EditorInfo()).commitText(ch.toString(),1)}
            SystemClock.sleep(110)
        }
        return js("""(()=>{window.__disposeOracle();return JSON.stringify({...window.__continuous,state:window.__typing.state});})()""").also{android.util.Log.i("CaretLab","$label $it")}
    }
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
        var measuring=false
        var transportProbe:CaretTransportProbe?=null
        val referenceRunning=AtomicBoolean(false);val referenceFetches=AtomicInteger(0);val referenceErrors=java.util.concurrent.ConcurrentHashMap<String,Int>();var referenceThread:Thread?=null
        try{
            scenario.onActivity{model=it.model;model.logout();model.select(profile)}
            waitFor("Lab discovery"){model.gateState=="none"};ui{model.login(profile.username,File(context.getExternalFilesDir(null),"stock-account").readText().trim())}
            waitFor("Lab listing"){model.session!=null&&!model.busy};ui{model.open(model.folders.flatMap{it.connections}.single{it.name=="Lab VNC prompt"})}
            waitFor("VNC authentication"){device.hasObject(By.text("Remote sign-in"))};device.findObject(By.clazz("android.widget.EditText")).text=File(context.getExternalFilesDir(null),"stock-desktop").readText().trim();device.findObject(By.text("Continue")).click()
            waitFor("Rendered desktop"){model.live.controller?.sessionState=="connected"&&!device.hasObject(By.text("Remote sign-in"))};controller=model.live.controller!!
            ui{controller.configure(DesktopSettings(args.getString("automatic")=="true",1920,1080));controller.command("fit")}
            js("""(()=>{const original=GuacTyping.prototype.tick;GuacTyping.prototype.tick=function(){window.__typing=this;return original.call(this);};return JSON.stringify({ok:true});})()""")
            SystemClock.sleep(600)
            if(args.getString("baseline109")=="true"){
                // Test-only exact historical tracker, with the unchanged renderer/
                // native transport. Never bundled with or reachable in normal APKs.
                val loaded=js(File(context.getExternalFilesDir(null),"caret-baseline109.js").readText()).getString("baseline")
                assertEquals("Historical tracker was not loaded",args.getString("expectedBaseline"),loaded)
                results+="baseline "+loaded
            }
            val mode=args.getString("viewMode")?:"fit"
            ui{controller.command(when(mode){"actual"->"one";"custom"->"fill";else->mode});if(mode=="custom")controller.command(JSONObject().put("type","zoom").put("factor",2));controller.command(JSONObject().put("type","pan").put("x",-100).put("y",-100))}
            // Select Fill/other requested viewing mode BEFORE the remote click, and
            // navigate to the top-left field using ordinary pan, as a user can.
            // Ordinary remote click at the known test application's field, only a search
            // seed. The oracle above independently measures the ACTUAL rendered caret.
            val x=args.getString("clickX")?.toInt()?:200;val y=args.getString("clickY")?.toInt()?:100
            js("""(()=>{const t=window.__typing,g=t.geometry,p=document.querySelector('.input-plane'),r=p.getBoundingClientRect();const x=g.x+$x*g.scale,y=g.y+$y*g.scale;for(const type of ['mousemove','mousedown','mouseup'])p.dispatchEvent(new MouseEvent(type,{bubbles:true,clientX:x,clientY:y,button:0,buttons:type==='mousedown'?1:0}));return JSON.stringify({ok:true});})()""")
            if(application=="browser"){ui{controller.command(JSONObject().put("type","keyDown").put("key",0xFFE3))};key(108);ui{controller.command(JSONObject().put("type","keyUp").put("key",0xFFE3))};key(0xFF08)}
            if(application=="textarea"){ui{controller.command(JSONObject().put("type","keyDown").put("key",0xFFE3))};key(97);ui{controller.command(JSONObject().put("type","keyUp").put("key",0xFFE3))};key(0xFF08)}
            ui{controller.command(JSONObject().put("type","typingExperimental").put("enabled",args.getString("trackingOff")!="true"));controller.keyboard()}
            if(args.getString("measurement")=="true"){
                transportProbe=CaretTransportProbe(controller)
                val oracleShape=args.getString("oracleShape")?:"bar";require(oracleShape in setOf("bar","block","underline"))
                js("window.__oracleShape='$oracleShape';JSON.stringify({ok:true})")
                if(args.getString("ordinaryTerminal")=="true"){
                    val bounds=JSONObject()
                    for((name,key) in listOf("x" to "oracleX","y" to "oracleY","w" to "oracleWidth","h" to "oracleHeight")){
                        val value=args.getString(key)!!.toInt();require(value in 0..4096);bounds.put(name,value)
                    }
                    require(bounds.getInt("w")>0&&bounds.getInt("h")>0)
                    js("window.__ordinaryTerminal=true;window.__oracleBounds=$bounds;JSON.stringify({ok:true})")
                }
                js("window.__captureMode='${args.getString("captureMode")?:"default"}';window.__probeMode='${args.getString("sampleMode")?:"full"}';JSON.stringify({ok:true})")
                js(instrument.context.assets.open("caret-measurement.js").bufferedReader().use{it.readText()})
                measuring=true
                if(args.getString("geckoReference")=="true"||args.getString("performance")=="true"){
                    referenceRunning.set(true);referenceThread=Thread{
                        while(referenceRunning.get()){
                            runCatching{
                                val requestStart=System.currentTimeMillis();val response=URL("https://10.0.2.2:8786/reference").openConnection().apply{connectTimeout=1000;readTimeout=1000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
                                check(!response.getBoolean("failed")){"reference-worker"};val refs=response.getJSONArray("points")
                                if(refs.length()>0){val responseEnd=System.currentTimeMillis();val method=if(args.getString("performance")=="true")"delivery($refs,$requestStart,$responseEnd)" else "reference($refs)";ui{controller.web.evaluateJavascript("window.__probe?.$method",null)};referenceFetches.incrementAndGet()}
                            }.onFailure{error->val category=error.javaClass.simpleName;referenceErrors.merge(category,1){a,b->a+b}}
                            SystemClock.sleep(100)
                        }
                    }.also{it.isDaemon=true;it.start()}
                }
                if(args.getString("performance")=="true"){waitFor("Fresh remote timing query"){js("JSON.stringify({ready:window.__probe.deliveryReady()})").getBoolean("ready")};js("window.__probe.beginDelivery();JSON.stringify({ok:true})")}
                if(args.getString("immediate")!="true")SystemClock.sleep(2500)
                js("window.__probe.phase('typing');JSON.stringify({ok:true})")
                transportProbe.begin()
                val delay=args.getString("keyDelay")?.toLong()?:110L
                val repeats=(args.getString("textRepeats")?:"7").toInt();require(repeats in 3..25)
                for(ch in "Width, iii WWW 12. ".repeat(repeats)){
                    measuredText(ch)
                    SystemClock.sleep(delay)
                }
                transportProbe.end()
                if(args.getString("panRecovery")=="true"){
                    for((label,pause) in listOf("short-pan" to 300L,"long-pan" to 10000L)){
                        js("window.__probe.phase('$label-manual');JSON.stringify({ok:true})")
                        ui{controller.command(JSONObject().put("type","zoom").put("factor",1.1));controller.command(JSONObject().put("type","pan").put("x",8).put("y",4))}
                        SystemClock.sleep(pause)
                        val chosen=js("JSON.stringify({scale:window.__typing.geometry.scale,state:window.__typing.state})").getDouble("scale")
                        ui{controller.command(JSONObject().put("type","key").put("key",0xFFE3))};SystemClock.sleep(100)
                        assertEquals("A modifier alone must not reclaim the view","paused",js("JSON.stringify({state:window.__typing.state})").getString("state"))
                        js("window.__probe.phase('$label-resumed');JSON.stringify({ok:true})")
                        for(ch in "Pan resumed, iii WWW. ".repeat(3)){
                            measuredText(ch)
                            SystemClock.sleep(delay)
                        }
                        val actual=js("JSON.stringify({scale:window.__typing.geometry.scale,state:window.__typing.state})")
                        assertEquals("Resumption changed the user's zoom",chosen,actual.getDouble("scale"),0.00001)
                        ui{assertTrue(controller.ime.hasFocus());assertTrue(ViewCompat.getRootWindowInsets(controller.web)!!.isVisible(WindowInsetsCompat.Type.ime()))}
                        results+="$label "+actual.put("zoomPreserved",true)
                    }
                }
                if(args.getString("extended")=="true"){
                    js("window.__probe.phase('editing');JSON.stringify({ok:true})")
                    for(k in listOf(0xFF08,0xFF08,0xFF51,0xFF51,0xFF50,0xFF57,0xFF52,0xFF54)) {key(k);SystemClock.sleep(180)}
                    if(application=="textarea"){key(0xFF0D);SystemClock.sleep(180)}
                    js("window.__probe.phase('manual');JSON.stringify({ok:true})");results+="manual "+navigation()
                    ui{controller.command(JSONObject().put("type","pan").put("x",1).put("y",0))};SystemClock.sleep(200)
                    js("window.__probe.phase('resumed');JSON.stringify({ok:true})")
                    for(ch in "Resumed, Wi. ".repeat(3)){ui{controller.web.evaluateJavascript("window.__probe.input(${System.currentTimeMillis()})",null);controller.ime.onCreateInputConnection(android.view.inputmethod.EditorInfo()).commitText(ch.toString(),1)};SystemClock.sleep(delay)}
                    if(application=="textarea"){
                        ui{controller.command("fit")};remoteClick(100,620);SystemClock.sleep(500)
                        js("window.__probe.phase('second-field');JSON.stringify({ok:true})")
                        for(ch in "Dark field, WWW iii. ".repeat(12)){ui{controller.ime.onCreateInputConnection(android.view.inputmethod.EditorInfo()).commitText(ch.toString(),1)};SystemClock.sleep(delay)}
                        // Separately measure editing existing scrolled text versus a
                        // fresh disposable field. Do not erase this distinction.
                        ui{controller.command(JSONObject().put("type","keyDown").put("key",0xFFE3))};key(97);ui{controller.command(JSONObject().put("type","keyUp").put("key",0xFFE3))};key(0xFF08)
                        js("window.__probe.phase('second-cleared');JSON.stringify({ok:true})")
                        for(ch in "Fresh field, Wi. ".repeat(4)){ui{controller.ime.onCreateInputConnection(android.view.inputmethod.EditorInfo()).commitText(ch.toString(),1)};SystemClock.sleep(delay)}
                    }
                    ui{controller.hideKeyboard()};waitFor("Keyboard close during extended assessment"){js("JSON.stringify({state:window.__typing.state})").getString("state")=="closed"}
                    ui{controller.keyboard()};SystemClock.sleep(700);js("window.__probe.phase('reopened');JSON.stringify({ok:true})");key(0xFF50);SystemClock.sleep(700);key(0xFF57);SystemClock.sleep(700)
                    for(ch in "Reopened, Wi. ".repeat(2)){ui{controller.ime.onCreateInputConnection(android.view.inputmethod.EditorInfo()).commitText(ch.toString(),1)};SystemClock.sleep(delay)}
                    device.setOrientationLeft();SystemClock.sleep(700);device.setOrientationNatural();SystemClock.sleep(700)
                    var visibleAfterRotation=false;ui{visibleAfterRotation=ViewCompat.getRootWindowInsets(controller.web)?.isVisible(WindowInsetsCompat.Type.ime())==true&&controller.ime.hasFocus()}
                    results+="rotationIme "+JSONObject().put("visibleBeforeRestore",visibleAfterRotation)
                    // Do not manufacture typing into a hidden IME and call it an
                    // open-keyboard recovery failure. Use the normal action if
                    // Android closed it while changing orientation, and record it.
                    if(!visibleAfterRotation){ui{controller.keyboard()};SystemClock.sleep(700)}
                    js("window.__probe.phase('rotated');JSON.stringify({ok:true})");key(0xFF51);SystemClock.sleep(700)
                    for(ch in "Rotated, Wi. ".repeat(2)){ui{controller.ime.onCreateInputConnection(android.view.inputmethod.EditorInfo()).commitText(ch.toString(),1)};SystemClock.sleep(delay)}
                }
                js("window.__probe.phase('settled');JSON.stringify({ok:true})");SystemClock.sleep(2000)
                referenceRunning.set(false);referenceThread?.join(2500)
                val measured=js("JSON.stringify(window.__probe.stop())").put("referenceFetches",referenceFetches.get()).put("referenceErrors",JSONObject(referenceErrors.toMap()))
                measuring=false
                results+="measurement "+measured.put("nativeTransport",transportProbe.result()).put("nativeInputQueue",timings(inputQueue)).put("nativeInputCommit",timings(inputCommit))
                if(args.getString("geckoReference")=="true")assertTrue("Independent reference unavailable",referenceFetches.get()>10)
                return
            }
            SystemClock.sleep(4000);results+="opening "+measure("$application opening")
            if(args.getString("continuous")=="true")results+="continuous "+continuous(application)
            text("caret sample ");SystemClock.sleep(700);results+="text "+measure("$application text")
            for(k in listOf(0xFF51,0xFF51,0xFF50,0xFF57,0xFF08))key(k)
            SystemClock.sleep(400);results+="navigation "+measure("$application navigation")
            if(application!="browser"){key(0xFF0D);text("second line ");results+="newline "+measure("$application newline")}
            text("readable local typing ".repeat(12));SystemClock.sleep(500);results+="long "+measure("$application long")
            results+="mouseNavigation "+navigation()
            ui{controller.command("fit")};remoteClick(if(application=="textarea")100 else x,if(application=="textarea")620 else y)
            SystemClock.sleep(800);ui{assertTrue("Remote click stole keyboard focus",controller.ime.hasFocus())}
            text("new focus ");results+="clickedField "+measure("$application clicked field")
            ui{controller.command(JSONObject().put("type","pan").put("x",1).put("y",0))};SystemClock.sleep(300)
            assertEquals("paused",js("JSON.stringify({state:window.__typing.state})").getString("state"))
            text("resume ");SystemClock.sleep(300);results+="typingResume "+measure("$application typing resume")
            ui{controller.keyboard()};SystemClock.sleep(3000);results+="resume "+measure("$application resume")
            ui{controller.hideKeyboard()};SystemClock.sleep(800);assertEquals("closed",js("JSON.stringify({state:window.__typing.state})").getString("state"))
            ui{model.live.disconnect()};waitFor("Authenticated Connections"){model.remote==null&&!model.remoteClosing};assertNotNull(model.session)
        }finally{
            transportProbe?.close()
            referenceRunning.set(false);referenceThread?.join(2500)
            if(measuring)runCatching{results+="measurement "+js("JSON.stringify(window.__probe.stop())").put("referenceFetches",referenceFetches.get())}
            // Sanitized numeric measurements only. Never save a rendered frame or text.
            File(context.getExternalFilesDir(null),"caret-results-$application.txt").writeText(results.joinToString("\n"))
            ui{model.logout()};scenario.close();device.unfreezeRotation()
        }
    }
}
