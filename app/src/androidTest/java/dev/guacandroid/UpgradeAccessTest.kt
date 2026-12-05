package dev.guacandroid

import android.app.Application
import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** Explicit emulator-only upgrade probe. No Activity/AppModel/network or secret logging.
 * Successful reads do not write records; the normal store pauses auto-login if decryption fails. */
class UpgradeAccessTest {
    @Test fun existingCredentialsRemainDecryptable() {
        val instrument=InstrumentationRegistry.getInstrumentation()
        val args=InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("readOnlyUpgrade")=="true")
        val context=instrument.targetContext
        assertEquals("dev.guacandroid",context.packageName)
        assertEquals(args.getString("expectedVersion"),context.packageManager.getPackageInfo(context.packageName,0).versionName)
        val profiles=ProfileStore(context.applicationContext as Application).read()
        assertTrue("No existing profiles to verify",profiles.isNotEmpty())
        val store=SavedPasswordStore(context);var checked=0
        for(profile in profiles)if(store.contains(profile)) {
            val value=store.load(profile)
            assertNotNull("An existing encrypted credential could not be read",value)
            value!!.fill('\u0000');checked++
        }
        assertTrue("No existing encrypted credential to verify",checked>0)
        // Compare bytes without exporting preference values or encrypted records.
        val files=File(context.applicationInfo.dataDir,"shared_prefs").listFiles()?.filter{it.extension=="xml"}?.sortedBy{it.name}.orEmpty()
        val digest=MessageDigest.getInstance("SHA-256")
        for(file in files){digest.update(file.name.toByteArray(Charsets.UTF_8));digest.update(0);file.inputStream().use{input->val buffer=ByteArray(8192);while(true){val n=input.read(buffer);if(n<0)break;digest.update(buffer,0,n)};buffer.fill(0)}}
        val hash=digest.digest().joinToString(""){"%02x".format(it)}
        instrument.sendStatus(0,Bundle().apply{putString("upgradeProfiles",profiles.size.toString());putString("upgradeCredentials",checked.toString());putString("upgradePreferenceFiles",files.size.toString());putString("upgradePreferencesSha256",hash)})
    }
}
