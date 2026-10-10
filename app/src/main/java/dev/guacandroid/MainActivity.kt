package dev.guacandroid

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    internal val model: AppModel get() = (application as GuacApplication).account
    var activeRemote: RemoteController? = null
    private var sessionBars: Boolean? = null
    fun setSessionBars(visible: Boolean?) { sessionBars=visible; applySessionBars() }
    private fun applySessionBars() {
        val bars=androidx.core.view.WindowCompat.getInsetsController(window,window.decorView)
        bars.systemBarsBehavior=androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if(sessionBars==false)bars.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars() or androidx.core.view.WindowInsetsCompat.Type.navigationBars())
        else bars.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).apply {
            isAppearanceLightStatusBars=false
            isAppearanceLightNavigationBars=false
        }
        setContent {GuacTheme {Surface(Modifier.fillMaxSize()) {App(this,model)}}}
        if(BuildConfig.DEBUG) android.util.Log.i("GuacAndroid", "Application opened; sensitive diagnostics disabled")
    }
    override fun onResume() {super.onResume();model.resumeCloudflare()}
    override fun onWindowFocusChanged(hasFocus: Boolean) {super.onWindowFocusChanged(hasFocus);if(!hasFocus)activeRemote?.release() else if(sessionBars!=null)applySessionBars()}
    override fun onStop() {activeRemote?.interrupt();window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);super.onStop()}
    override fun onDestroy() {
        // A destroyed window cannot retain its renderer. Keep the account, close only this desktop,
        // and never silently create a replacement tunnel if Android replaces the Activity.
        if(model.remote!=null) {
            val closing=model.beginWindowClose()
            val controller=activeRemote
            if(controller==null)model.finishWindowClose(closing)
            else controller.dispose{model.finishWindowClose(closing)}
        } else activeRemote?.dispose()
        activeRemote=null
        if(BuildConfig.DEBUG) android.util.Log.i("GuacAndroid", "Activity destroyed; changingConfiguration=$isChangingConfigurations")
        super.onDestroy()
    }
}

@androidx.compose.runtime.Composable
fun GuacTheme(content:@androidx.compose.runtime.Composable ()->Unit) {
    MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xFF7BDBC1),onPrimary=Color(0xFF00382D),
        primaryContainer=Color(0xFF23463E),onPrimaryContainer=Color(0xFF9CF4D7),
        background=Color(0xFF10191C),surface=Color(0xFF172327),surfaceVariant=Color(0xFF26373B),
        surfaceContainer=Color(0xFF172327),surfaceContainerHigh=Color(0xFF203035),
        surfaceContainerHighest=Color(0xFF26373B),surfaceContainerLow=Color(0xFF142024),surfaceContainerLowest=Color(0xFF10191C)),content=content)
}
