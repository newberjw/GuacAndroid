package dev.guacandroid

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.*
import org.junit.Test

/** Real Android intent/chooser dispatch with a reserved invalid hostname, not an IdP login. */
class GatewayBrowserTest {
    @Test fun installedHttpsBrowserAndChooserCanBeOpenedWithoutAccountSecrets(){
        val instrument=InstrumentationRegistry.getInstrumentation();val context=instrument.targetContext
        check(context.packageName.endsWith(".releasecheck"));val device=UiDevice.getInstance(instrument)
        val scenario=ActivityScenario.launch(MainActivity::class.java)
        val intent=Intent(Intent.ACTION_VIEW,Uri.parse("https://example.invalid/")).addCategory(Intent.CATEGORY_BROWSABLE)
        val available=context.packageManager.queryIntentActivities(intent,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY).size
        try{
            if(available==0){scenario.onActivity{assertThrows(android.content.ActivityNotFoundException::class.java){openSignInBrowser(it,"https://example.invalid/",true)}}}
            else{
                scenario.onActivity{openSignInBrowser(it,"https://example.invalid/",true)}
                val end=SystemClock.elapsedRealtime()+6000
                while(SystemClock.elapsedRealtime()<end&&device.currentPackageName==context.packageName)SystemClock.sleep(100)
                assertNotEquals("System chooser/browser must actually foreground",context.packageName,device.currentPackageName)
                device.pressBack();SystemClock.sleep(300)
            }
            instrument.sendStatus(0,android.os.Bundle().apply{putString("httpsBrowserHandlers",available.toString());putString("browserEvidence",if(available==0)"No browser: correctly rejected" else "Actual Android chooser/browser foreground; no IdP authentication attempted")})
        }finally{scenario.close()}
    }
}
