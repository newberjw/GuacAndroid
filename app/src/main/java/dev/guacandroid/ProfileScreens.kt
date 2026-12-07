package dev.guacandroid

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ProfilesScreen(model:AppModel,edit:(ServerProfile?)->Unit,about:()->Unit) {
    var deleting by remember{mutableStateOf<ServerProfile?>(null)}
    Box(Modifier.fillMaxSize().safeDrawingPadding(),contentAlignment=Alignment.TopCenter){
        LazyColumn(Modifier.widthIn(max=800.dp).fillMaxWidth(),contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
            item{
                Text("GUACANDROID",color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelLarge)
                Text("Your servers",style=MaterialTheme.typography.headlineLarge,modifier=Modifier.padding(vertical=12.dp))
                Text("Choose a Guacamole server, sign in to your account, then open one of your existing connections.")
            }
            item{Button(onClick={edit(null)},modifier=Modifier.fillMaxWidth()){Text("Add server")}}
            if(model.message.isNotEmpty())item{StatusMessage(model.message,model.messageKind)}
            items(model.profiles.size,key={model.profiles[it].id}){index->
                val profile=model.profiles[index]
                Card(Modifier.fillMaxWidth()) {Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Text(profile.name,style=MaterialTheme.typography.titleLarge)
                    Text(profile.url,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick={model.select(profile)},modifier=Modifier.fillMaxWidth()){Text("Connect")}
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        OutlinedButton(onClick={edit(profile)}){Text("Edit")}
                        TextButton(onClick={deleting=profile}){Text("Delete")}
                    }
                    if(model.hasSavedPassword(profile)){
                        Text("Saved Guacamole password · automatic sign-in when allowed",style=MaterialTheme.typography.bodySmall)
                        TextButton(onClick={model.forgetPassword(profile)},modifier=Modifier.fillMaxWidth()){Text("Forget saved password")}
                    }
                    if(model.hasGatewaySignIn(profile))TextButton(onClick={model.forgetCloudflare(profile)},modifier=Modifier.fillMaxWidth()){Text("Forget Cloudflare sign-in")}
                }}
            }
            if(model.profiles.isEmpty())item{Text("No servers yet. Add the HTTPS address provided by your administrator.")}
            item{DataNotice("profile");TextButton(onClick=about){Text("About GuacAndroid · ${BuildConfig.VERSION_NAME}")}}
        }
    }
    deleting?.let{profile->AppDialog("Delete server profile?",{deleting=null},actions={
        TextButton(onClick={deleting=null}){Text("Cancel")}
        Button(onClick={model.delete(profile);deleting=null}){Text("Delete")}
    }){Text("Remove ${profile.name} and its saved GuacAndroid credentials from this device? This does not delete server connections or sign out of your browser.")}}
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ProfileEditor(profile:ServerProfile?,onCancel:()->Unit,onSave:(ServerProfile)->Unit) {
    var name by remember {mutableStateOf(profile?.name.orEmpty())}
    var url by remember {mutableStateOf(profile?.url.orEmpty())}
    var error by remember {mutableStateOf("")}
    val focus=LocalFocusManager.current
    fun save(){try{
        require(name.isNotBlank()){"Give this server a display name."}
        val normalized=ServerAddress.parse(url,BuildConfig.DEBUG).toString()
        focus.clearFocus();onSave(ServerProfile(profile?.id?:java.util.UUID.randomUUID().toString(),name.trim(),normalized,profile?.username.orEmpty()))
    }catch(e:IllegalArgumentException){error=e.message?:"Invalid server URL."}catch(_:Exception){error="Enter a valid server base URL."}}
    BackHandler(onBack=onCancel)
    FormPage{
        Text(if(profile==null)"Add server" else "Edit server",style=MaterialTheme.typography.headlineMedium)
        Text("Server profile",style=MaterialTheme.typography.titleMedium)
        AccountField(name,{name=it;error=""},"Display name")
        OutlinedTextField(url,{url=it;error=""},label={Text("Guacamole base URL")},placeholder={Text("https://example.com/guacamole/")},
            singleLine=true,modifier=Modifier.fillMaxWidth(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri,imeAction=ImeAction.Done),keyboardActions=KeyboardActions(onDone={save()}))
        Text("Include the HTTPS address, any port and deployment path. Choose or remember your Guacamole identity on the sign-in screen.",style=MaterialTheme.typography.bodySmall)
        if(profile!=null)Text("Renaming keeps saved credentials. Changing the server address removes credentials bound to the old address.",style=MaterialTheme.typography.bodySmall)
        if(error.isNotEmpty())StatusMessage(error,"error")
        FlowRow(horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Button(onClick=::save){Text("Save server")};TextButton(onClick=onCancel){Text("Cancel")}
        }
        DataNotice("profile")
        if(BuildConfig.DEBUG)Text("Development builds allow HTTP only for the emulator's 10.0.2.2 target.",style=MaterialTheme.typography.bodySmall)
    }
}
