package dev.guacandroid

import android.net.Uri
import android.os.SystemClock
import android.webkit.WebResourceRequest
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class WebBoundaryTest {
    @Test fun localRendererRejectsUnexpectedResourcesAndForeignOriginBridge() {
        val i=InstrumentationRegistry.getInstrumentation();check(i.targetContext.packageName.endsWith(".releasecheck"))
        val scenario=ActivityScenario.launch(MainActivity::class.java)
        lateinit var controller:RemoteController
        try {
            scenario.onActivity { a ->
                controller=RemoteController(a,GuacamoleApi(),LoginSession(ServerAddress.parse(TestEndpoint.base),"fixture-token","fixture-user",listOf("fixture")),RemoteConnection("fixture","1","Example","rdp")){}
            }
            fun request(value:String,verb:String="GET")=object:WebResourceRequest {
                override fun getUrl()=Uri.parse(value)
                override fun isForMainFrame()=true
                override fun isRedirect()=false
                override fun hasGesture()=false
                override fun getMethod()=verb
                override fun getRequestHeaders()=emptyMap<String,String>()
            }
            i.runOnMainSync {
                val w=controller.web;val client=w.webViewClient
                val blocked=listOf("https://example.invalid/session/session.js","https://appassets.androidplatform.net.evil.invalid/session/index.html",
                    "http://appassets.androidplatform.net/session/index.html","https://appassets.androidplatform.net:444/session/index.html",
                    "https://user@appassets.androidplatform.net/session/index.html","https://appassets.androidplatform.net/session/index.html?token=fixture",
                    "https://appassets.androidplatform.net/session/../secret","file:///data/local/fixture","content://example.invalid/fixture")
                for(url in blocked){client.shouldInterceptRequest(w,request(url))!!.let{assertEquals(url,403,it.statusCode);it.data.close()};assertTrue(client.shouldOverrideUrlLoading(w,request(url)))}
                client.shouldInterceptRequest(w,request(RemoteController.PAGE,"POST"))!!.let{assertEquals(403,it.statusCode);it.data.close()}
                client.shouldInterceptRequest(w,request(RemoteController.PAGE))!!.let{assertEquals(200,it.statusCode);it.data.close()}
                assertFalse(w.settings.allowContentAccess);assertFalse(w.settings.allowFileAccess)
                assertFalse(w.settings.domStorageEnabled);assertFalse(w.isSaveEnabled)
                // Controlled local HTML with an untrusted origin; no remote URL is fetched.
                w.loadDataWithBaseURL("https://untrusted.example.invalid/","<html><body>Boundary fixture</body></html>","text/html","UTF-8",null)
            }
            SystemClock.sleep(700)
            val completed=CountDownLatch(1);var result=""
            i.runOnMainSync{controller.web.evaluateJavascript("typeof GuacBridge"){result=it;completed.countDown()}}
            assertTrue(completed.await(5,TimeUnit.SECONDS));assertEquals("\"undefined\"",result)
        } finally {i.runOnMainSync{controller.dispose()};scenario.close()}
    }
}
