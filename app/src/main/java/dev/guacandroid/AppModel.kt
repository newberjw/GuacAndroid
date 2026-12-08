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

class AppModel @JvmOverloads constructor(app: Application, private val accessProvider:CloudflareAccess=CloudflareAccess()) : AndroidViewModel(app) {
    val api = GuacamoleApi()
    private val store = ProfileStore(app)
    var profiles by mutableStateOf(store.read()); private set
    var selected by mutableStateOf(profiles.find{it.id==store.selectedId}); private set
    var session by mutableStateOf<LoginSession?>(null); private set
    var folders by mutableStateOf<List<ConnectionFolder>>(emptyList()); private set
    var busy by mutableStateOf(false); private set
    private var messageValue by mutableStateOf("")
    var message:String
        get()=messageValue
        set(value){messageValue=value;messageKind="error"}
    var messageKind by mutableStateOf("error"); private set
    fun notice(text:String,kind:String="info"){message=text;messageKind=kind}
    var challenge by mutableStateOf<List<CredentialField>>(emptyList()); private set
    var remote by mutableStateOf<RemoteConnection?>(null); private set
    val live = LiveSession(app, this)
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
    private val accessStore = AccessGrantStore(app)
    var gateState by mutableStateOf("none"); private set
    var gatewayFailureCategory by mutableStateOf("none"); private set
    private fun recordGatewayFailure(error:Exception){
        val allowed=setOf("SocketTimeoutException","SocketException","UnknownHostException","SSLHandshakeException","SSLPeerUnverifiedException","EOFException","AccessFailure","IOException")
        gatewayFailureCategory=generateSequence(error as Throwable?){it.cause}.take(3).map{it.javaClass.simpleName}.filter{it in allowed}.toList().distinct().joinToString("/").ifEmpty{"other"}
    }
    private var accessInfo: AccessInfo? = null
    private var accessGrant: AccessGrant? = null
    private var accessAttempt: AccessAttempt? = null
    private var gateGeneration = 0
    private var gateJob: Job? = null
    private val handoffState=app.getSharedPreferences("browser-handoff",0)
    private var interruptedProfile=handoffState.getString("pending-profile",null)
    var collectingGateway by mutableStateOf(false); private set
    private var accessStoreVersion by mutableIntStateOf(0)
    fun hasGatewaySignIn(profile:ServerProfile):Boolean {
        accessStoreVersion
        return runCatching{accessStore.contains(profile.id,ServerAddress.parse(profile.url,BuildConfig.DEBUG))}.getOrDefault(false)
    }
    fun authenticationDiagnostics()="GuacAndroid ${BuildConfig.VERSION_NAME}\nAndroid ${android.os.Build.VERSION.SDK_INT}\n"+
        "Gateway=$gateState; lastFailure=$gatewayFailureCategory; collector=$collectingGateway; activeRequest=${accessAttempt?.usable==true}\n"+
        "Account=${session!=null}; busy=$busy; automatic=$automaticLogin; additionalFields=${challenge.size}\n"+
        "No server address, identity, password, token, request URL or provider response included."
    internal val passwords = SavedPasswordStore(app)
    var rememberPassword by mutableStateOf(selected?.let{passwords.contains(it)} ?: false); private set
    var savedPasswordAvailable by mutableStateOf(rememberPassword); private set
    var automaticLogin by mutableStateOf(false); private set
    private var autoAttempted = false
    private var passwordStoreVersion by mutableIntStateOf(0)
    fun hasSavedPassword(profile:ServerProfile):Boolean { passwordStoreVersion; return passwords.contains(profile) }
    init { handoffState.edit().remove("pending-profile").apply();accessStore.indexLegacy(profiles); if(selected!=null)checkGateway() }

    private fun passwordState() {
        passwordStoreVersion++
        savedPasswordAvailable = selected?.let{passwords.contains(it)} ?: false
        rememberPassword = savedPasswordAvailable
    }
    fun chooseRememberPassword(value:Boolean) {
        if(value)rememberPassword=true
        else selected?.let{forgetPassword(it)} ?: run {rememberPassword=false}
    }
    fun forgetPassword(profile:ServerProfile) {
        if(runCatching{passwords.remove(profile)}.isFailure){message="Could not confirm password removal. Try again before leaving the app.";return}
        passwordStoreVersion++
        if(selected?.id==profile.id){savedPasswordAvailable=false;rememberPassword=false;autoAttempted=true}
        notice("Saved Guacamole password removed from this device.","success")
    }
    fun loginUsernameChanged(value:String) {
        autoAttempted=true
        selected?.takeIf{it.username!=value && passwords.contains(it)}?.let{forgetPassword(it)}
    }
    fun signInWithSavedPassword() { tryAutomaticLogin(explicit=true) }
    private fun tryAutomaticLogin(explicit:Boolean=false) {
        val profile=selected ?: return
        if(session!=null || busy || gateState !in setOf("none","ready") || (!explicit && autoAttempted))return
        autoAttempted=true
        if(!passwords.automaticAllowed(profile)) {
            if(passwords.contains(profile))message="Saved credentials need updating. Enter your Guacamole password to sign in again."
            return
        }
        val epoch=++generation
        busy=true;automaticLogin=true
        operation=viewModelScope.launch {
            var secret:CharArray?=null
            try {
                secret=withContext(Dispatchers.IO){passwords.load(profile)}
                if(epoch!=generation || selected!=profile)return@launch
                busy=false;automaticLogin=false
                if(secret!=null)login(profile.username,String(secret),fromSaved=true)
                else passwordState()
            } catch(e:CancellationException){throw e}
            catch(_:Exception) {if(epoch==generation){passwordState();message="Saved password is unavailable. Enter it again to continue."}}
            finally {secret?.fill('\u0000');if(epoch==generation){busy=false;automaticLogin=false}}
        }
    }

    fun save(profile: ServerProfile) {
        profiles.find{it.id==profile.id}?.let{old->
            if(old.url!=profile.url || old.username!=profile.username) {
                if(!removeAccess(old)){message="Could not remove the old Cloudflare sign-in. Profile was not changed.";return}
                if(runCatching{passwords.remove(old)}.isFailure){message="Could not remove the old saved password. Profile was not changed.";return}
            }
        }
        profiles = profiles.filterNot { it.id == profile.id } + profile
        store.write(profiles)
        if(selected?.id==profile.id && selected!=profile){++generation;busy=false;automaticLogin=false;selected=profile;autoAttempted=true;passwordState();checkGateway()}
    }
    private fun removeAccess(profile:ServerProfile):Boolean = runCatching{
        accessStoreVersion++
        accessStore.remove(profile.id,ServerAddress.parse(profile.url,BuildConfig.DEBUG))
    }.getOrDefault(false)

    fun delete(profile: ServerProfile) {
        if(!removeAccess(profile) || runCatching{passwords.remove(profile)}.isFailure){
            message="Could not remove saved sign-in information. Profile was not deleted.";return
        }
        if(selected?.id==profile.id){++generation;clearGateway();selected=null;store.selectedId=null}
        profiles=profiles.filterNot { it.id==profile.id };store.write(profiles)
    }
    fun forgetCloudflare(profile:ServerProfile) {
        if(!removeAccess(profile)){message="Could not confirm Cloudflare sign-in removal. Try again.";return}
        if(selected?.id==profile.id && session==null)checkGateway()
        notice("Remembered Cloudflare authorization removed for this server. Browser sign-in is unchanged.","success")
    }
    fun select(profile: ServerProfile) {
        // Selecting a login profile is never a remote-disconnect or account-reset operation.
        if(session!=null)return
        ++generation;busy=false;automaticLogin=false; clearGateway(); selected = profile; message = ""; challenge = emptyList(); autoAttempted=false; passwordState()
        if(profiles.any{it.id==profile.id})store.selectedId=profile.id
        recordNavigation("Profile selected")
        checkGateway()
    }
    fun checkGateway(forceBrowser:Boolean=false) {
        if(session!=null || busy)return
        val profile = selected ?: return
        val epoch = ++gateGeneration
        accessAttempt?.close(); accessAttempt = null; gateJob?.cancel()
        handoffState.edit().remove("pending-profile").apply()
        accessGrant?.close(); accessGrant = null; accessInfo = null
        collectingGateway=false;gatewayFailureCategory="none";gateState = "checking"; message = "";messageKind="error"
        gateJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val server=ServerAddress.parse(profile.url,BuildConfig.DEBUG)
                    val info=accessProvider.discover(server)
                    val grant=if(forceBrowser)null else info?.let{accessStore.load(profile.id,it)}
                    info to grant
                }
                if(epoch == gateGeneration) {
                    accessInfo=result.first;accessGrant=result.second
                    gateState=if(result.first==null)"none" else if(result.second!=null)"ready" else "required"
                    if(gateState=="required"&&interruptedProfile==profile.id){notice("The previous browser request ended with the app process. Start a fresh request.","warning");interruptedProfile=null}
                    tryAutomaticLogin()
                } else result.second?.close()
            } catch(e: Exception) {
                if(epoch == gateGeneration) { recordGatewayFailure(e);gateState = "error"; message = safeError(e) }
            }
        }
    }
    fun signInCloudflare(openBrowser: (String) -> Unit) {
        if(gateState=="waiting"){reopenCloudflare(openBrowser);return}
        if(gateState !in setOf("required", "error")) return
        val info = accessInfo ?: return
        ++gateGeneration
        gateState = "waiting"; message = "";messageKind="error"
        val attempt = accessProvider.begin(info); accessAttempt = attempt
        selected?.let{handoffState.edit().putString("pending-profile",it.id).apply()}
        // Android may suspend network access while the browser owns the foreground.
        // Keep only the ephemeral key here; collect the transfer on Activity resume.
        try { openBrowser(attempt.browserUrl) }
        catch(_: Exception) {
            notice("No usable browser opened. Enable an HTTPS browser, then reopen this request or choose another browser.","warning")
        }
    }
    fun reopenCloudflare(openBrowser:(String)->Unit) {
        expireBrowserAttempt()
        val attempt=accessAttempt?.takeIf{gateState=="waiting"&&it.usable}?:return
        try{openBrowser(attempt.browserUrl)}catch(_:Exception){notice("No usable browser opened. Enable an HTTPS browser or choose another browser.","warning")}
    }
    fun restartCloudflare(openBrowser:(String)->Unit){cancelCloudflare();signInCloudflare(openBrowser)}
    fun expireBrowserAttempt(){
        if(gateState=="waiting" && accessAttempt?.usable==false && !collectingGateway){
            cancelCloudflare();notice("This browser request expired. Start a new sign-in request.","warning")
        }
    }
    fun resumeCloudflare() {
        expireBrowserAttempt()
        if(gateState != "waiting" || gateJob?.isActive == true) return
        val attempt = accessAttempt ?: return
        val info=accessInfo ?: return
        val profile=selected ?: return
        val storageRevision=accessStore.revision(profile.id,info.server)
        val epoch = gateGeneration
        collectingGateway=true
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
                    val remembered=withContext(Dispatchers.IO){runCatching{accessStore.save(profile.id,info.server,grant,storageRevision)}.isSuccess}
                    if(epoch==gateGeneration){accessStoreVersion++;notice(if(remembered)"" else "Cloudflare works for this run, but protected storage was unavailable. It will not be remembered.","warning"); tryAutomaticLogin()}
                }
                else grant.close()
            } catch(e:CancellationException){throw e}
            catch(e: Exception) {
                if(epoch == gateGeneration) { recordGatewayFailure(e);gateState = if(e is AccessFailure&&e.retryable&&attempt.usable)"waiting" else "required";notice(safeError(e),if(gateState=="waiting")"warning" else "error") }
            } finally {
                if(epoch==gateGeneration)collectingGateway=false
                if(epoch!=gateGeneration || gateState!="waiting" || !attempt.usable){attempt.close();if(accessAttempt===attempt){accessAttempt=null;handoffState.edit().remove("pending-profile").apply()}}
            }
        }
    }
    fun cancelCloudflare() {
        ++gateGeneration; accessAttempt?.close(); accessAttempt = null; gateJob?.cancel()
        handoffState.edit().remove("pending-profile").apply()
        collectingGateway=false;gateState = if(accessInfo == null) "error" else "required";notice("Browser request cancelled. Existing saved credentials were not deleted.")
    }
    private fun clearGateway(closeGrant: Boolean = true) {
        ++gateGeneration; accessAttempt?.close(); accessAttempt = null; gateJob?.cancel()
        handoffState.edit().remove("pending-profile").apply()
        if(closeGrant) accessGrant?.close()
        accessGrant = null; accessInfo = null; gateState = "none";collectingGateway=false
    }
    fun backToServers() {
        if(session!=null){recordNavigation("Ignored login-back with active account");return}
        ++generation;busy=false;automaticLogin=false;clearGateway(); selected = null; store.selectedId=null; message = ""; autoAttempted=true; passwordState()
        recordNavigation("Login back to profiles")
    }
    fun login(username: String, password: String, fromSaved:Boolean=false) {
        if (busy || session != null || gateState !in setOf("none", "ready")) return
        val profile = selected ?: return
        val epoch = ++generation
        val savePassword=rememberPassword
        val passwordRevision=passwords.revision(profile)
        autoAttempted=true;automaticLogin=fromSaved
        busy = true; message = "";messageKind="error"; challenge = emptyList()
        operation = viewModelScope.launch {
            try {
                val auth = withContext(Dispatchers.IO) { api.login(ServerAddress.parse(profile.url, BuildConfig.DEBUG), username, password, accessGrant) }
                if (epoch != generation) { withContext(Dispatchers.IO) { runCatching { api.logout(auth) } }; return@launch }
                session = auth
                recordNavigation("Authentication accepted")
                var storageWarning=""
                if(savePassword && profiles.any{it.id==profile.id}) {
                    val remembered=profile.copy(username=username)
                    val stored=withContext(Dispatchers.IO){runCatching{passwords.save(remembered,password,passwordRevision)}.getOrDefault(false)}
                    if(epoch!=generation)return@launch
                    if(stored){profiles=profiles.map{if(it.id==profile.id)remembered else it};store.write(profiles);selected=remembered}
                    else storageWarning="Signed in, but the password could not be saved securely."
                    passwordState()
                }
                loadFolders(auth)
                if(epoch==generation && storageWarning.isNotEmpty())message=listOf(message,storageWarning).filter{it.isNotEmpty()}.joinToString("\n")
            } catch (e: Exception) {
                if (epoch == generation) {
                    message = safeError(e); if (e is ApiFailure) challenge = e.expected
                    if(fromSaved && e is ApiFailure && (e.kind in setOf("INVALID_CREDENTIALS","INSUFFICIENT_CREDENTIALS") || (e.status in setOf(401,403) && e.kind!="ACCESS_GATEWAY"))) {
                        runCatching{passwords.pauseAutomatic(profile)}
                        message="Saved credentials need updating or additional authentication. Enter your password to try again.\n"+safeError(e)
                    }
                    if(e is ApiFailure && e.kind=="ACCESS_GATEWAY") {
                        if(fromSaved)autoAttempted=false // Browser approval is a new explicit opportunity, not an automatic retry loop.
                        accessStore.remove(profile.id,ServerAddress.parse(profile.url,BuildConfig.DEBUG));accessGrant?.close();accessGrant=null;gateState="required"
                    }
                }
            } finally { if (epoch == generation) {busy = false;automaticLogin=false} }
        }
    }
    private var checkingSession: LoginSession? = null
    private fun invalidate(auth:LoginSession,error:Throwable) {
        if(session !== auth || !SessionFailure.invalidates(error))return
        ++generation;autoAttempted=true;automaticLogin=false
        live.close();remote=null;session=null;folders=emptyList();challenge=emptyList();busy=false
        recordNavigation("Authentication invalidated")
        if((error is ApiFailure && error.kind=="ACCESS_GATEWAY") || (error is AccessFailure && error.reauthenticate)) {
            selected?.let{accessStore.remove(it.id,auth.server)};clearGateway();gateState="required"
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
        if (session != null && remote == null && !busy && !remoteClosing && !live.closing && live.controller?.running!=true) {
            remoteEpoch++;remote = connection;recordNavigation("Desktop opened")
        }
    }
    fun closeRemote(expectedEpoch:Long=remoteEpoch) {
        if(expectedEpoch!=remoteEpoch){recordNavigation("Ignored obsolete desktop teardown");return}
        live.close();remote = null
        recordNavigation("Desktop closed; return to computers")
    }
    fun logout() {
        live.close()
        val auth = session
        selected?.let {runCatching{accessStore.remove(it.id,ServerAddress.parse(it.url,BuildConfig.DEBUG))}}
        clearGateway(closeGrant = auth == null)
        ++generation;autoAttempted=true;automaticLogin=false
        remote = null; session = null; folders = emptyList(); challenge = emptyList(); selected = null
        store.selectedId=null
        busy = false; message = "";passwordState()
        recordNavigation("Explicit account logout")
        // A login already in flight may still finish; its generation check revokes the resulting token.
        val logoutEpoch=generation
        if (auth != null) viewModelScope.launch {
            val success = withContext(Dispatchers.IO) { try { runCatching { api.logout(auth) }.isSuccess } finally { auth.access?.close() } }
            if (!success && logoutEpoch==generation) notice("Signed out locally. Server token revocation was not confirmed; it will expire according to server policy.","warning")
        }
    }
    override fun onCleared() {
        live.close()
        val auth = session
        clearGateway(closeGrant = auth == null)
        session = null
        if (auth != null) {
            // Best effort if the application owner is cleared; process death cannot guarantee a final network call.
            Thread { try { runCatching { api.logout(auth) } } finally { auth.access?.close() } }.start()
        }
    }
}
