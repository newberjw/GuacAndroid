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
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Real Android/WebView/SAF with synthetic protocol content. Not stock-server transfer proof. */
class PhoneFeedbackTest {
    private val instrument=InstrumentationRegistry.getInstrumentation()
    private val device=UiDevice.getInstance(instrument)
    private lateinit var scene:ActivityScenario<MainActivity>
    private lateinit var model:AppModel
    private lateinit var controller:RemoteController
    private fun ui(action:()->Unit)=instrument.runOnMainSync(action)
    private fun waitFor(message:String,check:()->Boolean){val until=SystemClock.elapsedRealtime()+45000;while(SystemClock.elapsedRealtime()<until){if(android.os.Build.VERSION.SDK_INT>=33)instrument.uiAutomation.clearCache();if(runCatching(check).getOrDefault(false))return;SystemClock.sleep(120)};fail(message)}
    private fun post(path:String){(URL("${TestEndpoint.base}fixture/$path").openConnection() as java.net.HttpURLConnection).apply{requestMethod="POST";connectTimeout=3000;readTimeout=3000}.inputStream.close()}
    private fun state()=URL("${TestEndpoint.base}fixture/state").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
    private fun transfer(label:String,check:()->Boolean) {
        val start=SystemClock.elapsedRealtime();var last=0L;var progress=0L;var observed=-1L;var progressAt=start
        fun report(value:String){instrument.sendStatus(0,android.os.Bundle().apply{putString("transferEvidence",value)})}
        try { while(true) {
            if(android.os.Build.VERSION.SDK_INT>=33)instrument.uiAutomation.clearCache()
            val now=SystemClock.elapsedRealtime()
            val current=controller.files.bytes
            if(current!=observed){observed=current;progressAt=now}
            if(check())return
            // 512 acknowledged chunks at an observed 250 ms/chunk need 128 s.
            // Keep a finite 150 s total bound as well as the stricter idle bound.
            if(now-start>150000)fail("$label exceeded the 150-second overall bound")
            if(now-progressAt>12000)fail("$label made no byte progress for 12 seconds")
            if(now-last>2000){last=now;val bytes=controller.files.bytes
                report("$label elapsed=${now-start} bytes=$bytes delta=${bytes-progress} busy=${controller.files.busy} picker=${device.hasObject(By.pkg("com.google.android.documentsui"))}");progress=bytes
            };SystemClock.sleep(120)
        }} finally {
            val category=listOf("Downloading","Uploading","Download saved","Upload bytes acknowledged","Cannot open","Cannot read","Download write failed","Upload read failed","File operation timed out").firstOrNull{controller.files.message.startsWith(it)}?:"other"
            report("$label finished=${SystemClock.elapsedRealtime()-start} bytes=${controller.files.bytes} busy=${controller.files.busy} status=$category")
        }
    }
    private fun js(code:String):JSONObject {
        val latch=CountDownLatch(1);val result=AtomicReference<String>()
        ui{controller.web.evaluateJavascript(code){result.set(it);latch.countDown()}}
        assertTrue(latch.await(5,TimeUnit.SECONDS));return JSONObject(JSONTokener(result.get()).nextValue().toString())
    }
    private fun geometry()=js("""(()=>{const s=document.getElementById('stage'),d=document.getElementById('screen').firstChild,v=document.getElementById('viewport');return JSON.stringify({x:parseFloat(s.style.left),y:parseFloat(s.style.top),scale:parseFloat(d.style.zoom),height:v.clientHeight,width:v.clientWidth,dpr:devicePixelRatio});})()""")
    @Test fun keyboardTargetModifierGesturesAndNativeDocumentDownload() {
        val context=instrument.targetContext;check(context.packageName=="dev.guacandroid.releasecheck")
        androidx.test.uiautomator.Configurator.getInstance().waitForIdleTimeout=500
        device.setOrientationNatural();scene=ActivityScenario.launch(MainActivity::class.java)
        try {
            scene.onActivity{model=it.model;model.select(ServerProfile("phone-feedback-fixture","Phone input test",TestEndpoint.base,"fixture-user"))}
            waitFor("Fixture discovery"){model.gateState=="none"};ui{model.login("fixture-user","fixture-password")}
            waitFor("Fixture login"){model.session!=null&&!model.busy};ui{model.open(RemoteConnection("fixture","1","Geometry desktop","rdp"))}
            waitFor("Connected display"){model.live.controller?.sessionState=="connected"};controller=model.live.controller!!
            ui{controller.configure(DesktopSettings(false,1920,1080));controller.command(JSONObject().put("type","mode").put("mode","direct"))}
            SystemClock.sleep(900)
            ui{controller.command("fill");controller.command(JSONObject().put("type","zoom").put("factor",4));controller.command(JSONObject().put("type","pan").put("x",0).put("y",-10))}
            SystemClock.sleep(500);val before=geometry();val origin=IntArray(2);ui{controller.web.getLocationOnScreen(origin)}
            val screenX=origin[0]+220;val screenY=origin[1]+240;post("reset");device.click(screenX,screenY);SystemClock.sleep(400)
            val clicks=state().getJSONArray("mouse");val clicked=(0 until clicks.length()).map{clicks.getJSONArray(it)}.lastOrNull{it.getInt(2) and 1 != 0}
            assertNotNull("Direct tap did not reach the synthetic remote",clicked);val targetY=clicked!!.getDouble(1)
            ui{controller.keyboard()};waitFor("Keyboard resized viewport"){geometry().getDouble("height")<before.getDouble("height")-80}
            waitFor("Keyboard settled and click fallback centered"){val g=geometry();kotlin.math.abs(g.getDouble("y")+targetY*g.getDouble("scale")-g.getDouble("height")/2)<1}
            val after=geometry();val y=after.getDouble("y")+targetY*after.getDouble("scale")
            assertEquals("Explicit click fallback must center, not edge-follow",after.getDouble("height")/2,y,1.0);assertTrue("Typing aid must never zoom out",after.getDouble("scale")>=before.getDouble("scale")-0.001)
            post("reset")
            ui{
                val connection=controller.ime.onCreateInputConnection(android.view.inputmethod.EditorInfo())
                connection.commitText("long synthetic text ".repeat(30)+"\nsecond line\nthird line",1)
                for(key in listOf(0xFF51,0xFF53,0xFF52,0xFF54))controller.command(JSONObject().put("type","key").put("key",key))
            }
            SystemClock.sleep(500) // Moving rendered caret behavior is tested separately, never inferred from sent text.
            ui{controller.command(JSONObject().put("type","pan").put("x",0).put("y",1))};assertTrue(geometry().getDouble("y")<after.getDouble("y"))
            device.pressBack();SystemClock.sleep(500);device.setOrientationLeft();SystemClock.sleep(700);device.setOrientationNatural();SystemClock.sleep(700)
            assertEquals(1,state().getInt("opens"));assertEquals(1,state().getInt("active"))
            device.findObject(By.desc("Session controls")).click();device.findObject(By.text("Keys")).click();post("reset")
            waitFor("Keys panel attached after rotation"){device.hasObject(By.text("Ctrl"))}
            device.findObject(By.text("Ctrl")).click();waitFor("Ordinary modifier tap"){state().getJSONArray("keys").length()==2}
            assertFalse(device.hasObject(By.text("Held: Ctrl")))
            val cancelledStart=state().getJSONArray("keys").length();val bounds=device.findObject(By.text("Ctrl")).visibleBounds
            device.swipe(bounds.centerX(),bounds.centerY(),1,bounds.centerY(),5);SystemClock.sleep(600)
            assertEquals("Cancelled press emitted key input",cancelledStart,state().getJSONArray("keys").length())
            device.findObject(By.text("Ctrl")).longClick();waitFor("Modifier latch"){device.hasObject(By.text("Held: Ctrl"))}
            device.findObject(By.text("Alt")).longClick();waitFor("Modifier combination"){device.hasObject(By.text("Held: Ctrl + Alt"))}
            device.findObject(By.text("Ctrl")).click();device.findObject(By.text("Alt")).click();waitFor("Modifiers released"){device.hasObject(By.text("No modifiers held"))}
            device.findObject(By.text("Close")).click()
            post("file");waitFor("Server download offer"){controller.files.offerId!=0}
            assertTrue(controller.files.offerName.startsWith("guacandroid-fixture-"));assertFalse(controller.files.offerName.contains('/'))
            device.findObject(By.text("Download ready · open Session controls")).click()
            val saveButton=By.text("Save download")
                        repeat(8){
                if(android.os.Build.VERSION.SDK_INT>=33)instrument.uiAutomation.clearCache()
                val button=device.findObject(saveButton)
                if(button==null||button.visibleBounds.height()<30){
                    val region=device.findObject(By.scrollable(true))?.visibleBounds
                    if(region!=null)device.swipe(region.centerX(),region.top+region.height()*8/10,region.centerX(),region.top+region.height()*2/10,25)
                    SystemClock.sleep(250)
                }
            }
            waitFor("Save download control"){device.hasObject(saveButton)};device.findObject(saveButton).click()
            waitFor("Android save document picker"){device.hasObject(By.pkg("com.google.android.documentsui"))||device.hasObject(By.pkg("com.android.documentsui"))}
            val save=By.text("SAVE");waitFor("Save document action"){device.hasObject(save)};device.findObject(save).click()
            transfer("download"){controller.files.message.startsWith("Download saved")}
            assertEquals(2L*1024*1024,controller.files.bytes);assertEquals(2*1024*1024,state().getInt("fileBytes"))
            val name=state().getString("fileName")
            // The picker defaults to Downloads in the disposable test profile. Verify actual bytes.
            val bytes=device.executeShellCommand("sha256sum /sdcard/Download/$name").substringBefore(' ')
            val digest=java.security.MessageDigest.getInstance("SHA-256");val chunk=ByteArray(4096)
            for(offset in 0 until 2*1024*1024 step 4096){for(i in chunk.indices)chunk[i]=((offset+i)%251).toByte();digest.update(chunk)}
            assertEquals(digest.digest().joinToString(""){"%02x".format(it)},bytes)
            post("filesystem");waitFor("Advertised stock filesystem object"){controller.files.systems.isNotEmpty()}
            ui{controller.files.browse(controller.files.systems.first().id)};waitFor("Directory listing"){controller.files.directory=="/"}
            val upload=By.text("Upload document here")
            repeat(6){
                if(android.os.Build.VERSION.SDK_INT>=33)instrument.uiAutomation.clearCache()
                val button=device.findObject(upload)
                if(button==null||button.visibleBounds.height()<30){
                    val region=device.findObject(By.scrollable(true))?.visibleBounds
                    if(region!=null)device.swipe(region.centerX(),region.top+region.height()*8/10,region.centerX(),region.top+region.height()*2/10,25)
                    SystemClock.sleep(250)
                }
            }
            waitFor("Upload action"){device.hasObject(upload)};device.findObject(upload).click()
            waitFor("Saved synthetic document in picker"){device.hasObject(By.text(name))};device.findObject(By.text(name)).click()
            transfer("upload"){state().getString("uploadHash").isNotEmpty()}
            assertEquals(2*1024*1024,state().getInt("uploadBytes"));assertEquals(bytes,state().getString("uploadHash"))
            waitFor("Native upload cleanup"){!controller.files.busy}
            ui{controller.files.upload(android.net.Uri.parse("content://invalid.example/no-user-choice"))}
            assertFalse("Upload without a pending picker choice must be ignored",controller.files.busy)
            device.executeShellCommand("rm /sdcard/Download/$name")
            post("file");waitFor("Second file offered"){controller.files.offerId!=0}
            ui{controller.files.save(null,0)};assertTrue("Stale picker cancellation affected a new offer",controller.files.offerId!=0)
            ui{controller.files.cancel()};waitFor("Download cancellation reached peer"){state().getBoolean("fileCancelled")}
        } finally {
            ui{if(::model.isInitialized)model.logout()};SystemClock.sleep(300);scene.close();device.unfreezeRotation()
        }
    }
}
