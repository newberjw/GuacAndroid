package dev.guacandroid

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*

/** Uses the available window, including IME/system insets; no remote viewport involvement. */
@Composable internal fun FormPage(content:@Composable ColumnScope.()->Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(),contentAlignment=Alignment.TopCenter) {
        Column(Modifier.widthIn(max=560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement=Arrangement.spacedBy(16.dp),content=content)
    }
}

/** Keep dialog actions reachable; very short/IME windows scroll the complete form. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun AppDialog(title:String,close:()->Unit,secure:Boolean=false,
    actions:@Composable ()->Unit,content:@Composable ColumnScope.()->Unit) {
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false,
        decorFitsSystemWindows=false,securePolicy=if(secure)SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit)) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(12.dp),contentAlignment=Alignment.Center) {
            Surface(shape=MaterialTheme.shapes.extraLarge,modifier=Modifier.widthIn(max=560.dp).fillMaxWidth().heightIn(max=maxHeight)) {
                val pinActions=maxHeight>=(240+80*androidx.compose.ui.platform.LocalDensity.current.fontScale).dp
                val outerScroll=rememberScrollState();val bodyScroll=rememberScrollState()
                Column((if(pinActions)Modifier else Modifier.verticalScroll(outerScroll)).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                    Text(title,style=MaterialTheme.typography.titleLarge,modifier=Modifier.semantics{heading()})
                    // Insets may change which container scrolls, but must not recreate focused fields.
                    Column(if(pinActions)Modifier.weight(1f,fill=false).verticalScroll(bodyScroll) else Modifier,
                        verticalArrangement=Arrangement.spacedBy(14.dp),content=content)
                    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){actions()}
                }
            }
        }
    }
}

@Composable internal fun PasswordEntry(value:String,change:(String)->Unit,label:String="Password",enabled:Boolean=true,submit:()->Unit={}) {
    var visible by remember {mutableStateOf(false)}
    OutlinedTextField(value,change,label={Text(label)},singleLine=true,enabled=enabled,modifier=Modifier.fillMaxWidth(),
        visualTransformation=if(visible)VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password,imeAction=ImeAction.Done),
        keyboardActions=KeyboardActions(onDone={if(enabled)submit()}),
        trailingIcon={TextButton(onClick={visible=!visible},enabled=enabled,modifier=Modifier.semantics{contentDescription=if(visible)"Hide password" else "Show password"}){Text(if(visible)"Hide" else "Show")}})
}

@Composable internal fun AccountField(value:String,change:(String)->Unit,label:String,enabled:Boolean=true) {
    val focus=LocalFocusManager.current
    OutlinedTextField(value,change,label={Text(label)},singleLine=true,enabled=enabled,modifier=Modifier.fillMaxWidth(),
        keyboardOptions=KeyboardOptions(imeAction=ImeAction.Next),keyboardActions=KeyboardActions(onNext={focus.moveFocus(FocusDirection.Next)}))
}

@Composable internal fun StatusMessage(text:String,kind:String="info") {
    val color=when(kind){"error"->MaterialTheme.colorScheme.error;"success"->MaterialTheme.colorScheme.primary;else->MaterialTheme.colorScheme.onSurfaceVariant}
    val label=when(kind){"error"->"Could not continue";"warning"->"Please check";"success"->"Done";else->"Information"}
    Surface(color=if(kind=="error")MaterialTheme.colorScheme.errorContainer.copy(alpha=.25f) else MaterialTheme.colorScheme.surfaceVariant,
        shape=MaterialTheme.shapes.medium,modifier=Modifier.fillMaxWidth().semantics{liveRegion=LiveRegionMode.Polite}) {
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Text(label,color=color,style=MaterialTheme.typography.labelLarge)
            Text(text,color=color,style=MaterialTheme.typography.bodyMedium)
        }
    }
}

internal object LocalServer {
    fun likely(host:String):Boolean {
        val h=host.trim('[',']').lowercase()
        val parts=h.split('.').map{it.toIntOrNull()}
        val ipv4=parts.size==4&&parts.all{it!=null&&it in 0..255}
        return h=="localhost"||h.endsWith(".local")||h=="::1"||
            (h.contains(':')&&(h.startsWith("fc")||h.startsWith("fd")||h.startsWith("fe8")||h.startsWith("fe9")||h.startsWith("fea")||h.startsWith("feb")))||
            (ipv4&&(parts[0] in listOf(10,127)||parts[0]==192&&parts[1]==168||parts[0]==172&&parts[1] in 16..31||parts[0]==169&&parts[1]==254))
    }
}

internal fun openSignInBrowser(context:Context,url:String,choose:Boolean=false) {
    val intent=Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
    if(context.packageManager.queryIntentActivities(intent,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY).isEmpty())
        throw android.content.ActivityNotFoundException()
    context.startActivity(if(choose)Intent.createChooser(intent,"Choose a browser for sign-in") else intent)
}

@Composable internal fun DataNotice(stage:String) {
    var details by remember {mutableStateOf(false)}
    Text(when(stage){
        "remote"->"These remote-computer credentials are used for this connection and are not saved by GuacAndroid."
        "profile"->"Profiles remember the address and label. Password saving is optional at Guacamole sign-in."
        "gateway"->"Your browser handles identity-provider sign-in. GuacAndroid separately verifies and encrypts application authorization."
        else->"Your Guacamole credentials are sent to this server over HTTPS. Optional saved passwords are encrypted on this device."
    },style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    TextButton(onClick={details=true}){Text("How your data is handled")}
    if(details)AppDialog("How your data is handled",{details=false},secure=true,actions={TextButton(onClick={details=false}){Text("Close")}}){
        Text("Profiles, server addresses, remembered usernames and preferences are private app data, not encrypted secrets.")
        Text("Optional saved Guacamole passwords use AES-GCM with Android Keystore protection, scoped to the profile, full server address and username. Hardware protection depends on the device. Guacamole account tokens stay in process memory.")
        Text("Cloudflare application authorization has a separate encrypted store and is checked for scope, signature and expiry. Your browser and identity provider handle their own sign-in and cookies. GuacAndroid does not extract browser cookies.")
        Text("Remote-computer credentials are sent through the selected Guacamole session and are not saved. Your server and the remote computer handle that connection; this is not a claim of end-to-end encryption past Guacamole.")
        Text("Disconnect keeps the Guacamole account signed in. Log out clears the local account and associated Cloudflare grant and attempts server-token revocation; saved Guacamole passwords remain until Forget. Browser SSO is separate.")
        Text("Credential screens block ordinary screenshots. App backup/device transfer are excluded. Android, keyboards, browsers, servers and identity providers have their own data handling. No analytics or credential export is added.")
    }
}

@Composable internal fun GatewayHelp(confirmed:Boolean=true) {
    var expanded by remember {mutableStateOf(false)}
    TextButton(onClick={expanded=!expanded}){Text(if(expanded)"Hide sign-in help" else "Trouble signing in?")}
    if(expanded&&!confirmed)Text("Check the server address, certificate and connectivity first. Browser authorization is offered only after supported Cloudflare metadata is verified. A different gateway or Guacamole SSO policy may require a flow this client does not support.",style=MaterialTheme.typography.bodySmall)
    if(expanded&&confirmed)Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text("Approve the Access Requested page in your browser. If it does not return automatically, switch back to GuacAndroid and check completion. A successful web page alone does not sign this app in.")
        Text("Reopen uses the same active request. Choose another browser if needed. Cancel / start again creates a new request; old browser tabs cannot finish it. Requests expire after five minutes and retries are bounded.")
        Text("If Android ends the app process, the private handoff key is lost. Start a new request; do not paste browser cookies or tokens.")
        Text("Only the supported Cloudflare Access application-token handoff is implemented. Guacamole SAML/OIDC/MFA and other gateways are not universal native sign-in options. Device-compliance or MFA policy cannot be bypassed; ask your administrator whether this client flow is allowed.")
    }
}
