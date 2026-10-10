package dev.guacandroid

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ServerProfile(val id: String = UUID.randomUUID().toString(), val name: String, val url: String, val username: String)

class ProfileStore(app: Application) {
    private val prefs = app.getSharedPreferences("servers", 0)
    var selectedId: String?
        get()=prefs.getString("selected-profile",null)
        set(value){prefs.edit().putString("selected-profile",value).apply()}
    fun read(): List<ServerProfile> = try {
        val a = JSONArray(prefs.getString("profiles", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { j ->
            ServerProfile(j.getString("id"), j.getString("name"), j.getString("url"), j.optString("username"))
        } }
    } catch (_: Exception) { emptyList() }
    fun write(profiles: List<ServerProfile>) {
        val a = JSONArray()
        profiles.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("url", it.url).put("username", it.username)) }
        prefs.edit().putString("profiles", a.toString()).apply()
    }
}

class AppModel(app: Application) : AndroidViewModel(app) {
    val api = GuacamoleApi()
    private val store = ProfileStore(app)
    var profiles by mutableStateOf(store.read()); private set
    var selected by mutableStateOf(profiles.find{it.id==store.selectedId}); private set
    var session by mutableStateOf<LoginSession?>(null); private set
    var folders by mutableStateOf<List<ConnectionFolder>>(emptyList()); private set
    var busy by mutableStateOf(false); private set
    var message by mutableStateOf("")
    var challenge by mutableStateOf<List<CredentialField>>(emptyList()); private set
    var remote by mutableStateOf<RemoteConnection?>(null); private set
    var remoteEpoch by mutableLongStateOf(0); private set
    var remoteClosing by mutableStateOf(false); private set
    private val navigationEvents=ArrayDeque<String>()
    private var destination=""
    private fun recordNavigation(reason:String) {
        val safe="$reason; account=${session!=null}; selected=${selected!=null}; desktop=${remote!=null}"
        if(navigationEvents.size>=24)navigationEvents.removeFirst()
        navigationEvents.addLast(safe)
        if(BuildConfig.DEBUG) android.util.Log.i("GuacAndroid",safe)
    }
    fun recordDestination(value:String) {
        if(value !in setOf("profiles","login","connections","remote","editor")||value==destination)return
        destination=value;recordNavigation("Screen=$value")
    }
    fun navigationDiagnostics()="Navigation (no account identifiers):\n"+navigationEvents.joinToString("\n")
    private var generation = 0
    private var operation: Job? = null
    private val accessProvider = CloudflareAccess()
    private val accessStore = AccessGrantStore(app)
    var gateState by mutableStateOf("none"); private set
    private var accessInfo: AccessInfo? = null
    private var accessGrant: AccessGrant? = null
    private var accessAttempt: AccessAttempt? = null
    private var gateGeneration = 0
    private var gateJob: Job? = null
    init { if(selected!=null)checkGateway() }

    fun save(profile: ServerProfile) {
        profiles.find{it.id==profile.id&&it.url!=profile.url}?.let{forgetCloudflare(it)}
        profiles = profiles.filterNot { it.id == profile.id } + profile
        store.write(profiles)
    }
    fun delete(profile: ServerProfile) { forgetCloudflare(profile); profiles = profiles.filterNot { it.id == profile.id }; store.write(profiles) }
    fun forgetCloudflare(profile:ServerProfile) {
        runCatching{accessStore.remove(ServerAddress.parse(profile.url,BuildConfig.DEBUG))}
        message="Remembered Cloudflare authorization removed for this server."
    }
    fun select(profile: ServerProfile) {
        // Selecting a login profile is never a remote-disconnect or account-reset operation.
        if(session!=null)return
        clearGateway(); selected = profile; message = ""; challenge = emptyList()
        if(profiles.any{it.id==profile.id})store.selectedId=profile.id
        recordNavigation("Profile selected")
        checkGateway()
    }
    fun checkGateway(forceBrowser:Boolean=false) {
        val profile = selected ?: return
        val epoch = ++gateGeneration
        accessAttempt?.close(); accessAttempt = null; gateJob?.cancel()
        accessGrant?.close(); accessGrant = null; accessInfo = null
        gateState = "checking"; message = ""
        gateJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val server=ServerAddress.parse(profile.url,BuildConfig.DEBUG)
                    if(forceBrowser)accessStore.remove(server)
                    val info=accessProvider.discover(server)
                    val grant=info?.let{accessStore.load(it)}
                    info to grant
                }
                if(epoch == gateGeneration) {
                    accessInfo=result.first;accessGrant=result.second
                    gateState=if(result.first==null)"none" else if(result.second!=null)"ready" else "required"
                } else result.second?.close()
            } catch(e: Exception) {
                if(epoch == gateGeneration) { gateState = "error"; message = safeError(e) }
            }
        }
    }
    fun signInCloudflare(openBrowser: (String) -> Unit) {
        if(gateState !in setOf("required", "error")) return
        val info = accessInfo ?: return
        ++gateGeneration
        gateState = "waiting"; message = ""
        val attempt = accessProvider.begin(info); accessAttempt = attempt
        // Android may suspend network access while the browser owns the foreground.
        // Keep only the ephemeral key here; collect the transfer on Activity resume.
        try { openBrowser(attempt.browserUrl) }
        catch(_: Exception) {
            attempt.close(); accessAttempt = null; gateState = "required"
            message = "A browser could not be opened. Install or enable an HTTPS browser and try again."
        }
    }
    fun resumeCloudflare() {
        if(gateState != "waiting" || gateJob?.isActive == true) return
        val attempt = accessAttempt ?: return
        val info=accessInfo ?: return
        val storageRevision=accessStore.revision(info.server)
        val epoch = gateGeneration
        gateJob = viewModelScope.launch {
            try {
                val grant = withContext(Dispatchers.IO) {
                    val result = attempt.awaitGrant()
                    // Keep cancellation from leaking an acquired credential out of this scope.
                    if(!isActive) { result.close(); throw CancellationException() }
                    result
                }
                if(epoch == gateGeneration) {
                    accessGrant = grant; gateState = "ready"
                    val remembered=withContext(Dispatchers.IO){runCatching{accessStore.save(info.server,grant,storageRevision)}.isSuccess}
                    if(epoch==gateGeneration)message=if(remembered)"" else "Cloudflare works for this run, but protected storage was unavailable. It will not be remembered."
                }
                else grant.close()
            } catch(e: Exception) {
                if(epoch == gateGeneration) { gateState = "required"; message = safeError(e) }
            } finally { attempt.close(); if(accessAttempt === attempt) accessAttempt = null }
        }
    }
    fun cancelCloudflare() {
        accessInfo?.let{accessStore.remove(it.server)}
        ++gateGeneration; accessAttempt?.close(); accessAttempt = null; gateJob?.cancel()
        gateState = if(accessInfo == null) "error" else "required"; message = "Cloudflare sign-in cancelled."
    }
    private fun clearGateway(closeGrant: Boolean = true) {
        ++gateGeneration; accessAttempt?.close(); accessAttempt = null; gateJob?.cancel()
        if(closeGrant) accessGrant?.close()
        accessGrant = null; accessInfo = null; gateState = "none"
    }
    fun backToServers() {
        if(session!=null){recordNavigation("Ignored login-back with active account");return}
        clearGateway(); selected = null; store.selectedId=null; message = ""
        recordNavigation("Login back to profiles")
    }
    fun login(username: String, password: String) {
        if (busy || session != null || gateState !in setOf("none", "ready")) return
        val profile = selected ?: return
        val epoch = ++generation
        busy = true; message = ""; challenge = emptyList()
        operation = viewModelScope.launch {
            try {
                val auth = withContext(Dispatchers.IO) { api.login(ServerAddress.parse(profile.url, BuildConfig.DEBUG), username, password, accessGrant) }
                if (epoch != generation) { withContext(Dispatchers.IO) { runCatching { api.logout(auth) } }; return@launch }
                session = auth
                recordNavigation("Authentication accepted")
                loadFolders(auth)
            } catch (e: Exception) {
                if (epoch == generation) {
                    message = safeError(e); if (e is ApiFailure) challenge = e.expected
                    if(e is ApiFailure && e.kind=="ACCESS_GATEWAY") {
                        accessStore.remove(ServerAddress.parse(profile.url,BuildConfig.DEBUG));accessGrant?.close();accessGrant=null;gateState="required"
                    }
                }
            } finally { if (epoch == generation) busy = false }
        }
    }
    private var checkingSession: LoginSession? = null
    private fun invalidate(auth:LoginSession,error:Throwable) {
        if(session !== auth || !SessionFailure.invalidates(error))return
        ++generation
        remote=null;session=null;folders=emptyList();challenge=emptyList();busy=false
        recordNavigation("Authentication invalidated")
        if((error is ApiFailure && error.kind=="ACCESS_GATEWAY") || (error is AccessFailure && error.reauthenticate)) {
            accessStore.remove(auth.server);clearGateway();gateState="required"
            auth.access?.close()
            // Rediscover only application metadata; browser authentication stays user initiated.
            checkGateway()
        }
        message="Your server sign-in expired or was rejected. Sign in again to continue."
    }
    fun checkSession(auth:LoginSession) {
        if(session !== auth || checkingSession===auth)return
        checkingSession=auth
        viewModelScope.launch {
            try { withContext(Dispatchers.IO){api.validateSession(auth)} }
            catch(e:CancellationException){throw e}
            catch(e:Exception){invalidate(auth,e)}
            finally {if(checkingSession===auth)checkingSession=null}
        }
    }
    private suspend fun loadFolders(auth: LoginSession) {
        val found = mutableListOf<ConnectionFolder>()
        val failures = mutableListOf<String>()
        for (source in auth.sources) {
            try { found += withContext(Dispatchers.IO) { api.tree(auth, source) } }
            catch(e:CancellationException){throw e}
            catch (e: Exception) {
                if(SessionFailure.invalidates(e)){invalidate(auth,e);return}
                if(e is ApiFailure && e.status in setOf(401,403)) {
                    try {withContext(Dispatchers.IO){api.validateSession(auth)}}
                    catch(cancelled:CancellationException){throw cancelled}
                    catch(rejected:Exception){if(SessionFailure.invalidates(rejected)){invalidate(auth,rejected);return}}
                }
                failures += "$source: ${safeError(e)}"
            }
        }
        if (session === auth) { folders = found; message = failures.joinToString("\n") }
    }
    fun refresh() {
        val auth = session ?: return
        if (busy) return
        busy = true; message = ""
        operation = viewModelScope.launch { try { loadFolders(auth) } finally { if(session===auth)busy = false } }
    }
    fun open(connection: RemoteConnection) {
        if (session != null && remote == null && !busy && !remoteClosing) {
            remoteEpoch++;remote = connection;recordNavigation("Desktop opened")
        }
    }
    fun closeRemote(expectedEpoch:Long=remoteEpoch) {
        if(expectedEpoch!=remoteEpoch){recordNavigation("Ignored obsolete desktop teardown");return}
        remote = null
        recordNavigation("Desktop closed; return to computers")
    }
    fun beginWindowClose():Long {remoteClosing=true;val epoch=remoteEpoch;closeRemote(epoch);return epoch}
    fun finishWindowClose(epoch:Long) {if(epoch==remoteEpoch)remoteClosing=false}
    fun logout() {
        val auth = session
        selected?.let {runCatching{accessStore.remove(ServerAddress.parse(it.url,BuildConfig.DEBUG))}}
        clearGateway(closeGrant = auth == null)
        ++generation
        remote = null; session = null; folders = emptyList(); challenge = emptyList(); selected = null
        store.selectedId=null
        busy = false; message = ""
        recordNavigation("Explicit account logout")
        // A login already in flight may still finish; its generation check revokes the resulting token.
        if (auth != null) viewModelScope.launch {
            val success = withContext(Dispatchers.IO) { try { runCatching { api.logout(auth) }.isSuccess } finally { auth.access?.close() } }
            if (!success) message = "Signed out locally. Server token revocation was not confirmed; it will expire according to server policy."
        }
    }
    override fun onCleared() {
        val auth = session
        clearGateway(closeGrant = auth == null)
        session = null
        if (auth != null) {
            // Best effort if the application owner is cleared; process death cannot guarantee a final network call.
            Thread { try { runCatching { api.logout(auth) } } finally { auth.access?.close() } }.start()
        }
    }
}
