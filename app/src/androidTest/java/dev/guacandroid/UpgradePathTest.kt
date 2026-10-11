package dev.guacandroid

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Runs against the exact old APK first, then the patch. No new app code is needed for seeding. */
class UpgradePathTest {
    @Test fun seedVerifyOrRestore() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        check(context.packageName=="dev.guacandroid")
        val file=File(context.noBackupFilesDir,"maintenance-upgrade-baseline.json")
        val args=InstrumentationRegistry.getArguments()
        val stores=listOf("servers","session-controls","desktop-display","guacamole-passwords-v1")
        fun snapshot()=JSONObject().also{j->stores.forEach{name->j.put(name,JSONObject(context.getSharedPreferences(name,0).all.toSortedMap()))}}
        val prefs=context.getSharedPreferences("servers",0)
        val controls=context.getSharedPreferences("session-controls",0)
        val displays=context.getSharedPreferences("desktop-display",0)
        val id="maintenance-upgrade-fixture"
        val profile=ServerProfile(id,"Upgrade fixture","https://upgrade.example.invalid/remote/","fixture-user")
        val passwords=SavedPasswordStore(context)
        when(args.getString("maintenancePhase")) {
            "cleanInterruptedFixture" -> {
                check(!file.exists())
                val current=JSONArray(prefs.getString("profiles","[]"));val kept=JSONArray()
                for(i in 0 until current.length())current.getJSONObject(i).takeIf{it.optString("id")!=id}?.let{kept.put(it)}
                prefs.edit().putString("profiles",kept.toString()).commit();displays.edit().remove(id).commit()
            }
            "seed" -> {
                assertEquals("1.0.2",context.packageManager.getPackageInfo(context.packageName,0).versionName)
                check(!file.exists()){ "An earlier upgrade check needs restoration first" }
                val original=snapshot()
                // Persist rollback before any preference mutation, using the target process UID.
                file.writeText(JSONObject().put("original",original).put("expected",original).toString())
                val profiles=JSONArray(prefs.getString("profiles","[]"))
                for(i in 0 until profiles.length())check(profiles.getJSONObject(i).getString("id")!=id)
                profiles.put(JSONObject().put("id",id).put("name","Upgrade fixture").put("url","https://upgrade.example.invalid/remote/").put("username","fixture-user"))
                prefs.edit().putString("profiles",profiles.toString()).commit()
                controls.edit().putFloat("scroll-speed",2.25f).putFloat("pointer-speed",1.75f).putBoolean("show-system-bars",true).putInt("corner",2).commit()
                displays.edit().putString(id,"{\"automatic\":false,\"width\":1920,\"height\":1080}").commit()
                assertTrue(passwords.save(profile,"dummy-upgrade-password",passwords.revision(profile)))
                file.writeText(JSONObject().put("original",original).put("expected",snapshot()).toString())
            }
            "verify" -> {
                assertEquals("1.0.3",context.packageManager.getPackageInfo(context.packageName,0).versionName)
                val expected=JSONObject(file.readText()).getJSONObject("expected")
                val actual=snapshot()
                for(name in stores)assertEquals("Existing $name changed across update",expected.getJSONObject(name).toString(),actual.getJSONObject(name).toString())
                assertEquals(2.25f,controls.getFloat("scroll-speed",0f))
                assertEquals(1.75f,controls.getFloat("pointer-speed",0f))
                assertEquals(2,controls.getInt("corner",-1))
                assertTrue(passwords.automaticAllowed(profile))
                val restored=passwords.load(profile)!!
                try{assertArrayEquals("dummy-upgrade-password".toCharArray(),restored)}finally{restored.fill('\u0000')}
            }
            "restore" -> {
                val original=JSONObject(file.readText()).getJSONObject("original")
                val current=JSONArray(prefs.getString("profiles","[]"));val kept=JSONArray()
                for(i in 0 until current.length())current.getJSONObject(i).takeIf{it.optString("id")!=id}?.let{kept.put(it)}
                prefs.edit().putString("profiles",kept.toString()).commit()
                val before=original.getJSONObject("session-controls");val editor=controls.edit()
                for(key in listOf("pointer-speed","scroll-speed","show-system-bars","corner")) {
                    if(!before.has(key))editor.remove(key)
                    else when(key){"pointer-speed","scroll-speed"->editor.putFloat(key,before.getDouble(key).toFloat());"corner"->editor.putInt(key,before.getInt(key));else->editor.putBoolean(key,before.getBoolean(key))}
                }
                editor.commit();displays.edit().remove(id).commit();passwords.remove(profile);check(file.delete())
            }
            else -> error("Specify maintenancePhase=seed, verify or restore")
        }
    }
}
