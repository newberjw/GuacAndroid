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
    else ProfilesScreen(model,{edit=it;editing=true},{about=true})
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun BrowserScreen(activity:MainActivity,model:AppModel,about:()->Unit) {
    var path by remember(model.session,model.folders){mutableStateOf<List<ConnectionFolder>>(emptyList())}
    BackHandler {if(path.isNotEmpty())path=path.dropLast(1) else activity.moveTaskToBack(true)}
    Box(Modifier.fillMaxSize().safeDrawingPadding(),contentAlignment=Alignment.TopCenter) {
      LazyColumn(Modifier.widthIn(max=960.dp).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(20.dp)) {
        item {
            Text("Connections",style=MaterialTheme.typography.headlineMedium)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            TextButton(onClick=about){Text("About")}
            TextButton(onClick={model.logout()}){Text("Log out")}
            }
        Text(model.selected?.name.orEmpty(),color=MaterialTheme.colorScheme.primary)
        if(model.live.previousProcessEnded)Text("The previous remote connection ended with the app process. Select a computer to reconnect.",style=MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            if(path.isNotEmpty())TextButton(onClick={path=path.dropLast(1)}){Text("‹ Back")}
            Text(path.lastOrNull()?.name?:"Your computers",Modifier.padding(vertical=12.dp))
            TextButton(onClick={model.refresh()},enabled=!model.busy){Text("Refresh")}
        }
        if(model.busy){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Loading connections…",Modifier.padding(vertical=12.dp),style=MaterialTheme.typography.bodySmall)}
        if(model.remoteClosing){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Closing the previous desktop…",Modifier.padding(vertical=12.dp),style=MaterialTheme.typography.bodySmall)}
        if(model.message.isNotEmpty())StatusMessage(model.message,model.messageKind)
        }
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
