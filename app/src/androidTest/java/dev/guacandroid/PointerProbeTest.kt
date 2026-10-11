package dev.guacandroid

import android.content.Intent
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.junit.Test
import java.io.File

/** Manual live-session investigation: pointer movement only, never clicks or key input. */
class PointerProbeTest {
    @Test fun trackpadMotionOnly() {
        val instrument=InstrumentationRegistry.getInstrumentation()
        val context=instrument.targetContext
        check(context.packageName.endsWith(".releasecheck"))
        val device=UiDevice.getInstance(instrument)
        context.startActivity(Intent().setClassName("dev.guacandroid","dev.guacandroid.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        SystemClock.sleep(1000)
        check(device.hasObject(By.desc("Session controls").pkg("dev.guacandroid"))) { "Leave the live desktop visible with controls closed and Trackpad selected." }
        fun bounds()=device.findObjects(By.clazz("android.widget.Image").pkg("dev.guacandroid")).map{it.visibleBounds.toShortString()}
        val results=mutableListOf("Before: ${bounds()}")
        val web=device.findObjects(By.clazz("android.webkit.WebView").pkg("dev.guacandroid")).first().visibleBounds
        val x=web.centerX();val y=web.centerY();val dx=web.width()/4
        repeat(3){i->
            // Long movement exceeds the official helper's tap threshold. No button is pressed.
            val sign=if(i%2==0)-1 else 1
            device.swipe(x,y,x+sign*dx,y,80)
            SystemClock.sleep(600)
            results+="After movement ${i+1}: ${bounds()}"
        }
        File(context.getExternalFilesDir(null),"pointer-probe.txt").writeText(results.joinToString("\n"))
    }
}
