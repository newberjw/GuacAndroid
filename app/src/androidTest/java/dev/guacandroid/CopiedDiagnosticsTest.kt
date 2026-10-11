package dev.guacandroid

import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import java.io.File

/** Development-only capture of the app's explicitly copied, sanitized diagnostics. */
class CopiedDiagnosticsTest {
    @Test fun captureAppDiagnosticsOnly() {
        val instrument=InstrumentationRegistry.getInstrumentation()
        val context=instrument.targetContext
        check(context.packageName.endsWith(".releasecheck"))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            SystemClock.sleep(800)
            scenario.onActivity { activity ->
                val clipboard=activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                // Emulator host clipboard integration may replace the label; accept only the expected diagnostics prefix.
                val text=clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                check(text.startsWith("GuacAndroid ") && text.length<32768)
                File(context.getExternalFilesDir(null),"copied-session-diagnostics.txt").writeText(text)
            }
        }
    }
}
