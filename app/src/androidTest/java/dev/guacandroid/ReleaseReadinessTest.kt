package dev.guacandroid

import android.content.pm.ApplicationInfo
import android.os.SystemClock
import android.security.NetworkSecurityPolicy
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.URL

/** Screenshots contain only synthetic profiles/desktop content. Never selects stored user profiles. */
class ReleaseReadinessTest {
    private val instrument=InstrumentationRegistry.getInstrumentation()
    private val context get()=instrument.targetContext
    private val device=UiDevice.getInstance(instrument)
    private lateinit var scenario:ActivityScenario<MainActivity>
    private lateinit var model:AppModel
    private val output get()=File(context.getExternalFilesDir(null),"public-screenshots").apply{mkdirs()}
    private fun waitFor(message:String,check:()->Boolean){val end=SystemClock.elapsedRealtime()+12000;while(SystemClock.elapsedRealtime()<end){if(android.os.Build.VERSION.SDK_INT>=33)instrument.uiAutomation.clearCache();if(runCatching(check).getOrDefault(false))return;SystemClock.sleep(120)};device.takeScreenshot(File(output,"failure.png"));fail(message)}
    private fun fields():List<UiObject2>{waitFor("Profile editor fields"){device.findObjects(By.clazz("android.widget.EditText")).size==2};return device.findObjects(By.clazz("android.widget.EditText"))}
    private fun tap(text:String){
        for(i in 0..7){
            if(android.os.Build.VERSION.SDK_INT>=33)instrument.uiAutomation.clearCache()
            if(device.hasObject(By.text(text)))break
            val region=device.findObject(By.scrollable(true))?.visibleBounds?:break
            device.swipe(region.centerX(),region.top+(region.height()*.8).toInt(),region.centerX(),region.top+(region.height()*.25).toInt(),30);SystemClock.sleep(300)
        }
        waitFor("Missing $text"){device.hasObject(By.text(text))};device.findObject(By.text(text)).click();device.waitForIdle(1000);SystemClock.sleep(150);if(android.os.Build.VERSION.SDK_INT>=33)instrument.uiAutomation.clearCache()}
    private fun screenshot(name:String){SystemClock.sleep(400);assertTrue(device.takeScreenshot(File(output,"$name.png")))}
    private fun state()=URL("${TestEndpoint.base}fixture/state").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
    private fun ready(check:()->Boolean):Boolean{var value=false;scenario.onActivity{value=check()};return value}
    @Test fun releasePrivacyProfilesAboutAndSyntheticPresentation(){
        check(context.packageName.endsWith(".releasecheck")){"Presentation test requires the isolated package"}
        assertFalse("Release verification must not be debuggable",context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE!=0)
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted)
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("10.0.2.2"))
        val profiles=context.getSharedPreferences("servers",0);val previousProfiles=profiles.getString("profiles","[]");val selected=profiles.getString("selected-profile",null)
        val prefs=context.getSharedPreferences("session-controls",0);val previous=prefs.all.toMap()
        // Hide pre-existing verifier profiles only for this process; do not delete their scoped credentials.
        profiles.edit().putString("profiles","[]").remove("selected-profile").commit()
        device.setOrientationNatural();scenario=ActivityScenario.launch(MainActivity::class.java)
        try {
            scenario.onActivity{a->model=a.model;model.logout();model.save(ServerProfile("public-demo","Example Server","https://guacamole.example.com/","example-user"))}
            waitFor("Profile missing"){device.hasObject(By.text("Example Server"))};screenshot("01-server-profiles")
            tap("Edit");val fields=fields();assertEquals(2,fields.size)
            fields[0].text="Example Server Edited";tap("Save server");assertTrue(device.hasObject(By.text("Example Server Edited")));assertEquals("example-user",model.profiles.single{it.id=="public-demo"}.username)
            tap("Delete");tap("Delete");assertTrue(device.hasObject(By.text("No servers yet. Add the HTTPS address provided by your administrator.")))
            tap("Add server");val newFields=fields();newFields[0].text="Example Server";newFields[1].text="http://guacamole.example.com/";tap("Save server")
            assertTrue(device.hasObject(By.textContains("HTTPS is required")));assertFalse(device.hasObject(By.textContains("debug build")))
            newFields[1].text="https://guacamole.example.com/";tap("Save server")
            tap("About GuacAndroid · ${BuildConfig.VERSION_NAME}");assertTrue(device.hasObject(By.text("GuacAndroid ${BuildConfig.VERSION_NAME}")));screenshot("02-about")
            tap("Third-party notices");assertTrue(device.hasObject(By.textContains("GuacAndroid third-party notices")));tap("Back");tap("Close")
            // A fresh Activity reads the saved profile from disk; it does not use a saved password.
            scenario.recreate();waitFor("Profile persistence"){device.hasObject(By.text("Example Server"))}
            scenario.onActivity{a->model=a.model;model.select(ServerProfile("public-fixture","Example Server",TestEndpoint.base,"fixture-user"))}
            waitFor("TLS discovery"){ready{model.gateState=="none"}}
            scenario.onActivity{model.login("fixture-user","incorrect-fixture-password")}
            waitFor("Invalid password response"){ready{!model.busy&&model.message.contains("rejected")}}
            scenario.onActivity{model.login("fixture-user","fixture-password")}
            waitFor("Connections"){device.hasObject(By.text("Geometry desktop"))};screenshot("03-connections")
            // Hide technical fixture connection names only via genuine server-provided naming in the model.
            scenario.onActivity{model.open(RemoteConnection("fixture","1","Example Desktop","rdp"))}
            waitFor("Remote render"){state().getInt("active")==1&&device.hasObject(By.desc("Session controls"))}
            if(device.wait(Until.hasObject(By.text("Got it")),1000))tap("Got it")
            SystemClock.sleep(800);screenshot("04-remote-desktop")
            scenario.onActivity {a->val web=a.activeRemote!!.web;assertFalse(web.settings.allowFileAccess);assertFalse(web.settings.allowContentAccess);assertEquals(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW,web.settings.mixedContentMode);assertFalse(web.settings.domStorageEnabled)}
            for((tab,name) in listOf("Mouse" to "05-mouse","Keys" to "06-keys","Display" to "07-display","Session" to "08-session","Clip" to "09-clipboard")){
                waitFor("Floating control after sheet close"){device.hasObject(By.desc("Session controls"))};device.findObject(By.desc("Session controls")).click();tap(tab);screenshot(name)
                assertFalse(device.hasObject(By.textContains("Viewport Diagnostics")));tap("Close")
            }
            scenario.onActivity{File(output,"release-diagnostics.txt").writeText(it.activeRemote!!.diagnostics())}
            device.pressBack();tap("Cancel");assertEquals(1,state().getInt("active"))
            device.pressBack();tap("Disconnect");waitFor("Disconnect to computers"){device.hasObject(By.text("Geometry desktop"))}
            val logouts=state().getInt("logouts");tap("Log out");waitFor("Logout revocation"){state().getInt("logouts")==logouts+1}
            // Explicit unsupported challenge is handled by the API test; this screen covers unreachable login.
            scenario.onActivity{model.select(ServerProfile("unreachable","Unavailable server","https://guacamole.invalid/",""))}
            waitFor("Unreachable server state"){ready{model.gateState=="error"&&model.message.isNotBlank()}}
            File(output,"results.txt").writeText("PASS: non-debuggable release check; HTTPS-only; safe WebView settings; profile create/edit/delete/recreation persistence; invalid URL; About/licenses; incorrect credentials; TLS fixture login; unreachable host; controls screenshots; cancel disconnect; authenticated disconnect; explicit token revocation. Synthetic demonstration content, not a real desktop or stock-server compatibility proof.\n")
        } finally {
            scenario.onActivity{if(::model.isInitialized)model.logout()};SystemClock.sleep(250);scenario.close();device.setOrientationNatural();device.unfreezeRotation()
            profiles.edit().putString("profiles",previousProfiles).putString("selected-profile",selected).commit()
            prefs.edit().clear().apply{previous.forEach{(k,v)->when(v){is String->putString(k,v);is Int->putInt(k,v);is Float->putFloat(k,v);is Boolean->putBoolean(k,v);is Long->putLong(k,v)}}}.commit()
        }
    }
}
