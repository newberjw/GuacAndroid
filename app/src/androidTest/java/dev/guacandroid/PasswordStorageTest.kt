package dev.guacandroid

import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyStore

class PasswordStorageTest {
    @Test fun encryptionScopeFreshIvForgetAndLostKeys() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val profile=ServerProfile("password-storage-fixture","Storage test","https://credentials.example.invalid:8443/remote/","fixture-user")
        val store=SavedPasswordStore(context)
        val prefs=context.getSharedPreferences("guacamole-passwords-v1",0)
        val password="dummy-password-! 123"
        store.remove(profile)
        try {
            assertFalse(store.contains(profile))
            assertTrue(store.save(profile,password,store.revision(profile)))
            assertNull(KeyStore.getInstance("AndroidKeyStore").apply{load(null)}.getKey(store.alias(profile),null).encoded)
            val records=prefs.all.values.map{it.toString()};assertFalse(records.any{it.contains(password)||it.contains(profile.username)})
            val first=records.first{JSONObject(it).has("iv")}
            assertTrue(store.save(profile,password,store.revision(profile)))
            val second=prefs.all.values.map{it.toString()}.first{JSONObject(it).optString("scope")==JSONObject(first).getString("scope")}
            assertNotEquals(JSONObject(first).getString("iv"),JSONObject(second).getString("iv"))
            val decoded=SavedPasswordStore(context).load(profile)!!
            assertEquals(password,String(decoded));decoded.fill('\u0000')
            for(other in listOf(profile.copy(id="another"),profile.copy(username="other"),profile.copy(url="https://credentials.example.invalid/other/")))assertNull(store.load(other))
            store.pauseAutomatic(profile);assertFalse(SavedPasswordStore(context).automaticAllowed(profile));assertTrue(store.contains(profile))
            val revision=store.revision(profile);store.remove(profile)
            assertFalse(store.save(profile,password,revision));assertNull(store.load(profile))
            assertTrue(store.save(profile,password,store.revision(profile)))
            KeyStore.getInstance("AndroidKeyStore").apply{load(null);deleteEntry(store.alias(profile))}
            try {store.load(profile);fail("Missing key must not silently supply credentials")}catch(_:PasswordUnavailable){}
            assertTrue(store.contains(profile));assertFalse(store.automaticAllowed(profile))
            assertTrue(store.save(profile,password,store.revision(profile)))
            val entry=prefs.all.entries.first{JSONObject(it.value.toString()).optString("scope")==JSONObject(second).getString("scope")}
            val tampered=JSONObject(entry.value.toString()).put("data","AAAAAAAAAAAAAAAAAAAAAA==")
            prefs.edit().putString(entry.key,tampered.toString()).commit()
            try {store.load(profile);fail("Tampered GCM ciphertext must fail")}catch(_:PasswordUnavailable){}
            assertTrue(store.contains(profile));assertFalse(store.automaticAllowed(profile))
        } finally {store.remove(profile)}
    }
}
