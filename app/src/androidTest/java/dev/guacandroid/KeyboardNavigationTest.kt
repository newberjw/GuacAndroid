package dev.guacandroid

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.*
import org.junit.Test
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Actual touchscreen + Android IME; synthetic peer records only disposable input. */
class KeyboardNavigationTest {
 private val instrument=InstrumentationRegistry.getInstrumentation()
 private val device=UiDevice.getInstance(instrument)
 private lateinit var c:RemoteController
 private fun ui(f:()->Unit)=instrument.runOnMainSync(f)
 private fun waitFor(message:String,f:()->Boolean){val end=SystemClock.elapsedRealtime()+20000;while(SystemClock.elapsedRealtime()<end){if(runCatching(f).getOrDefault(false))return;SystemClock.sleep(100)};fail(message)}
 private fun js(code:String):JSONObject{val latch=CountDownLatch(1);val value=AtomicReference<String>();ui{c.web.evaluateJavascript(code){value.set(it);latch.countDown()}};assertTrue(latch.await(5,TimeUnit.SECONDS));return JSONObject(JSONTokener(value.get()).nextValue().toString())}
 private fun state()=URL("${TestEndpoint.base}fixture/state").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
 private fun geometry()=js("""(()=>{const s=document.getElementById('stage'),d=document.getElementById('screen').firstChild,v=document.getElementById('viewport');return JSON.stringify({x:parseFloat(s.style.left),y:parseFloat(s.style.top),scale:parseFloat(d.style.zoom),width:v.clientWidth,height:v.clientHeight});})()""")
 private fun keyboard(){ui{assertTrue("Native IME focus stolen by remote gesture",c.ime.hasFocus());assertTrue("Keyboard closed during navigation",ViewCompat.getRootWindowInsets(c.web)!!.isVisible(WindowInsetsCompat.Type.ime()))}}
 private fun pinch(x:Float,y:Float,width:Float){
  val down=SystemClock.uptimeMillis()
  fun send(action:Int,span:Float,count:Int=2){
   val props=Array(count){i->MotionEvent.PointerProperties().apply{id=i;toolType=MotionEvent.TOOL_TYPE_FINGER}}
   val points=Array(count){i->MotionEvent.PointerCoords().apply{this.x=x+(if(i==0)-1 else 1)*span/2;this.y=y;pressure=1f;size=.05f}}
   val event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,count,props,points,0,0,1f,1f,0,0,InputDevice.SOURCE_TOUCHSCREEN,0)
   assertTrue(instrument.uiAutomation.injectInputEvent(event,true));event.recycle();SystemClock.sleep(16)
  }
  send(MotionEvent.ACTION_DOWN,width*.2f,1);send(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),width*.2f)
  repeat(20){send(MotionEvent.ACTION_MOVE,width*(.2f+.02f*(it+1)))}
  send(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),width*.6f);send(MotionEvent.ACTION_UP,width*.6f,1)
 }
 @Test fun pointerEdgesClicksAndPanWorkWhileKeyboardStaysOpen(){
  check(instrument.targetContext.packageName=="dev.guacandroid.releasecheck");device.setOrientationNatural();val scene=ActivityScenario.launch(MainActivity::class.java);lateinit var model:AppModel
  try{
   scene.onActivity{model=it.model;model.select(ServerProfile("keyboard-navigation-fixture","Keyboard navigation",TestEndpoint.base,"fixture-user"))}
   waitFor("Discovery"){model.gateState=="none"};ui{model.login("fixture-user","fixture-password")};waitFor("Login"){model.session!=null&&!model.busy};ui{model.open(RemoteConnection("fixture","1","Geometry desktop","rdp"))}
   waitFor("Display"){model.live.controller?.sessionState=="connected"};c=model.live.controller!!;ui{c.configure(DesktopSettings(false,1920,1080));c.command("fill");c.command(JSONObject().put("type","click").put("right",false));c.keyboard()};SystemClock.sleep(1000);keyboard()
   val origin=IntArray(2);var w=0;var h=0;ui{c.web.getLocationOnScreen(origin);w=c.web.width;h=c.web.height}
   val before=state().getJSONArray("mouse").length()
   repeat(9){device.swipe(origin[0]+w/4,origin[1]+h/3,origin[0]+w*3/4,origin[1]+h*2/3,25);SystemClock.sleep(100);keyboard()}
   val events=state().getJSONArray("mouse");val point=events.getJSONArray(events.length()-1);assertTrue(events.length()>before);assertTrue("Remote pointer did not traverse desktop",point.getDouble(0)>1700)
   val g=geometry();val px=g.getDouble("x")+point.getDouble(0)*g.getDouble("scale");val py=g.getDouble("y")+point.getDouble(1)*g.getDouble("scale")
   assertTrue("Pointer outside horizontal viewport",px>=-1&&px<=g.getDouble("width")+1);assertTrue("Pointer outside usable viewport above IME",py>=-1&&py<=g.getDouble("height")+1)
   val diag=js("JSON.stringify(window.inputDiagnostics())");assertTrue(diag.getBoolean("cursorMatchesPointer"));assertTrue(diag.getBoolean("hit"));assertTrue(diag.getBoolean("ready"))
   SystemClock.sleep(800);val stable=geometry();assertEquals(g.getDouble("x"),stable.getDouble("x"),.01);assertEquals(g.getDouble("y"),stable.getDouble("y"),.01)
   val count=events.length();device.click(origin[0]+w/2,origin[1]+h/2);SystemClock.sleep(500);keyboard()
   val after=state().getJSONArray("mouse");val click=(count until after.length()).map{after.getJSONArray(it)}.first{it.getInt(2) and 1!=0};assertEquals(point.getInt(0),click.getInt(0));assertEquals(point.getInt(1),click.getInt(1))
   ui{c.command(JSONObject().put("type","mode").put("mode","pan"))};val pan=geometry();device.swipe(origin[0]+w/2,origin[1]+h/2,origin[0]+w*3/4,origin[1]+h*3/4,25);SystemClock.sleep(500);keyboard();assertNotEquals(pan.getDouble("x"),geometry().getDouble("x"))
   val moved=geometry();ui{c.command(JSONObject().put("type","text").put("text","fixture typing"))};SystemClock.sleep(500);assertEquals("Disabled detector reclaimed old click",moved.getDouble("x"),geometry().getDouble("x"),.01)
   ui{c.command(JSONObject().put("type","mode").put("mode","trackpad"))};val scale=geometry().getDouble("scale");val start=state().getJSONArray("mouse").length()
   pinch(origin[0]+w*.5f,origin[1]+h*.45f,w.toFloat());SystemClock.sleep(500);keyboard();assertTrue("Pinch with IME did not zoom",geometry().getDouble("scale")>scale*1.5)
   val pinched=state().getJSONArray("mouse");assertTrue("Pinch leaked clicks or wheel events",(start until pinched.length()).all{pinched.getJSONArray(it).getInt(2)==0})
   // An enabled but unavailable detector must never gate ordinary pointer input.
   ui{c.command(JSONObject().put("type","typingExperimental").put("enabled",true))};SystemClock.sleep(500)
   device.swipe(origin[0]+w*3/4,origin[1]+h/2,origin[0]+w/4,origin[1]+h/3,25);SystemClock.sleep(500);keyboard()
   js("(()=>{const original=GuacTyping.prototype.input;window.__resumeCalls=0;GuacTyping.prototype.input=function(){window.__resumeCalls++;return original.apply(this,arguments);};return JSON.stringify({ok:true});})()")
   for(modifier in listOf(0xFFE1,0xFFE3,0xFFE9,0xFE03,0xFF7E))ui{c.command(JSONObject().put("type","key").put("key",modifier))}
   assertEquals("Modifier-only keys resumed following",0,js("JSON.stringify({calls:window.__resumeCalls})").getInt("calls"));keyboard()
   val manual=geometry();ui{c.command(JSONObject().put("type","text").put("text","no caret here"))};SystemClock.sleep(700);assertEquals("Unconfirmed typing snapped to old click",manual.getDouble("x"),geometry().getDouble("x"),.01)
   ui{c.hideKeyboard()};SystemClock.sleep(500);device.setOrientationLeft();SystemClock.sleep(500);device.setOrientationNatural();SystemClock.sleep(500);ui{c.keyboard()};SystemClock.sleep(800);keyboard()
   assertEquals(1,state().getInt("opens"));ui{model.live.disconnect()};waitFor("Connections"){model.remote==null&&!model.remoteClosing};assertNotNull(model.session)
  }finally{ui{model.logout()};scene.close();device.unfreezeRotation()}
 }
}
