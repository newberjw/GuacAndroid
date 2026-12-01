package dev.guacandroid

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable fun App(activity: MainActivity, model: AppModel) {
    var edit by remember {mutableStateOf<ServerProfile?>(null)}
    var editing by remember {mutableStateOf(false)}
    var about by remember {mutableStateOf(false)}
    if(about) AboutPanel(activity){about=false}
    val loginScreen=model.selected!=null&&model.session==null
    SideEffect {
        model.recordDestination(when{editing->"editor";model.remote!=null&&model.session!=null->"remote";model.session!=null->"connections";model.selected!=null->"login";else->"profiles"})
        if(loginScreen)activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    if(editing) ProfileEditor(edit,{editing=false}) {model.save(it);editing=false}
    else if(model.remote!=null&&model.session!=null) RemoteScreen(activity,model)
    else if(model.session!=null) BrowserScreen(activity,model){about=true}
    else if(model.selected!=null) LoginScreen(activity,model)
    else Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=24.dp)) {
        Spacer(Modifier.height(28.dp))
        Text("GUACANDROID",color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelLarge)
        Text("Your desktops.\nWithin reach.",style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.SemiBold,modifier=Modifier.padding(vertical=16.dp))
        Text("Connect to your Guacamole server and use the connections you already have.",color=MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        Button(onClick={edit=null;editing=true},modifier=Modifier.fillMaxWidth()){Text("Add server")}
        if(model.message.isNotEmpty())Message(model.message)
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(vertical=20.dp)) {
            items(model.profiles.size,key={model.profiles[it].id}) {index ->
                val profile=model.profiles[index]
                Card(Modifier.fillMaxWidth()) {Column(Modifier.padding(18.dp)) {
                    Text(profile.name,style=MaterialTheme.typography.titleLarge)
                    Text(profile.url,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth().padding(top=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Button(onClick={model.select(profile)},modifier=Modifier.weight(1f).heightIn(min=48.dp),contentPadding=PaddingValues(8.dp)){Text("Connect")}
                        OutlinedButton(onClick={edit=profile;editing=true},modifier=Modifier.weight(1f).heightIn(min=48.dp),contentPadding=PaddingValues(8.dp)){Text("Edit")}
                        OutlinedButton(onClick={model.delete(profile)},modifier=Modifier.weight(1f).heightIn(min=48.dp),contentPadding=PaddingValues(8.dp)){Text("Delete")}
                    }
                    if(model.hasSavedPassword(profile))TextButton(onClick={model.forgetPassword(profile)},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Forget saved password")}
                    if(profile.url.startsWith("https://"))TextButton(onClick={model.forgetCloudflare(profile)},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Forget Cloudflare sign-in")}
                }}
            }
            if(model.profiles.isEmpty())item {Text("No servers yet. Add a base URL to get started.",modifier=Modifier.padding(vertical=24.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)}
        }
        TextButton(onClick={about=true},modifier=Modifier.padding(bottom=8.dp)){Text("About GuacAndroid · ${BuildConfig.VERSION_NAME}")}
        if(BuildConfig.DEBUG)TextButton(onClick={
            (activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                .setPrimaryClip(android.content.ClipData.newPlainText("GuacAndroid navigation diagnostics","GuacAndroid ${BuildConfig.VERSION_NAME}\n"+model.navigationDiagnostics()))
        }){Text("Copy navigation diagnostics")}
    }
}

@Composable private fun ProfileEditor(profile: ServerProfile?, onCancel: ()->Unit, onSave:(ServerProfile)->Unit) {
    var name by remember {mutableStateOf(profile?.name.orEmpty())}
    var url by remember {mutableStateOf(profile?.url.orEmpty())}
    val username=profile?.username.orEmpty()
    var error by remember {mutableStateOf("")}
    BackHandler {onCancel()}
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Text(if(profile==null)"Add server" else "Edit server",style=MaterialTheme.typography.headlineMedium)
        OutlinedTextField(name,{name=it},label={Text("Display name")},singleLine=true,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(url,{url=it},label={Text("Guacamole base URL")},placeholder={Text("https://example.com/guacamole/")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri),modifier=Modifier.fillMaxWidth())
        Text("Use the server's base URL, including any port and deployment path.",style=MaterialTheme.typography.bodySmall)
        Text("Guacamole passwords can optionally be saved with device encryption on the sign-in screen. Tokens stay in memory. Cloudflare authorization is encrypted until expiry or sign-out.",color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(BuildConfig.DEBUG)Text("Emulator testing: HTTP is permitted only for 10.0.2.2. Release builds require HTTPS.",style=MaterialTheme.typography.bodySmall)
        if(error.isNotEmpty())Message(error)
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Button(onClick={try {
                require(name.isNotBlank()) {"Give this server a display name."}
                val normalized=ServerAddress.parse(url,BuildConfig.DEBUG).toString()
                onSave(ServerProfile(profile?.id?:java.util.UUID.randomUUID().toString(),name.trim(),normalized,username))
            } catch(e:IllegalArgumentException){error=e.message?:"Invalid server URL."}
              catch(_:Exception){error="Enter a valid server base URL."}}){Text("Save server")}
            TextButton(onClick=onCancel){Text("Cancel")}
        }
    }
}

@Composable private fun LoginScreen(activity:MainActivity,model:AppModel) {
    val profile=model.selected?:return
    var username by remember(profile.id){mutableStateOf(profile.username)}
    var password by remember(profile.id){mutableStateOf("")}
    val localPermission="android.permission.ACCESS_LOCAL_NETWORK"
    fun hasLocalPermission() = android.os.Build.VERSION.SDK_INT<37 || activity.checkSelfPermission(localPermission)==android.content.pm.PackageManager.PERMISSION_GRANTED
    var localAllowed by remember {mutableStateOf(hasLocalPermission())}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        localAllowed=granted
        model.message=if(granted)"Local network access granted. You can sign in now." else "Local network access was denied. LAN/emulator servers need this permission; public HTTPS servers can still be used."
    }
    val hostname=android.net.Uri.parse(profile.url).host.orEmpty()
    val requiresLocal=hostname.startsWith("10.")||hostname.startsWith("192.168.")||hostname.startsWith("127.")||hostname.endsWith(".local")||hostname=="localhost"||hostname=="::1"||(hostname.startsWith("172.")&&(hostname.split('.').getOrNull(1)?.toIntOrNull()?:0) in 16..31)
    BackHandler(enabled=!model.busy){password="";model.backToServers()}
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Text("Sign in",style=MaterialTheme.typography.headlineLarge)
        Text(profile.name,style=MaterialTheme.typography.titleLarge)
        Text(profile.url,style=MaterialTheme.typography.bodySmall)
        if(!localAllowed&&android.os.Build.VERSION.SDK_INT>=37) {
            Text("Android requires local network access for LAN or emulator servers.",style=MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick={permission.launch(localPermission)},enabled=!model.busy){Text("Allow local network access")}
        }
        if(model.message.isNotEmpty())Message(model.message)
        when(model.gateState) {
            "checking" -> { CircularProgressIndicator(); Text("Checking server access…") }
            "required" -> {
                Text("Cloudflare Access",style=MaterialTheme.typography.titleLarge)
                Text("Sign in with Cloudflare and your identity provider in your browser. Approve the Access Requested prompt, then return here to sign in to Guacamole.")
                Button(onClick={password="";model.signInCloudflare {url ->
                    activity.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                        .addCategory(android.content.Intent.CATEGORY_BROWSABLE))
                }},modifier=Modifier.fillMaxWidth()){Text("Continue in browser")}
            }
            "waiting" -> {
                CircularProgressIndicator()
                Text("Complete sign-in and approve Access Requested in your browser, then return to GuacAndroid to collect the secure handoff.")
                OutlinedButton(onClick={model.resumeCloudflare()}){Text("Check browser sign-in")}
                OutlinedButton(onClick={model.cancelCloudflare()}){Text("Cancel browser sign-in")}
            }
            "error" -> OutlinedButton(onClick={model.checkGateway()}){Text("Check access again")}
            else -> {
                if(model.gateState=="ready")Text("Cloudflare access verified · remembered until expiry or sign-out",color=MaterialTheme.colorScheme.primary)
                OutlinedTextField(username,{username=it;password="";model.loginUsernameChanged(it)},label={Text("Guacamole username")},singleLine=true,enabled=!model.busy,modifier=Modifier.fillMaxWidth())
                OutlinedTextField(password,{password=it},label={Text("Password")},singleLine=true,enabled=!model.busy,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),modifier=Modifier.fillMaxWidth())
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Checkbox(checked=model.rememberPassword,onCheckedChange={model.chooseRememberPassword(it)},enabled=!model.busy)
                    Text("Remember password on this device",modifier=Modifier.weight(1f))
                }
                Text("Optional encrypted storage also remembers this username. Never used for a different server or username.",style=MaterialTheme.typography.bodySmall)
                if(model.savedPasswordAvailable) {
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick={model.signInWithSavedPassword()},enabled=!model.busy){Text("Use saved password")}
                        TextButton(onClick={password="";model.forgetPassword(profile)},enabled=!model.busy){Text("Forget password")}
                    }
                }
                Text("Use your Guacamole account. Missing remote login details are requested separately when the server needs them.",color=MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick={
                    if(requiresLocal&&!hasLocalPermission())permission.launch(localPermission)
                    else {val secret=password;password="";model.login(username,secret)}
                },enabled=!model.busy&&username.isNotBlank()&&password.isNotEmpty(),modifier=Modifier.fillMaxWidth()){Text(if(model.automaticLogin)"Signing in with saved password…" else if(model.busy)"Authenticating…" else "Sign in")}
                if(model.busy)CircularProgressIndicator(Modifier.size(28.dp))
                if(model.gateState=="ready")TextButton(onClick={password="";model.checkGateway(true)},enabled=!model.busy){Text("Sign in to Cloudflare again")}
            }
        }
        TextButton(onClick={password="";model.backToServers()},enabled=!model.busy){Text("Back to servers")}
        Text("Cloudflare and its identity provider use your browser. Guacamole authentication currently supports username/password; Guacamole's own SAML/OIDC and MFA challenges require separate support.",style=MaterialTheme.typography.bodySmall)
    }
}

@Composable private fun BrowserScreen(activity:MainActivity,model:AppModel,about:()->Unit) {
    var path by remember(model.session,model.folders){mutableStateOf<List<ConnectionFolder>>(emptyList())}
    BackHandler {if(path.isNotEmpty())path=path.dropLast(1) else activity.moveTaskToBack(true)}
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            Text("Connections",modifier=Modifier.weight(1f),style=MaterialTheme.typography.headlineMedium)
            TextButton(onClick=about){Text("About")}
            TextButton(onClick={model.logout()}){Text("Log out")}
        }
        Text(model.selected?.name.orEmpty(),color=MaterialTheme.colorScheme.primary)
        if(model.live.previousProcessEnded)Text("The previous remote connection ended with the app process. Select a computer to reconnect.",style=MaterialTheme.typography.bodySmall)
        Row(verticalAlignment=Alignment.CenterVertically) {
            if(path.isNotEmpty())TextButton(onClick={path=path.dropLast(1)}){Text("‹ Back")}
            Text(path.lastOrNull()?.name?:"Your computers",Modifier.weight(1f))
            TextButton(onClick={model.refresh()},enabled=!model.busy){Text("Refresh")}
        }
        if(model.busy){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Loading connections…",Modifier.padding(vertical=12.dp),style=MaterialTheme.typography.bodySmall)}
        if(model.remoteClosing){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Closing the previous desktop…",Modifier.padding(vertical=12.dp),style=MaterialTheme.typography.bodySmall)}
        if(model.message.isNotEmpty())Message(model.message)
        LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(vertical=12.dp)) {
            val roots=ConnectionBrowser.visibleRoots(model.folders)
            val groups=path.lastOrNull()?.groups?:roots.flatMap{it.groups}
            val connections=path.lastOrNull()?.connections?:roots.flatMap{it.connections}
            items(groups.size){i-> val folder=groups[i]
                Card(onClick={path=path+folder},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(18.dp)) {
                    Text("▸  ${folder.name}",style=MaterialTheme.typography.titleMedium)
                    Text("${folder.groups.size} folders · ${folder.connections.size} computers"+ConnectionBrowser.disambiguation(folder.name,folder.source,groups.map{it.name to it.source},roots),style=MaterialTheme.typography.bodySmall)
                }}
            }
            items(connections.size){i-> val c=connections[i]
                Card(onClick={model.open(c)},modifier=Modifier.fillMaxWidth(),enabled=!model.busy&&!model.remoteClosing){Column(Modifier.padding(18.dp)) {
                    Text(c.name,style=MaterialTheme.typography.titleMedium)
                    Text(c.protocol.uppercase()+ConnectionBrowser.disambiguation(c.name,c.source,connections.map{it.name to it.source},roots),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                }}
            }
            if(groups.isEmpty()&&connections.isEmpty()&&!model.busy)item {Text("No connections are available in this folder.",Modifier.padding(16.dp))}
        }
    }
}

@Composable fun Message(text:String){Text(text,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium,modifier=Modifier.padding(vertical=8.dp))}
