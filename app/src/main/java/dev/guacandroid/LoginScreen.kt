package dev.guacandroid

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun LoginScreen(activity:MainActivity,model:AppModel) {
    val profile=model.selected?:return
    var username by remember(profile.id){mutableStateOf(profile.username)}
    var password by remember(profile.id){mutableStateOf("")}
    val localPermission="android.permission.ACCESS_LOCAL_NETWORK"
    fun allowed()=android.os.Build.VERSION.SDK_INT<37||activity.checkSelfPermission(localPermission)==android.content.pm.PackageManager.PERMISSION_GRANTED
    var localAllowed by remember {mutableStateOf(allowed())}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        localAllowed=granted;model.notice(if(granted)"Local network access granted. Retry the server check or sign in."
            else "Local network access was denied. A LAN server may be unreachable; public HTTPS servers do not require this permission.",if(granted)"success" else "warning")
    }
    val local=LocalServer.likely(android.net.Uri.parse(profile.url).host.orEmpty())
    fun signIn(){
        if(model.busy||username.isBlank()||password.isEmpty())return
        if(local&&!allowed()){permission.launch(localPermission);return}
        val secret=password;password="";model.login(username,secret)
    }
    fun browser(choose:Boolean=false) {password="";model.signInCloudflare{openSignInBrowser(activity,it,choose)}}
    BackHandler {password="";model.backToServers()}
    LaunchedEffect(model.gateState){while(model.gateState=="waiting"){delay(1000);model.expireBrowserAttempt()}}
    FormPage {
        Text("Server sign-in",style=MaterialTheme.typography.headlineLarge)
        Text(profile.name,style=MaterialTheme.typography.titleLarge)
        Text(profile.url,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if((local||model.gateState=="error")&&!localAllowed&&android.os.Build.VERSION.SDK_INT>=37){
            StatusMessage(if(local)"This address is on a local network. Android may need permission before the server check can succeed."
                else "If this is a local-network server, including a private DNS name, Android may need local network permission. Public HTTPS servers do not require it.")
            OutlinedButton(onClick={permission.launch(localPermission)}){Text("Allow local network access")}
        }
        if(model.message.isNotEmpty())StatusMessage(model.message,model.messageKind)
        when(model.gateState){
            "checking"->{LinearProgressIndicator(Modifier.fillMaxWidth());Text("Checking server access…")}
            "required","waiting"->{
                Text("Browser sign-in · Cloudflare Access",style=MaterialTheme.typography.titleLarge)
                Text("First authorize access to this server in your browser. Your Guacamole account is a separate step.")
                if(model.gateState=="required")Button(onClick={browser()},modifier=Modifier.fillMaxWidth()){Text("Continue in browser")}
                else {
                    if(model.collectingGateway)LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(if(model.collectingGateway)"Checking the encrypted handoff. Complete approval in your browser; return here if needed."
                        else "Waiting for browser approval. Return to GuacAndroid to collect the handoff.")
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick={model.reopenCloudflare{openSignInBrowser(activity,it)}}){Text("Reopen browser request")}
                        OutlinedButton(onClick={model.reopenCloudflare{openSignInBrowser(activity,it,true)}}){Text("Choose another browser")}
                    }
                    Button(onClick={model.resumeCloudflare()},enabled=!model.collectingGateway,modifier=Modifier.fillMaxWidth()){Text(if(model.collectingGateway)"Checking completion…" else "Check browser sign-in")}
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick={model.cancelCloudflare()}){Text("Cancel browser sign-in")}
                        TextButton(onClick={model.restartCloudflare{openSignInBrowser(activity,it)}}){Text("Start a new request")}
                    }
                }
                GatewayHelp()
            }
            "error"->{
                OutlinedButton(onClick={model.checkGateway()}){Text("Check access again")}
                Text("Check the full HTTPS address, deployment path, network and certificate. Other gateways may require a sign-in flow this client does not support.",style=MaterialTheme.typography.bodySmall)
                GatewayHelp(confirmed=false)
            }
            else->{
                if(model.gateState=="ready")StatusMessage("Cloudflare application access verified. Sign in to your Guacamole account below.","success")
                Text("Guacamole account",style=MaterialTheme.typography.titleLarge)
                Text("Use the account that lists your existing connections. A remote computer may ask for different credentials later.",style=MaterialTheme.typography.bodySmall)
                AccountField(username,{username=it;password="";model.loginUsernameChanged(it)},"Guacamole username",!model.busy)
                PasswordEntry(password,{password=it},enabled=!model.busy,submit=::signIn)
                Row(verticalAlignment=Alignment.CenterVertically){
                    Checkbox(model.rememberPassword,{model.chooseRememberPassword(it)},enabled=!model.busy)
                    Text("Remember password on this device",Modifier.weight(1f))
                }
                Text("Optional encrypted saving also remembers this username and allows automatic sign-in after server access is ready. A rejected saved password pauses automatic use.",style=MaterialTheme.typography.bodySmall)
                Button(onClick=::signIn,enabled=!model.busy&&username.isNotBlank()&&password.isNotEmpty(),modifier=Modifier.fillMaxWidth()){
                    Text(if(model.automaticLogin)"Signing in with saved password…" else if(model.busy)"Authenticating…" else "Sign in")
                }
                if(model.busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                if(model.savedPasswordAvailable)FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    TextButton(onClick={model.signInWithSavedPassword()},enabled=!model.busy){Text("Use saved password")}
                    TextButton(onClick={password="";model.forgetPassword(profile)},enabled=!model.busy){Text("Forget password")}
                }
                if(model.challenge.isNotEmpty())Text("Additional Guacamole authentication is required. This client currently supports username/password, not Guacamole SAML/OIDC or MFA challenges. Requested field information is retained in the error above.",style=MaterialTheme.typography.bodySmall)
                if(model.gateState=="ready"){
                    TextButton(onClick={password="";model.checkGateway(true)},enabled=!model.busy){Text("Sign in to Cloudflare again")}
                    TextButton(onClick={model.forgetCloudflare(profile)},enabled=!model.busy){Text("Forget Cloudflare sign-in")}
                    GatewayHelp()
                }
            }
        }
        TextButton(onClick={password="";model.backToServers()}){Text(if(model.busy)"Cancel sign-in and back to servers" else "Back to servers")}
        TextButton(onClick={
            (activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                .setPrimaryClip(android.content.ClipData.newPlainText("GuacAndroid authentication diagnostics",model.authenticationDiagnostics()))
            model.notice("Sanitized authentication diagnostics copied. No address, identity, request URL or credentials are included.","success")
        }){Text("Copy sign-in diagnostics")}
        DataNotice(if(model.gateState in setOf("required","waiting"))"gateway" else "account")
    }
}
