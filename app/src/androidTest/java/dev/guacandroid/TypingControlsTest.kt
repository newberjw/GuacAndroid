package dev.guacandroid

import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiScrollable
import androidx.test.uiautomator.UiSelector
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Disposable protocol fixture, real IME, layout and touchscreen. No production test hooks. */
class TypingControlsTest {
 private val instrument=InstrumentationRegistry.getInstrumentation()
 private val device=UiDevice.getInstance(instrument)
 private lateinit var c:RemoteController
 private fun ui(f:()->Unit)=instrument.runOnMainSync(f)
 private fun waitFor(message:String,f:()->Boolean){val end=SystemClock.elapsedRealtime()+20000;while(SystemClock.elapsedRealtime()<end){if(runCatching(f).getOrDefault(false))return;SystemClock.sleep(100)};fail(message)}
 private fun js(code:String):JSONObject{val latch=CountDownLatch(1);val raw=AtomicReference<String>();ui{c.web.evaluateJavascript(code){raw.set(it);latch.countDown()}};assertTrue(latch.await(5,TimeUnit.SECONDS));return JSONObject(JSONTokener(raw.get()).nextValue().toString())}
 private fun state()=js("""(()=>{const t=window.__typing,g=t.geometry;return JSON.stringify({x:g.x,y:g.y,scale:g.scale,mode:g.mode,vw:g.vw,vh:g.vh,dpr:g.dpr,visualHeight:window.visualViewport?.height||innerHeight,reads:window.__reads,state:t.state,armed:!!t.armed,visible:t.visible,opening:t.opening,zoomed:t.zoomed,settled:performance.now()>=t.settled,manual:!!g.typingManual});})()""")
 private fun settings(s:TypingViewSettings)=ui{c.command(s.json())}
 private fun unchanged(a:JSONObject,b:JSONObject){for(k in listOf("x","y","scale"))assertEquals(k,a.getDouble(k),b.getDouble(k),.02)}
 private fun settleViewport(){
  var previous="";var since=SystemClock.elapsedRealtime()
  waitFor("Native and CSS viewport must finish the IME transition"){
   var w=0;var h=0;ui{w=c.web.width;h=c.web.height};val s=state();val key="$w,$h,${s.getDouble("vh")},${s.getDouble("visualHeight")}";val now=SystemClock.elapsedRealtime()
   if(key!=previous){previous=key;since=now}
   s.getBoolean("settled")&&now-since>=500&&kotlin.math.abs(h/s.getDouble("dpr")-s.getDouble("vh"))<2&&kotlin.math.abs(s.getDouble("vh")-s.getDouble("visualHeight"))<2
  }
 }
 private fun keyboard(){waitFor("Keyboard must stay open and focused"){var shown=false;ui{shown=c.ime.hasFocus()&&ViewCompat.getRootWindowInsets(c.web)?.isVisible(WindowInsetsCompat.Type.ime())==true};shown};settleViewport()}
 private fun hideKeyboard(){ui{c.hideKeyboard()};waitFor("Keyboard must finish closing"){var hidden=false;ui{hidden=ViewCompat.getRootWindowInsets(c.web)?.isVisible(WindowInsetsCompat.Type.ime())==false};hidden&&!state().getBoolean("visible")};settleViewport()}
 private fun opened(){keyboard();waitFor("Settled opening assistance must magnify"){val s=state();s.getString("mode")=="custom"&&s.getBoolean("zoomed")&&s.getBoolean("settled")}}
 @Test fun displayControlsPersistWithoutResettingOtherPreferences(){
  check(instrument.targetContext.packageName=="dev.guacandroid.releasecheck");device.setOrientationNatural()
  val prefs=instrument.targetContext.getSharedPreferences("session-controls",0)
  val names=listOf("typing-opening","typing-following","typing-restore");val before=names.associateWith{if(prefs.contains(it))prefs.getBoolean(it,false) else null}
  val unrelated=prefs.getFloat("pointer-speed",1f)
  ui{TypingViewSettings(following=true).save(prefs)}
  val scene=ActivityScenario.launch(MainActivity::class.java);lateinit var model:AppModel
  try{
   scene.onActivity{model=it.model;model.select(ServerProfile("typing-settings-fixture","Typing settings",TestEndpoint.base,"fixture-user"))}
   waitFor("Discovery"){model.gateState=="none"};ui{model.login("fixture-user","fixture-password")};waitFor("Login"){model.session!=null&&!model.busy};ui{model.open(RemoteConnection("fixture","1","Geometry desktop","rdp"))}
   waitFor("Display"){model.live.controller?.sessionState=="connected"};c=model.live.controller!!
   waitFor("Menu"){device.hasObject(By.desc("Session controls"))};device.findObject(By.desc("Session controls")).click()
   waitFor("Display tab"){device.hasObject(By.text("Display"))};device.findObject(By.text("Display")).click()
   UiScrollable(UiSelector().scrollable(true)).scrollTextIntoView("Zoom on keyboard open")
   waitFor("Opening switch visible"){device.hasObject(By.desc("Zoom on keyboard open"))}
   UiScrollable(UiSelector().scrollable(true)).scrollTextIntoView("Advanced / Experimental · On")
   assertTrue("Existing explicit enabled choice must survive",TypingViewSettings.read(prefs).following)
   UiScrollable(UiSelector().scrollable(true)).scrollTextIntoView("Experimental caret following")
   waitFor("Following switch visible"){device.hasObject(By.desc("Experimental pixel caret following"))}
   device.findObject(By.desc("Experimental pixel caret following")).click();waitFor("Following can be disabled"){!TypingViewSettings.read(prefs).following}
   device.findObject(By.desc("Experimental pixel caret following")).click();waitFor("Following preference saved"){TypingViewSettings.read(prefs).following}
   UiScrollable(UiSelector().scrollable(true)).scrollTextIntoView("Restore view on keyboard close")
   waitFor("Restore switch visible"){device.hasObject(By.desc("Restore view on keyboard close"))}
   device.findObject(By.desc("Restore view on keyboard close")).click();waitFor("Restore preference saved"){!TypingViewSettings.read(prefs).restore}
   UiScrollable(UiSelector().scrollable(true)).scrollTextIntoView("Turn off typing assistance")
   device.findObject(By.text("Turn off typing assistance")).click();waitFor("All assistance off"){TypingViewSettings.read(prefs).disabled}
   assertFalse(TypingViewSettings.read(prefs).restore);assertEquals(unrelated,prefs.getFloat("pointer-speed",1f))
   if(InstrumentationRegistry.getArguments().getString("reviewUi")=="true")SystemClock.sleep(60000)
   ui{model.live.disconnect()};waitFor("Connections"){model.remote==null&&!model.remoteClosing}
   ui{model.open(RemoteConnection("fixture","1","Geometry desktop","rdp"))};waitFor("Reconnected"){model.live.controller?.sessionState=="connected"};c=model.live.controller!!
   js("""(()=>{const tick=GuacTyping.prototype.tick;GuacTyping.prototype.tick=function(){window.__typing=this;return tick.call(this);};return JSON.stringify({ok:true});})()""");SystemClock.sleep(250)
   val options=js("JSON.stringify({opening:window.__typing.opening,following:window.__typing.experimental,restore:window.__typing.restore,diagnostics:window.typingDiagnostics()})")
   for(name in listOf("opening","following","restore"))assertFalse(options.getBoolean(name));assertTrue(options.isNull("diagnostics"))
  }finally{
   ui{model.logout();val e=prefs.edit();for((k,v)in before)if(v==null)e.remove(k)else e.putBoolean(k,v);e.commit()};scene.close();device.unfreezeRotation()
  }
 }
 @Test fun disabledOpeningRestoreResumeAndLetterboxInput(){
  check(instrument.targetContext.packageName=="dev.guacandroid.releasecheck");device.setOrientationNatural()
  val scene=ActivityScenario.launch(MainActivity::class.java);lateinit var model:AppModel
  try{
   scene.onActivity{model=it.model;model.select(ServerProfile("typing-controls-fixture","Typing controls",TestEndpoint.base,"fixture-user"))}
   waitFor("Discovery"){model.gateState=="none"};ui{model.login("fixture-user","fixture-password")};waitFor("Login"){model.session!=null&&!model.busy};ui{model.open(RemoteConnection("fixture","1","Geometry desktop","rdp"))}
   waitFor("Display"){model.live.controller?.sessionState=="connected"};c=model.live.controller!!
   ui{c.configure(DesktopSettings(false,1920,1080))};SystemClock.sleep(500)
   js("""(()=>{window.__reads=0;const tick=GuacTyping.prototype.tick,cap=GuacCaret.capture;GuacTyping.prototype.tick=function(){window.__typing=this;return tick.call(this);};GuacCaret.capture=function(){window.__reads++;return cap.apply(this,arguments);};return JSON.stringify({ok:true});})()""");SystemClock.sleep(250)
   settings(TypingViewSettings(false,false,true));ui{c.command("fill");c.command(JSONObject().put("type","click").put("right",false));c.keyboard()};SystemClock.sleep(900);keyboard()
   val disabled=state();assertFalse(disabled.getBoolean("armed"));assertEquals("fill",disabled.getString("mode"))
   ui{c.command(JSONObject().put("type","text").put("text","disposable typing"));c.keyboard()};SystemClock.sleep(500);unchanged(disabled,state());assertEquals(0,state().getInt("reads"))
   hideKeyboard()
   for(restore in listOf(true,false)){
    settings(TypingViewSettings(true,false,restore));ui{c.command("fill");c.keyboard()};opened()
    ui{c.command(JSONObject().put("type","pan").put("x",1).put("y",0))};SystemClock.sleep(200);val panned=state()
    ui{c.keyboard()};SystemClock.sleep(600);unchanged(panned,state());keyboard()
    hideKeyboard();assertEquals("custom",state().getString("mode"))
    // Repeat without a manual adjustment: restoration and retention differ.
    ui{c.command("fill");c.keyboard()};opened();val zoom=state().getDouble("scale");hideKeyboard()
    if(restore)assertEquals("fill",state().getString("mode"))else assertEquals(zoom,state().getDouble("scale"),.02)
   }
   settings(TypingViewSettings(true,true,false));ui{c.keyboard()};opened()
   // Force a legitimate typing edge allowance on a small image. The lower/right
   // letterbox used to extend beyond the input plane when its origin was negative.
   js("""(()=>{const t=window.__typing,g=t.geometry;g.scale=.2;g.beginTyping();g.centerTyping({x:1900,y:1060});t.zoomed=true;t.paint();return JSON.stringify({ok:true});})()""")
   val hits=js("""(()=>{const p=document.querySelector('.input-plane'),g=window.__typing.geometry,e=document.elementFromPoint(g.vw-8,g.vh-8);return JSON.stringify({hit:e===p,element:e?.tagName,elementClass:e?.className,plane:p.getBoundingClientRect().toJSON(),vw:g.vw,vh:g.vh,x:g.x,y:g.y,input:window.inputDiagnostics()});})()""");assertTrue("Letterbox hit target: $hits",hits.getBoolean("hit"))
   val origin=IntArray(2);var w=0;var h=0;ui{c.web.getLocationOnScreen(origin);w=c.web.width;h=c.web.height}
   val before=js("JSON.stringify(window.inputDiagnostics())").getInt("motionChanges")
   // Bottom letterbox, away from the intentionally interactive floating menu.
   device.swipe(origin[0]+w/3,origin[1]+h-25,origin[0]+w/2,origin[1]+h/3,30);keyboard()
   waitFor("Letterbox touch must move the remote pointer"){js("JSON.stringify(window.inputDiagnostics())").getInt("motionChanges")>before}
   val manual=state();ui{c.command(JSONObject().put("type","text").put("text","fresh evidence required"))};SystemClock.sleep(500);unchanged(manual,state())
   // Ordinary Fit letterboxing, IME open/closed and following enabled/disabled.
   for(following in listOf(false,true))for(imeOpen in listOf(false,true)){
    hideKeyboard();settings(TypingViewSettings(false,following,false))
    if(imeOpen){ui{c.keyboard()};keyboard()}
    ui{c.command("fit")};waitFor("Fit layout settled"){state().getBoolean("settled")};SystemClock.sleep(200)
    ui{c.web.getLocationOnScreen(origin);w=c.web.width;h=c.web.height}
    val touches=js("JSON.stringify(window.inputDiagnostics())")
    device.swipe(origin[0]+w/3,origin[1]+h-25,origin[0]+w/2,origin[1]+h/2,30)
    waitFor("Letterbox gesture delivery, IME=$imeOpen following=$following"){
     val after=js("JSON.stringify(window.inputDiagnostics())");after.getInt("starts")>touches.getInt("starts")&&after.getInt("moves")>touches.getInt("moves")&&after.getInt("ends")>touches.getInt("ends")
    }
    if(imeOpen)keyboard()
   }
   settings(TypingViewSettings(false,false,false));val stopped=state().getInt("reads");SystemClock.sleep(700);assertEquals(stopped,state().getInt("reads"))
   ui{c.hideKeyboard()};device.setOrientationLeft();SystemClock.sleep(600);device.setOrientationNatural();SystemClock.sleep(600);ui{c.keyboard()};SystemClock.sleep(800);keyboard();assertFalse(state().getBoolean("armed"))
   ui{model.live.disconnect()};waitFor("Authenticated Connections"){model.remote==null&&!model.remoteClosing};assertNotNull(model.session)
  }finally{ui{model.logout()};scene.close();device.unfreezeRotation()}
 }
}
