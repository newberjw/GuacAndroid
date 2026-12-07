package dev.guacandroid

import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.URL

/** Runs against real Android window/font overrides, not screenshot-sized mocks.
 * Only the separate verifier, intercepted provider, and disposable protocol fixture are used. */
class AdaptiveLayoutTest {
    private val instrument=InstrumentationRegistry.getInstrumentation()
    private val context=instrument.targetContext
    private val device=UiDevice.getInstance(instrument)
    private fun ui(f:()->Unit)=instrument.runOnMainSync(f)
    private fun waitFor(message:String,f:()->Boolean){val end=SystemClock.elapsedRealtime()+18000;while(SystemClock.elapsedRealtime()<end){if(runCatching(f).getOrDefault(false))return;SystemClock.sleep(80)};fail(message)}
    private fun keyboardGuide(){
        if(device.hasObject(By.pkg("com.google.android.inputmethod.latin").text("Try out your stylus"))){
            device.findObject(By.pkg("com.google.android.inputmethod.latin").text("Cancel"))?.click()
            instrument.sendStatus(0,android.os.Bundle().apply{putString("keyboardGuide","Dismissed Gboard tutorial with Cancel; no keyboard settings changed")})
            SystemClock.sleep(400)
        }
    }
    private fun find(label:String,exact:Boolean=false):UiObject2 {
        android.util.Log.i("GuacLayoutTest","Find fixture control: $label")
        device.waitForIdle(250)
        keyboardGuide()
        if(android.os.Build.VERSION.SDK_INT>=33)instrument.uiAutomation.clearCache()
        val selector=if(exact)By.text(label)else By.textContains(label)
        fun present()=device.findObject(By.text(label))?:device.findObject(By.desc(label))?:if(exact)null else device.findObject(selector)
        if(present()==null) {
            device.wait(Until.hasObject(selector),150)
            var count=device.findObjects(By.pkg(context.packageName).scrollable(true)).size
            // A new Dialog has its own asynchronously attached window. Do not call a
            // blank transitional activity tree an inaccessible control.
            if(count==0&&present()==null){
                val attachDeadline=SystemClock.elapsedRealtime()+3000
                while(count==0&&present()==null&&SystemClock.elapsedRealtime()<attachDeadline){
                    SystemClock.sleep(80)
                    if(android.os.Build.VERSION.SDK_INT>=33)instrument.uiAutomation.clearCache()
                    count=device.findObjects(By.pkg(context.packageName).scrollable(true)).size
                }
            }
            if(present()==null&&count>0){
                for(direction in if(label in setOf("Mouse","Keys","Display","Session","Clip"))listOf(Direction.UP,Direction.DOWN) else listOf(Direction.DOWN,Direction.UP)) {
                    for(step in 0..35){
                        if(present()!=null)break
                        val scroller=device.findObjects(By.pkg(context.packageName).scrollable(true)).lastOrNull()?:break
                        val b=scroller.visibleBounds;val top=b.top+b.height()/5;val bottom=b.bottom-b.height()/5
                        assertTrue("Scroll gesture injection",device.swipe(b.right-8,if(direction==Direction.UP)top else bottom,b.right-8,if(direction==Direction.UP)bottom else top,24))
                        SystemClock.sleep(180)
                        if(android.os.Build.VERSION.SDK_INT>=33)instrument.uiAutomation.clearCache()
                        // Search is bounded; do not infer a scroll edge from pinned controls,
                        // clipped long paragraphs, or unavailable Compose accessibility events.

                    }
                    if(present()!=null)break
                }
            }
            if(present()==null){
                // Only disposable fixture screens; protected windows remain protected/black.
                val dir=File(context.getExternalFilesDir(null),"adaptive-layout").apply{mkdirs()}
                device.takeScreenshot(dir.resolve("failure-${label.replace(Regex("[^A-Za-z]"),"")}.png"))
                val dump=java.io.ByteArrayOutputStream();device.dumpWindowHierarchy(dump)
                dir.resolve("failure-fixture.xml").writeText(dump.toString("UTF-8").replace("fixture-user","[synthetic]").replace("fixture-password","[synthetic]"))
                fail("Reachable: $label (scroll containers=$count)")
            }
        }
        val objectUi=present()?:device.wait(Until.findObject(selector),1200)?:throw AssertionError("Missing: $label")
        val bounds=objectUi.visibleBounds
        assertTrue("Visible action: $label",bounds.width()>0&&bounds.height()>0)
        assertTrue("Horizontal bounds: $label",bounds.left>=0&&bounds.right<=device.displayWidth)
        return objectUi
    }
    private fun click(label:String){find(label,true).click();SystemClock.sleep(200)}
    private fun field(label:String,value:String){find(label);val fields=device.findObjects(By.pkg(context.packageName).clazz("android.widget.EditText"));val target=fields.firstOrNull{it.findObject(By.text(label))!=null}?:throw AssertionError("Editable field: $label");target.click();target.text=value;SystemClock.sleep(700);keyboardGuide()}
    private fun hideIme(scene:ActivityScenario<MainActivity>){var shown=false;scene.onActivity{shown=android.view.inspector.WindowInspector.getGlobalWindowViews().any{v->androidx.core.view.ViewCompat.getRootWindowInsets(v)?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())==true}};if(shown){device.pressBack();SystemClock.sleep(350)}}
    private fun record(scene:ActivityScenario<MainActivity>,name:String){
        val j=JSONObject().put("case",InstrumentationRegistry.getArguments().getString("layoutCase","current"))
        scene.onActivity{a->val d=a.resources.displayMetrics;val c=a.resources.configuration;val v=a.window.decorView
            j.put("windowWidthDp",v.width/d.density).put("windowHeightDp",v.height/d.density).put("configurationWidthDp",c.screenWidthDp)
                .put("configurationHeightDp",c.screenHeightDp).put("density",d.density).put("fontScale",c.fontScale)}
        File(context.getExternalFilesDir(null),"adaptive-layout").apply{mkdirs()}.resolve("$name.json").writeText(j.toString())
    }
    private fun render(scene:ActivityScenario<MainActivity>,content:@Composable ()->Unit){scene.onActivity{it.setContent{GuacTheme{Surface(Modifier.fillMaxSize()){content()}}}};SystemClock.sleep(250);device.waitForIdle(1500)}
    private fun state()=URL("${TestEndpoint.base}fixture/state").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
    private fun screenshot(name:String){
        if(InstrumentationRegistry.getArguments().getString("layoutScreenshots")=="true")
            device.takeScreenshot(File(context.getExternalFilesDir(null),"adaptive-layout").apply{mkdirs()}.resolve("$name.png"))
    }

    @Test fun credentialImeAtCurrentWindow(){
        check(context.packageName.endsWith(".releasecheck"));Configurator.getInstance().waitForIdleTimeout=300
        val scene=ActivityScenario.launch(MainActivity::class.java)
        var sent=0
        try{
            scene.onActivity{it.model.logout();it.model.backToServers()}
            render(scene){RemoteCredentialPanel("Disposable computer",listOf("username","password"),{}){sent++}}
            field("Username","fixture-user")
            // Gboard may use a non-occluding handwriting surface for ordinary text.
            // A password field exercises the actual soft-keyboard/inset path instead.
            field("Password","fixture-password")
            val windows=org.json.JSONArray()
            ui{android.view.inspector.WindowInspector.getGlobalWindowViews().forEach{v->
                val i=androidx.core.view.ViewCompat.getRootWindowInsets(v)
                windows.put(JSONObject().put("width",v.width).put("height",v.height).put("ime",i?.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())?.bottom).put("flags",(v.layoutParams as? WindowManager.LayoutParams)?.flags).put("windowFocus",v.hasWindowFocus()).put("focusClass",v.findFocus()?.javaClass?.simpleName).put("imeVisible",i?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())))}}
            instrument.sendStatus(0,android.os.Bundle().apply{putString("credentialWindowGeometry",windows.toString())})
            if(InstrumentationRegistry.getArguments().getString("requireIme")=="true"){
                screenshot("credential-keyboard-protected")
                // Disposable credentials only. Record public IME action labels, never editor/candidate text.
                val actions=device.findObjects(By.pkg("com.google.android.inputmethod.latin").clickable(true)).mapNotNull{it.contentDescription?.takeIf{d->d.length<80&&d.contains("keyboard",true)}}.distinct()
                instrument.sendStatus(0,android.os.Bundle().apply{putString("imeKeyboardActions",actions.joinToString("; "))})
                val ime=device.executeShellCommand("dumpsys input_method").lineSequence().filter{it.contains("mInputShown=")||it.contains("mShowRequested=")||it.contains("mImeWindowVis=")||it.contains("mCurFocusedWindow=")}.take(12).joinToString("; ")
                instrument.sendStatus(0,android.os.Bundle().apply{putString("credentialImeSystem",ime);putInt("focusedEditableNodes",device.findObjects(By.pkg(context.packageName).clazz("android.widget.EditText").focused(true)).size)})
            }
            if(InstrumentationRegistry.getArguments().getString("requireIme")=="true")waitFor("Credential IME must be visibly occupying window space"){
                var visible=false
                ui{visible=android.view.inspector.WindowInspector.getGlobalWindowViews().any{v->
                    val i=androidx.core.view.ViewCompat.getRootWindowInsets(v)
                    i?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())==true&&i.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).bottom>0}}
                visible
            }
            click("Continue");assertEquals(1,sent)
        }finally{scene.close()}
    }

    @Test fun formsAndDialogsAtCurrentWindow(){
        check(context.packageName.endsWith(".releasecheck"))
        Configurator.getInstance().waitForIdleTimeout=300
        val scene=ActivityScenario.launch(MainActivity::class.java)
        lateinit var model:AppModel;scene.onActivity{model=it.model;model.logout();model.backToServers()}
        val profile=ServerProfile("adaptive-layout-fixture","Layout fixture",TestEndpoint.base,"fixture-user")
        val gateway=GatewayFixture();lateinit var gatewayModel:AppModel
        ui{gatewayModel=AppModel(context.applicationContext as android.app.Application,gateway.provider);gatewayModel.backToServers();model.save(profile)}
        try{
            record(scene,"forms")
            find("Your servers");find("Add server");find("Connect");find("Edit");find("Delete")
            assertFalse("Ordinary profiles do not need Cloudflare actions",device.hasObject(By.text("Forget Cloudflare sign-in")))
            var saved:ServerProfile?=null;var cancelled=false
            render(scene){ProfileEditor(profile,{cancelled=true}){saved=it}}
            screenshot("synthetic-profile-editor") // No password or gateway request; FLAG_SECURE is never disabled for evidence.
            find("Display name");find("Guacamole base URL");click("Save server");assertEquals(profile,saved)
            click("How your data is handled");click("Close");click("Cancel");assertTrue(cancelled)
            render(scene){AboutPanel(context){cancelled=true}};find("Third-party notices");find("Runtime library notices");click("Close")

            scene.onActivity{it.setContent{GuacTheme{Surface(Modifier.fillMaxSize()){App(it,model)}}};model.select(profile)}
            waitFor("Plain gateway discovery"){model.gateState=="none"};find("Guacamole account")
            scene.onActivity{assertTrue("Login screenshot protection",it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE!=0)}
            find("Guacamole username");field("Password","fixture-password")
            find("Show").click();find("Hide").click()
            // Explicit IME dismissal leaves all form actions reachable at 200% font size.
            hideIme(scene);find("Remember password on this device")
            click("Sign in");waitFor("Sign-in primary action"){model.session!=null&&!model.busy};assertEquals("fixture-user",model.selected?.username)
            ui{model.logout();model.select(profile)};try{waitFor("Return to account screen"){model.gateState=="none"}}catch(e:AssertionError){instrument.sendStatus(0,android.os.Bundle().apply{putString("fixtureAccountRecovery", "state=${model.gateState}; category=${model.gatewayFailureCategory}; busy=${model.busy}; account=${model.session!=null}; message=${model.message}")});throw e};find("Copy sign-in diagnostics")
            click("How your data is handled");click("Close");click("Back to servers");assertNull(model.selected)

            scene.onActivity{it.setContent{GuacTheme{Surface(Modifier.fillMaxSize()){App(it,gatewayModel)}}};gatewayModel.select(gateway.profile)}
            waitFor("Controlled Cloudflare discovery"){gatewayModel.gateState=="required"}
            find("Continue in browser");click("Trouble signing in?");find("Hide sign-in help")
            ui{gatewayModel.signInCloudflare{throw android.content.ActivityNotFoundException()}}
            find("Reopen browser request");find("Choose another browser");find("Check browser sign-in")
            click("Check browser sign-in");waitFor("Retryable handoff"){!gatewayModel.collectingGateway&&gatewayModel.gateState=="waiting"}
            find("Start a new request");click("Cancel browser sign-in");find("Continue in browser")
            click("Copy sign-in diagnostics");click("Back to servers")

            var submitted=0;var remoteCancelled=false
            render(scene){RemoteCredentialPanel("Disposable computer",listOf("username","password"),{remoteCancelled=true}){submitted++;assertEquals(2,it.size)}}
            find("Remote sign-in");field("Username","fixture-user");field("Password","fixture-password");hideIme(scene)
            click("Continue");assertEquals(1,submitted);click("Continue");assertEquals("No duplicate submission",1,submitted)
            click("Cancel connection");assertTrue(remoteCancelled)
            render(scene){DesktopSizePanel(DesktopSettings(false,1920,1080),{cancelled=true}){}}
            find("1920 × 1080");find("Width in pixels");find("Height in pixels");find("Apply");click("Cancel")
            render(scene){SessionConfirmation("Disconnect?","Disconnect keeps the account signed in.","Disconnect",{cancelled=true}){}}
            find("Disconnect");click("Cancel")
        }finally{ui{gatewayModel.backToServers();gatewayModel.forgetCloudflare(gateway.profile);model.logout();model.delete(profile)};scene.close()}
    }

    @Test fun liveSessionPanelsAtCurrentWindow(){
        check(context.packageName.endsWith(".releasecheck"))
        Configurator.getInstance().waitForIdleTimeout=300
        val prefs=context.getSharedPreferences("session-controls",0);val before=prefs.all.toMap()
        val scene=ActivityScenario.launch(MainActivity::class.java);lateinit var model:AppModel
        try{
            scene.onActivity{model=it.model;model.logout();model.select(ServerProfile("adaptive-live-fixture","Layout live",TestEndpoint.base,"fixture-user"))}
            waitFor("Discovery"){model.gateState=="none"};ui{model.login("fixture-user","fixture-password")}
            waitFor("Account"){model.session!=null&&!model.busy};find("Connections");find("Refresh");find("Log out")
            ui{model.open(RemoteConnection("fixture","1","Layout desktop","rdp"))};waitFor("Connected"){model.live.controller?.sessionState=="connected"}
            val controller=model.live.controller!!;val account=model.session;record(scene,"remote")
            fun menu(){waitFor("Floating controls"){device.hasObject(By.desc("Session controls"))};device.findObject(By.desc("Session controls")).click();find("Close")}
            menu();click("Mouse");screenshot("synthetic-mouse-panel");find("Trackpad");find("Direct Touch");find("Pan");click("Left Click");find("Drag Lock")
            click("Keys");find("Ctrl");find("Alt");find("Tab");find("↑");find("←");find("→");find("↓");find("Ctrl+Alt+Delete")
            click("Display");click("Fit Screen");click("Fill Height");click("Actual Size");find("Zoom +")
            click("Choose Resolution");find("Apply");click("Cancel")
            find("Zoom on keyboard open");find("Restore view on keyboard close");click("Advanced / Experimental · Off");find("Experimental caret following")
            click("Session");find("Disconnect");click("Copy Diagnostics");find("Remote Audio");find("Files")
            click("Clip");find("Paste to remote");find("Copy from remote")
            click("Close");val prior=state();val origin=IntArray(2);var w=0;var h=0
            ui{controller.web.getLocationOnScreen(origin);w=controller.web.width;h=controller.web.height}
            device.swipe(origin[0]+w/3,origin[1]+h/2,origin[0]+w/2,origin[1]+h/2,20)
            waitFor("Pointer input"){state().getJSONArray("mouse").length()>prior.getJSONArray("mouse").length()}
            ui{controller.keyboard()};SystemClock.sleep(500);device.pressKeyCode(android.view.KeyEvent.KEYCODE_A)
            waitFor("External key input"){state().getJSONArray("keys").length()>prior.getJSONArray("keys").length()}
            assertSame(account,model.session);assertSame(controller,model.live.controller)
            ui{controller.hideKeyboard()};SystemClock.sleep(250);menu();click("Session");click("Disconnect");click("Disconnect")
            waitFor("Authenticated Connections"){model.remote==null&&!model.remoteClosing};assertSame(account,model.session);find("Connections")
            ui{model.open(RemoteConnection("fixture","1","Layout desktop","rdp"))};waitFor("Reopen before controlled loss"){model.live.controller?.sessionState=="connected"}
            (URL("${TestEndpoint.base}fixture/drop").openConnection() as java.net.HttpURLConnection).apply{requestMethod="POST";connectTimeout=3000;readTimeout=3000}.inputStream.close()
            waitFor("Visible loss state"){model.live.controller?.sessionState in setOf("error","disconnected")}
            find("Back to connections");click("Back to connections");waitFor("Loss recovery keeps account"){model.remote==null&&!model.remoteClosing};assertSame(account,model.session)
            record(scene,"completed")
        }finally{
            ui{model.logout();val e=prefs.edit().clear();for((k,v)in before)when(v){is Boolean->e.putBoolean(k,v);is Float->e.putFloat(k,v);is Int->e.putInt(k,v);is Long->e.putLong(k,v);is String->e.putString(k,v)};e.commit()}
            scene.close()
        }
    }
}
