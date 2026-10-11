package dev.guacandroid

import android.app.Application
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** External harness force-stops between phases; only this synthetic profile/password is read. */
class ProcessRecoveryTest {
    @Test fun armOrVerifyAfterForceStop(){
        val ins=InstrumentationRegistry.getInstrumentation();val ctx=ins.targetContext
        check(ctx.packageName.endsWith(".releasecheck"))
        val profile=ServerProfile("process-recovery-fixture","Process recovery fixture",TestEndpoint.base,"fixture-user")
        val store=ProfileStore(ctx.applicationContext as Application);val secrets=SavedPasswordStore(ctx)
        val previous=File(ctx.noBackupFilesDir,"process-test-selection")
        fun await(message:String,check:()->Boolean){val end=SystemClock.elapsedRealtime()+18000;while(SystemClock.elapsedRealtime()<end){if(check())return;SystemClock.sleep(100)};fail(message)}
        when(InstrumentationRegistry.getArguments().getString("maintenancePhase")){
            "arm"->{
                check(!previous.exists());previous.writeText(store.selectedId.orEmpty())
                store.write(store.read().filterNot{it.id==profile.id}+profile);store.selectedId=profile.id
                secrets.save(profile,"fixture-password",secrets.revision(profile))
                ctx.getSharedPreferences("session-controls",0).edit().putFloat("scroll-speed",2.25f).commit()
                val scenario=ActivityScenario.launch(MainActivity::class.java);lateinit var model:AppModel
                scenario.onActivity{model=it.model};await("Saved login"){model.session!=null&&!model.busy}
                scenario.onActivity{model.open(RemoteConnection("fixture","1","Geometry desktop","rdp"))}
                await("Ready before process termination"){model.live.controller?.sessionState=="connected"&&model.live.controller?.running==true}
                assertTrue(ctx.getSharedPreferences("session-lifetime",0).getBoolean("active",false))
                // Do not call logout or close: the external harness now terminates the process.
            }
            "verify"->{
                val scenario=ActivityScenario.launch(MainActivity::class.java);lateinit var model:AppModel
                try {
                    scenario.onActivity{model=it.model};await("Automatic login after real process death"){model.session!=null&&!model.busy}
                    assertTrue(model.live.previousProcessEnded);assertNull(model.remote);assertNull(model.live.controller);assertFalse(model.live.serviceWanted)
                    assertTrue(UiDevice.getInstance(ins).hasObject(By.text("Connections")))
                    assertTrue(UiDevice.getInstance(ins).hasObject(By.textStartsWith("The previous remote connection ended")))
                    assertEquals(2.25f,ctx.getSharedPreferences("session-controls",0).getFloat("scroll-speed",0f))
                    assertTrue(secrets.automaticAllowed(profile))
                }finally{
                    scenario.onActivity{model.logout()};SystemClock.sleep(300);scenario.close()
                    secrets.remove(profile);store.write(store.read().filterNot{it.id==profile.id});store.selectedId=previous.readText().ifEmpty{null};previous.delete()
                    ctx.getSharedPreferences("session-controls",0).edit().remove("scroll-speed").commit()
                }
            }
            else->error("Specify maintenancePhase=arm or verify")
        }
    }
}
