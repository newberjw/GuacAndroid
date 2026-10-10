package dev.guacandroid

import android.app.Application
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

/** External harness force-stops/relaunches the actual app between stages. Synthetic account only. */
class RestartPasswordTest {
    @Test fun prepareOrClean() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".releasecheck"))
        val profile=ServerProfile("password-restart-fixture","Restart fixture",TestEndpoint.base,"fixture-user")
        val store=ProfileStore(context.applicationContext as Application)
        val passwords=SavedPasswordStore(context)
        val phase=InstrumentationRegistry.getArguments().getString("maintenancePhase")
        check(phase in setOf("seed","cleanup")){"Specify maintenancePhase=seed or cleanup"}
        if(phase=="seed") {
            store.write(store.read().filterNot{it.id==profile.id}+profile);store.selectedId=profile.id
            assertTrue(passwords.save(profile,"fixture-password",passwords.revision(profile)))
            assertEquals(profile.id,store.selectedId)
            assertTrue(store.read().any{it.id==profile.id})
            // Flush the test setup before the external harness kills the process.
            assertTrue(context.getSharedPreferences("servers",0).edit().commit())
        } else {
            passwords.remove(profile);store.write(store.read().filterNot{it.id==profile.id});if(store.selectedId==profile.id)store.selectedId=null
        }
    }
}
