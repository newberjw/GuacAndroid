package dev.guacandroid

import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Requires the private, disposable stock lab. Never accepts an arbitrary destination. */
class StockLabTest {
    private val instrument = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrument)
    private fun ui(action: () -> Unit) = instrument.runOnMainSync(action)
    private fun waitFor(message: String, predicate: () -> Boolean) {
        val until = SystemClock.elapsedRealtime() + 45000
        while (SystemClock.elapsedRealtime() < until) {
            if (predicate()) return
            SystemClock.sleep(120)
        }
        fail(message)
    }

    @Test fun accountAcrossAppUpdate() {
        val context=instrument.targetContext
        check(context.packageName=="dev.guacandroid.releasecheck")
        val phase=InstrumentationRegistry.getArguments().getString("stockUpgrade") ?: return
        val profile=ServerProfile("stock-upgrade","Upgrade lab","https://10.0.2.2:18786/guacamole/","labuser")
        val version=context.packageManager.getPackageInfo(context.packageName,0).versionName
        ActivityScenario.launch(MainActivity::class.java).use { scene ->
            lateinit var model:AppModel
            scene.onActivity { model=it.model }
            if(phase=="seed") {
                assertEquals("1.0.3",version)
                ui { model.logout();model.save(profile);model.select(profile) }
                waitFor("Old client discovery"){model.gateState=="none"}
                val password=File(context.getExternalFilesDir(null),"stock-account").readText().trim()
                ui { model.chooseRememberPassword(true);model.login(profile.username,password) }
            } else {
                require(phase=="verify")
                assertEquals("1.0.4",version)
            }
            waitFor("Stock login across update") { model.session!=null && !model.busy && model.folders.any{f->f.connections.any{it.name=="Lab RDP"}} }
            assertEquals(profile.id,model.selected?.id)
            assertTrue(model.passwords.automaticAllowed(profile))
            if(phase=="verify")ui{model.logout();model.delete(profile)}
        }
    }

    @Test fun signInOpenBothDesktopsAndReuseSavedPassword() {
        val context = instrument.targetContext
        check(context.packageName == "dev.guacandroid.releasecheck")
        val dir = context.getExternalFilesDir(null)!!
        val passiveInput = InstrumentationRegistry.getArguments().getString("passiveStockInput") == "true"
        val profile = ServerProfile("disposable-stock-lab", "Stock lab", "https://10.0.2.2:18786/guacamole/", "labuser")
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        lateinit var model: AppModel
        try {
            scenario.onActivity { activity ->
                model = activity.model
                model.logout()
                model.save(profile)
                model.forgetPassword(profile)
                model.select(profile)
            }
            waitFor("Stock gateway discovery") { model.gateState == "none" }
            ui {
                model.chooseRememberPassword(true)
                model.login(profile.username, File(dir, "stock-account").readText().trim())
            }
            waitFor("Stock authentication and listing") { model.session != null && !model.busy }
            val account = model.session
            val entries = model.folders.flatMap { it.connections }
            for (name in listOf("Lab RDP", "Lab VNC prompt")) {
                val entry = entries.single { it.name == name }
                ui { model.open(entry) }
                if (entry.protocol == "vnc") {
                    waitFor("Stock VNC password prompt") { device.hasObject(By.text("Remote sign-in")) }
                    device.findObject(By.clazz("android.widget.EditText")).text = File(dir, "stock-desktop").readText().trim()
                    device.findObject(By.text("Continue")).click()
                }
                waitFor("Stock $name first display") {
                    model.live.controller?.sessionState == "connected" && !device.hasObject(By.text("Remote sign-in"))
                }
                val controller = model.live.controller!!
                ui {
                    File(dir,"stock-${entry.protocol}-capabilities.txt").writeText(
                        controller.diagnostics().lineSequence().filter{it.startsWith("Audio:")}.joinToString("\n")+
                            "\nAdvertised filesystems=${controller.files.systems.size}\n")
                }
                assertFalse(device.hasObject(By.textStartsWith("Establishing remote")))
                if (entry.protocol == "vnc") {
                    // The passive fixture receives text only. Its host helper controls
                    // the clipboard and checks bytes without executing keyboard input.
                    ui {
                        controller.command(JSONObject().put("type", "text").put("text", if(passiveInput) "stock keyboard check" else "touch /tmp/guacandroid-input"))
                        controller.command(JSONObject().put("type", "key").put("key", 65293))
                    }
                    SystemClock.sleep(700)
                    if(InstrumentationRegistry.getArguments().getString("stockClipboard")=="true"){
                        // Paste into an already focused disposable application, not just its clipboard.
                        if(!passiveInput)ui {
                            controller.command(JSONObject().put("type","text").put("text","cat > /tmp/guacandroid-direct-paste"))
                            controller.command(JSONObject().put("type","key").put("key",65293))
                        }
                        SystemClock.sleep(400)
                        ui {controller.command(JSONObject().put("type","clipboard").put("paste","shift-insert")
                            .put("text","typing check ".repeat(80)+"\nsecond line\nthird line\n"))}
                        SystemClock.sleep(1500)
                        if(!passiveInput)ui {
                            controller.command(JSONObject().put("type","keyDown").put("key",0xFFE3))
                            controller.command(JSONObject().put("type","key").put("key",100))
                            controller.command(JSONObject().put("type","keyUp").put("key",0xFFE3))
                        }
                        SystemClock.sleep(500)
                        ui { controller.command(JSONObject().put("type","clipboard").put("text","lab-outgoing")) }
                        SystemClock.sleep(1000)
                        if(!passiveInput)ui {
                            controller.command(JSONObject().put("type","text")
                                .put("text","xclip -selection clipboard -o > /tmp/guacandroid-paste; printf lab-return | xclip -selection clipboard -i"))
                            controller.command(JSONObject().put("type","key").put("key",65293))
                        }
                        device.findObject(By.desc("Session controls")).click()
                        waitFor("Clipboard tab"){device.hasObject(By.text("Clip"))}
                        device.findObject(By.text("Clip")).click()
                        // Status also reports outgoing ACKs; it can change after an
                        // incoming clipboard event. Assert actual copy availability
                        // and the returned bytes instead of one transient caption.
                        waitFor("Clipboard from stock desktop"){
                            val copy=device.findObject(By.text("Copy from remote"))
                            if(copy?.isEnabled != true)false else {
                                copy.click();var received=false
                                ui {received=(context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.getItemAt(0)?.text?.toString()=="lab-return"}
                                received
                            }
                        }
                    }
                }
                ui { model.live.disconnect() }
                waitFor("Return to connections") { model.remote == null && !model.remoteClosing }
                assertSame(account, model.session)
            }
            ui { model.logout(); model.select(profile) }
            waitFor("Stock automatic sign-in") { model.session != null && !model.busy && model.folders.isNotEmpty() }
        } finally {
            ui { model.logout(); model.delete(profile) }
            scenario.close()
        }
    }
}
