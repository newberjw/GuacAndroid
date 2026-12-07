package dev.guacandroid

import android.app.Application
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit

class GatewayLifecycleTest {
    @org.junit.Test fun metadataHeadRecoversFromAClosedPooledConnection(){
        val provider=CloudflareAccess()
        val server=ServerAddress.parse(TestEndpoint.base,false)
        fun count()=java.net.URL("${TestEndpoint.base}fixture/discovery-count").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{org.json.JSONObject(it.readText()).getInt("heads")}
        val before=count()
        org.junit.Assert.assertNull(provider.discover(server))
        (java.net.URL("${TestEndpoint.base}fixture/discovery-close").openConnection() as java.net.HttpURLConnection).apply{requestMethod="POST";connectTimeout=3000;readTimeout=3000}.inputStream.close()
        org.junit.Assert.assertNull(provider.discover(server))
        org.junit.Assert.assertEquals("Initial HEAD, failed pooled HEAD, one recovery",before+3,count())
    }

    private val instrument=InstrumentationRegistry.getInstrumentation()
    private fun ui(f:()->Unit)=instrument.runOnMainSync(f)
    private fun waitFor(message:String,f:()->Boolean){val end=SystemClock.elapsedRealtime()+16000;while(SystemClock.elapsedRealtime()<end){var result=false;ui{result=f()};if(result)return;SystemClock.sleep(50)};fail(message)}
    @Test fun interruptedProcessRequiresFreshRequestWithoutPersistedTransferKey(){
        val app=instrument.targetContext.applicationContext as Application
        check(app.packageName.endsWith(".releasecheck"))
        val fixture=GatewayFixture();val prefs=app.getSharedPreferences("browser-handoff",0)
        prefs.edit().putString("pending-profile",fixture.profile.id).commit()
        lateinit var model:AppModel
        ui{model=AppModel(app,fixture.provider);model.backToServers();model.select(fixture.profile)}
        try{
            waitFor("Process-loss guidance"){model.gateState=="required"&&model.message.contains("previous browser request")}
            assertFalse(prefs.contains("pending-profile"));assertFalse(model.collectingGateway)
            var fresh="";ui{model.signInCloudflare{fresh=it}}
            assertTrue(fresh.isNotEmpty());assertEquals(setOf("pending-profile"),prefs.all.keys)
            assertFalse("Private transfer key/request URL must not be persisted",prefs.all.values.any{it.toString().contains("token=")})
        }finally{ui{model.backToServers()}}
    }
    @Test fun browserFailureReopenRetryCancelFreshRequestExpiryAndScopedSuccess(){
        val app=instrument.targetContext.applicationContext as Application
        check(app.packageName.endsWith(".releasecheck"))
        val fixture=GatewayFixture();lateinit var model:AppModel
        ui{model=AppModel(app,fixture.provider);model.backToServers();model.select(fixture.profile)}
        try{
            waitFor("Verified metadata"){model.gateState=="required"}
            ui{model.signInCloudflare{throw android.content.ActivityNotFoundException()}}
            assertEquals("waiting",model.gateState)
            var first="";var reopened=""
            ui{model.reopenCloudflare{first=it};model.reopenCloudflare{reopened=it}}
            assertTrue(first.isNotEmpty());assertEquals(first,reopened)
            fixture.mode="blocked";ui{model.resumeCloudflare();model.resumeCloudflare()}
            assertTrue(fixture.entered.await(5,TimeUnit.SECONDS));assertEquals(1,fixture.transfers)
            fixture.release.countDown();waitFor("Retryable network failure"){!model.collectingGateway&&model.gateState=="waiting"}
            ui{model.reopenCloudflare{reopened=it}};assertEquals(first,reopened)
            fixture.mode="success";ui{model.resumeCloudflare()};waitFor("Verified application grant"){model.gateState=="ready"&&!model.collectingGateway}
            assertTrue(model.hasGatewaySignIn(fixture.profile));assertNull(model.session)
            assertFalse(model.authenticationDiagnostics().contains("gateway.example"));assertFalse(model.authenticationDiagnostics().contains("token="))
            ui{model.checkGateway(true)};waitFor("Fresh browser option"){model.gateState=="required"}
            ui{model.signInCloudflare{reopened=it};model.cancelCloudflare()}
            assertNotEquals(first,reopened);assertTrue("Cancel must preserve stored grant",model.hasGatewaySignIn(fixture.profile))
            ui{model.signInCloudflare{first=it}};fixture.clock+=TimeUnit.MINUTES.toNanos(6)
            ui{model.expireBrowserAttempt()};assertEquals("required",model.gateState)
            fixture.mode="mismatch";ui{model.signInCloudflare{reopened=it};model.resumeCloudflare()}
            waitFor("Mismatched token rejected"){model.gateState=="required"&&!model.collectingGateway};assertNull(model.session)
            fixture.mode="invalid";ui{model.signInCloudflare{};model.resumeCloudflare()}
            waitFor("Invalid encrypted response rejected"){model.gateState=="required"&&!model.collectingGateway}
            fixture.mode="late";ui{model.signInCloudflare{};model.resumeCloudflare()}
            waitFor("Deadline also applies after delayed key retrieval"){model.gateState=="required"&&!model.collectingGateway}
            fixture.mode="blocked";fixture.entered=java.util.concurrent.CountDownLatch(1);fixture.release=java.util.concurrent.CountDownLatch(1)
            ui{model.signInCloudflare{};model.resumeCloudflare()};assertTrue(fixture.entered.await(5,TimeUnit.SECONDS))
            ui{model.backToServers()};fixture.release.countDown();SystemClock.sleep(250)
            assertNull(model.selected);assertEquals("none",model.gateState);assertFalse(model.collectingGateway)
            fixture.mode="unsupported";ui{model.select(fixture.profile)};waitFor("Unsupported gateway"){model.gateState=="error"}
        }finally{fixture.release.countDown();ui{model.backToServers();model.forgetCloudflare(fixture.profile)}}
    }
}
