package dev.guacandroid

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONArray

class DesktopSettingsTest {
    @Test fun customResolutionRoundTripsAndRejectsUnboundedSizes() {
        val settings=DesktopSettings(false,1920,1080)
        assertEquals(settings,DesktopSettings.fromJson(settings.json().toString()))
        assertThrows(IllegalArgumentException::class.java){DesktopSettings(false,10000,1080)}
        assertEquals(DesktopSettings(),DesktopSettings.fromJson("""{"automatic":false,"width":0,"height":1080}"""))
    }
    @Test fun promptsAllowOnlyVerifiedRemoteCredentialNames() {
        assertEquals(listOf("username","password","domain"),RemoteCredentials.fields(JSONArray("""["username","password","domain"]""")))
        listOf("""["hostname"]""","""["password","resize-method"]""","[]").forEach {
            assertThrows(IllegalArgumentException::class.java){RemoteCredentials.fields(JSONArray(it))}
        }
    }
}
