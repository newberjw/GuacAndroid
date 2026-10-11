package dev.guacandroid

import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Deterministic same-millisecond touch through real WebView and Apache helpers, dummy peer only. */
class InvalidPointerTest {
    @Test fun zeroDurationTouchRecoversBeforeTheNextRealMovement() {
        val instrument=InstrumentationRegistry.getInstrumentation();val context=instrument.targetContext
        check(context.packageName.endsWith(".releasecheck"))
        val scenario=ActivityScenario.launch(MainActivity::class.java);lateinit var model:AppModel
        fun ui(block:()->Unit)=instrument.runOnMainSync(block)
        fun await(message:String,predicate:()->Boolean){val end=SystemClock.elapsedRealtime()+15000;while(SystemClock.elapsedRealtime()<end){if(predicate())return;SystemClock.sleep(100)};fail(message)}
        fun state()=URL("${TestEndpoint.base}fixture/state").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
        try {
            scenario.onActivity{model=it.model;model.logout();model.select(ServerProfile("invalid-pointer-fixture","Pointer fixture",TestEndpoint.base,"fixture-user"))}
            await("Gateway"){model.gateState=="none"};ui{model.login("fixture-user","fixture-password")};await("Login"){model.session!=null&&!model.busy}
            ui{model.open(RemoteConnection("fixture","vnc-saved","Pointer fixture","vnc"))}
            await("Ready"){var ready=false;ui{ready=model.live.controller?.sessionState=="connected"};ready}
            val before=state().getJSONArray("mouse").length();val done=CountDownLatch(1)
            ui{model.live.controller!!.web.evaluateJavascript("""
                (()=>{
                    const plane=document.querySelector('.input-plane'), RealDate=window.Date, now=RealDate.now();
                    const touch=(x,y)=>({identifier:1,target:plane,clientX:x,clientY:y});
                    const dispatch=(name,touches)=>{const e=new Event(name,{cancelable:true});Object.defineProperty(e,'touches',{value:touches});plane.dispatchEvent(e);};
                    try {
                        window.Date=class extends RealDate {constructor(){super(now);}static now(){return now;}};
                        dispatch('touchstart',[touch(150,200)]);
                        dispatch('touchmove',[touch(150,200)]);
                    } finally {window.Date=RealDate;}
                    setTimeout(()=>{dispatch('touchmove',[touch(190,230)]);dispatch('touchend',[]);},30);
                })()
            """.trimIndent()){done.countDown()}}
            assertTrue(done.await(5,TimeUnit.SECONDS))
            await("Valid pointer movement did not recover after the zero-time event"){
                val moves=state().getJSONArray("mouse")
                (before until moves.length()).any{val m=moves.getJSONArray(it);m.getDouble(0)>960&&m.getDouble(1)>600}
            }
            val moves=state().getJSONArray("mouse")
            assertTrue("Synthetic gesture leaked a click",(before until moves.length()).all{moves.getJSONArray(it).getInt(2)==0})
        } finally {ui{model.logout()};SystemClock.sleep(300);scenario.close()}
    }
}
