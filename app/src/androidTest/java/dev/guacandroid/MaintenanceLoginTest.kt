package dev.guacandroid

import android.os.SystemClock
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

class MaintenanceLoginTest {
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private fun post(mode:String){(URL("${TestEndpoint.base}fixture/auth-mode/$mode").openConnection() as HttpURLConnection).apply{requestMethod="POST";connectTimeout=3000;readTimeout=3000}.inputStream.close()}
    private fun state()=URL("${TestEndpoint.base}fixture/state").openConnection().apply{connectTimeout=3000;readTimeout=3000}.getInputStream().bufferedReader().use{JSONObject(it.readText())}
    private fun await(test:()->Boolean){val end=SystemClock.elapsedRealtime()+15000;while(SystemClock.elapsedRealtime()<end){if(test())return;SystemClock.sleep(100)};fail("Login state did not settle")}
    @Test fun backCancelsDuplicateSubmissionsAndRevokesTheLateAccount(){
        check(context.packageName.endsWith(".releasecheck"))
        val scene=ActivityScenario.launch(MainActivity::class.java);lateinit var model:AppModel
        val profile=ServerProfile("cancel-login-fixture","Cancelled sign-in",TestEndpoint.base,"fixture-user")
        try{
            scene.onActivity{model=it.model;model.logout();model.save(profile);model.select(profile)}
            await{model.gateState=="none"};val before=state();post("delayed")
            scene.onActivity{model.chooseRememberPassword(true);model.login("fixture-user","fixture-password");model.login("fixture-user","fixture-password")}
            await{state().getInt("loginAttempts")==before.getInt("loginAttempts")+1}
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            await{model.selected==null&&!model.busy}
            await{state().getInt("logouts")==before.getInt("logouts")+1}
            assertNull(model.session);assertFalse(model.passwords.contains(profile))
            assertEquals(before.getInt("loginAttempts")+1,state().getInt("loginAttempts"))
        }finally{post("normal");scene.onActivity{model.logout();model.delete(profile)};scene.close()}
    }
    @Test fun optionalSaveAutomaticFailureLogoutForgetAndDestinationBinding() {
        check(context.packageName.endsWith(".releasecheck"))
        val scenario=ActivityScenario.launch(MainActivity::class.java)
        lateinit var model:AppModel
        var profile=ServerProfile("maintenance-login-fixture","Maintenance login",TestEndpoint.base,"fixture-user")
        fun checkModel(test:()->Boolean):Boolean{var result=false;scenario.onActivity{result=test()};return result}
        fun select(){scenario.onActivity{model.select(profile)};await{checkModel{!model.busy&&model.gateState=="none"}}}
        fun loggedIn(){await{checkModel{model.session!=null&&!model.busy}}}
        fun logout(){scenario.onActivity{model.logout()};await{checkModel{model.session==null&&!model.busy}};SystemClock.sleep(350)}
        try {
            post("normal")
            scenario.onActivity{model=it.model;model.logout();model.passwords.remove(profile);model.save(profile)}
            select();assertTrue(checkModel{!model.rememberPassword})
            val device=UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            await{device.hasObject(By.text("Remember password on this device"))}
            assertFalse(device.findObject(By.checkable(true)).isChecked)
            scenario.onActivity{assertTrue(it.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE != 0)}
            device.findObject(By.checkable(true)).click();await{checkModel{model.rememberPassword}}
            device.findObject(By.checkable(true)).click();await{checkModel{!model.rememberPassword}}
            assertFalse(model.passwords.contains(profile))
            scenario.onActivity{model.chooseRememberPassword(true);model.login("fixture-user","wrong-dummy-password")}
            await{checkModel{!model.busy&&model.message.isNotEmpty()}};assertFalse(model.passwords.contains(profile))
            scenario.onActivity{model.login("fixture-user","fixture-password")};loggedIn();assertTrue(model.passwords.contains(profile))
            logout();val count=state().getInt("logins");SystemClock.sleep(600);assertEquals(count,state().getInt("logins"));assertTrue(model.passwords.contains(profile))
            select();loggedIn();assertEquals(count+1,state().getInt("logins"));logout()
            post("unavailable");select();await{checkModel{!model.busy&&model.message.isNotEmpty()}};assertTrue(model.passwords.contains(profile));assertTrue(model.passwords.automaticAllowed(profile))
            val requests=state().getInt("loginAttempts");SystemClock.sleep(800);assertEquals(requests,state().getInt("loginAttempts"))
            post("normal");scenario.onActivity{model.signInWithSavedPassword()};loggedIn();logout()
            post("invalid");select();await{checkModel{!model.busy&&model.message.contains("Saved credentials")}};assertFalse(model.passwords.automaticAllowed(profile))
            val failures=state().getInt("loginAttempts");scenario.onActivity{model.select(profile)};SystemClock.sleep(800);assertEquals(failures,state().getInt("loginAttempts"))
            post("normal");scenario.onActivity{model.login("fixture-user","fixture-password")};loggedIn();logout()
            post("mfa");select();await{checkModel{!model.busy&&model.challenge.isNotEmpty()}};assertFalse(model.passwords.automaticAllowed(profile));assertNull(model.session)
            post("normal");scenario.onActivity{model.login("fixture-user","fixture-password")};loggedIn();logout()
            select();loggedIn();logout();scenario.onActivity{model.select(profile)};loggedIn();logout()
            scenario.onActivity{model.forgetPassword(profile)};assertFalse(model.passwords.contains(profile));select();SystemClock.sleep(500);assertNull(model.session)
            scenario.onActivity{model.chooseRememberPassword(true);model.login("fixture-user","fixture-password")};loggedIn();logout()
            val changed=profile.copy(url="https://different.example.invalid/remote/")
            scenario.onActivity{model.save(changed)};assertFalse(model.passwords.contains(profile));assertFalse(model.passwords.contains(changed))
            scenario.onActivity{model.save(profile)}
            assertTrue(model.passwords.save(profile,"fixture-password",model.passwords.revision(profile)))
            scenario.onActivity{model.delete(profile)};assertFalse(model.passwords.contains(profile))
        } finally {post("normal");scenario.onActivity{model.logout();model.delete(profile)};SystemClock.sleep(400);scenario.close()}
    }
}
