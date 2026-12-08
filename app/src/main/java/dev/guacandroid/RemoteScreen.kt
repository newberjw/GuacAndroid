package dev.guacandroid

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONObject
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable fun RemoteScreen(activity:MainActivity,model:AppModel) {
    val auth=model.session?:return
    val connection=model.remote?:return
    val remoteEpoch=model.remoteEpoch
    val preferences=remember{activity.getSharedPreferences("session-controls",Context.MODE_PRIVATE)}
    val attempt=model.live.attempt
    var status by remember(attempt){mutableStateOf("connecting")}
    var detail by remember(attempt){mutableStateOf("")}
    var controls by remember{mutableStateOf(false)}
    var debugViewport by remember{mutableStateOf(false)}
    var debugGeometry by remember{mutableStateOf("")}
    var ending by remember{mutableStateOf(false)}
    var showBars by remember{mutableStateOf(preferences.getBoolean("show-system-bars",false))}
    var tab by remember{mutableStateOf("Mouse")}
    var mode by remember(attempt){mutableStateOf("trackpad")}
    var modifiers by remember(attempt){mutableStateOf(setOf<Int>())}
    val modifierMode="sticky"
    var scrollSpeed by remember{mutableFloatStateOf(preferences.getFloat("scroll-speed",1f).coerceIn(.25f,3f))}
    var pointerSpeed by remember{mutableFloatStateOf(preferences.getFloat("pointer-speed",1f).coerceIn(.5f,4f))}
    var drag by remember(attempt){mutableStateOf(false)}
    var geometry by remember(attempt){mutableStateOf("Waiting for desktop dimensions…")}
    var viewMode by remember(attempt){mutableStateOf("fit")}
    var received by remember(attempt){mutableStateOf<String?>(null)}
    var clipStatus by remember(attempt){mutableStateOf("No clipboard text received from the remote session yet.")}
    var typingState by remember(attempt){mutableStateOf("closed")}
    var typingSettings by remember{mutableStateOf(TypingViewSettings.read(preferences))}
    var experimentalExpanded by remember{mutableStateOf(typingSettings.following)}
    var disconnect by remember{mutableStateOf(false)}
    var exitAfterDisconnect by remember{mutableStateOf(false)}
    var cad by remember{mutableStateOf(false)}
    val displayStore=remember{DesktopSettingsStore(activity)}
    var desktop by remember(connection){mutableStateOf(displayStore.read(auth.server.toString(),connection))}
    var resolutionPanel by remember{mutableStateOf(false)}
    var resolutionStatus by remember(attempt){mutableStateOf("")}
    var requiredFields by remember(attempt){mutableStateOf<List<String>>(emptyList())}
    var credentialPrompt by remember(attempt){mutableIntStateOf(0)}
    var scriptWarning by remember(attempt){mutableStateOf(false)}
    var diagnosticsCopied by remember(attempt){mutableStateOf(false)}
    var audioEnabled by remember{mutableStateOf(preferences.getBoolean("remote-audio",true))}
    var audioStatus by remember(attempt){mutableStateOf("Waiting for a remote audio stream") }
    val controller=remember(connection,attempt){model.live.acquire(auth,connection,desktop)}
    // Keep picker callbacks registered even when controls close or an Activity rotates.
    var saveFileId by androidx.compose.runtime.saveable.rememberSaveable(connection,attempt){mutableIntStateOf(0)}
    val saveDocument=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/octet-stream")){controller.files.save(it,saveFileId)}
    val openDocument=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()){controller.files.upload(it)}
    val notificationPermission=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()){ }
    LaunchedEffect(controller){
        if(android.os.Build.VERSION.SDK_INT>=33 && !preferences.getBoolean("notification-requested",false)) {
            preferences.edit().putBoolean("notification-requested",true).apply()
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    DisposableEffect(controller,activity){
        mode=controller.inputMode
        controller.attach(activity){j->
        when(j.optString("type")) {
            "status"->{
                val next=j.optString("state");val previousError=status=="error"
                if(!previousError)status=next
                if(next=="connected"&&!previousError)detail=""
                if(j.optString("message").isNotEmpty()&&(!previousError||detail.isEmpty()))detail=j.optString("message")
                if(next in setOf("error","disconnected"))requiredFields=emptyList()
                if(next=="error" && j.optInt("code") in setOf(0x301,0x303))model.checkSession(auth)
            }
            "audio"->audioStatus=when(j.optString("state")) {
                "receiving"->"Audio data received; playback scheduled. Check Android media volume and output device if silent."
                "muted"->"Remote audio muted (or app in background)."
                "unavailable"->"Web Audio unavailable in this WebView."
                "suspended"->"Audio context suspended. Toggle Remote Audio to retry playback."
                "unsupported"->"Server offered an unsupported audio format."
                "offered"->"Audio stream offered; no audio data received yet."
                "failed"->"Audio playback failed in this WebView."
                "closed"->"Audio session closed."
                else->"No remote audio stream offered yet. Play a sound on the remote system to test."
            }+"\nStreams: ${j.optLong("offered")} · chunks: ${j.optLong("chunks")} · bytes: ${j.optLong("bytes")}"
            "authCheck"->model.checkSession(auth)
            "geometry"->{geometry="${j.optInt("width")} × ${j.optInt("height")} · ${(j.optDouble("scale")*100).roundToInt()}%";viewMode=j.optString("view","fit")}
            "modifiers"->{val a=j.getJSONArray("held");modifiers=(0 until a.length()).map{a.getInt(it)}.toSet()}
            "released"->{modifiers=emptySet();drag=false}
            "pointerReleased"->drag=false
            "clipboard"->{received=j.optString("text");clipStatus="Received plain text from the remote session."}
            "clipboardStatus"->clipStatus=j.optString("message")
            "typingStatus"->{typingState=j.optString("state")}
            "required"->{credentialPrompt++;requiredFields=RemoteCredentials.fields(j.getJSONArray("fields"))}
            "requiredDone"->requiredFields=emptyList()
            "scriptWarning"->scriptWarning=true
            "resolution"->{val size="${j.optInt("width")} × ${j.optInt("height")}";resolutionStatus=when(j.optString("state")) {
                "applied"->"Desktop Size Applied: $size"
                "unsupported"->"Requested $size; the server did not accept live resizing. Pan/zoom remains available. Reconnect to request this size at sign-in."
                else->"Requesting desktop size: $size…"
            }}
        }
        }
        activity.activeRemote=controller
        onDispose{controller.detach(activity);if(activity.activeRemote===controller)activity.activeRemote=null;activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)}
    }
    LaunchedEffect(showBars){activity.setSessionBars(showBars)}
    DisposableEffect(Unit){onDispose{activity.setSessionBars(null)}}
    SideEffect{if(status in setOf("connecting","waiting","credentials","connected","unstable"))activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)}
    SideEffect{controller.chromeState(controls,showBars)}
    LaunchedEffect(debugViewport,controller){while(debugViewport){controller.command("inspectDisplay");debugGeometry=controller.geometryDiagnostics();kotlinx.coroutines.delay(500)}}
    BackHandler{if(controls){controls=false;if(tab=="Clip")controller.hideKeyboard()}else disconnect=true}
    val enabled=!ending && status in setOf("connected","unstable")
    fun cmd(type:String,key:String,value:Any){controller.command(JSONObject().put("type",type).put(key,value))}
    fun reconnect(){
        if(ending)return
        ending=true;controls=false;status="connecting"
        model.live.reconnect {ending=false}
    }
    fun endSession(){
        if(ending)return
        ending=true;disconnect=false;controls=false;status="disconnecting"
        model.live.close{model.closeRemote(remoteEpoch);if(exitAfterDisconnect)activity.finishAndRemoveTask()}
    }
    fun configure(value:DesktopSettings){desktop=value;displayStore.write(auth.server.toString(),connection,value);controller.configure(value)}
    fun copyDiagnostics(){controller.captureDiagnostics { report ->
        (activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("GuacAndroid diagnostics",report+"\n"+model.navigationDiagnostics()))
        diagnosticsCopied=true
    }}
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(
        if(showBars)WindowInsets.systemBars.union(WindowInsets.displayCutout) else WindowInsets.captionBar
    ).imePadding()) {
        key(attempt){AndroidView(factory={controller.takeView()},modifier=Modifier.fillMaxSize())}
        if(BuildConfig.DEBUG&&debugViewport) {
            Box(Modifier.matchParentSize().border(2.dp,MaterialTheme.colorScheme.primary))
            Surface(modifier=Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(8.dp).widthIn(max=350.dp).semantics{contentDescription="Viewport diagnostics"}.clickable{debugViewport=false},color=MaterialTheme.colorScheme.surface.copy(alpha=.92f)) {
                Text("Viewport diagnostics · tap to hide\n$debugGeometry",Modifier.padding(8.dp),style=MaterialTheme.typography.labelSmall)
            }
        }
        if(status !in setOf("connected","credentials")&&!controls) Surface(shape=RoundedCornerShape(20.dp),modifier=Modifier.align(Alignment.Center).padding(24.dp).widthIn(max=340.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                if(status in setOf("connecting","waiting","unstable","disconnecting"))CircularProgressIndicator(Modifier.size(28.dp))
                Text(when(status){"connecting","waiting"->if(attempt>0)"Reconnecting…" else "Establishing remote session…";"unstable"->"Waiting for the network…";"disconnecting"->"Disconnecting…";"error"->"Connection failed";else->"Session disconnected"},style=MaterialTheme.typography.titleMedium)
                Text(connection.name)
                if(detail.isNotEmpty())Text(detail,style=MaterialTheme.typography.bodySmall)
                if(status in setOf("error","disconnected"))Button(onClick={reconnect()},enabled=!ending){Text("Reconnect")}
                TextButton(onClick={endSession()},enabled=!ending){Text("Back to connections")}
            }
        }
        if(controls) {
            // A visible scrim consumes outside taps; no full-screen overlay exists when closed.
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha=.42f)).clickable {controls=false;if(tab=="Clip")controller.hideKeyboard()})
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.systemGestures))) {
            Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surface,
                modifier=Modifier.align(Alignment.BottomCenter).padding(8.dp).widthIn(max=460.dp).fillMaxWidth().heightIn(max=maxHeight*.84f)
                    .clickable(interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},indication=null){}) {
                val panelScroll=rememberScrollState()
                LaunchedEffect(tab){panelScroll.scrollTo(0)}
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text("Session Controls",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                        TextButton(onClick={controls=false;if(tab=="Clip")controller.hideKeyboard()}){Text("Close")}
                    }
                    Column(Modifier.weight(1f,fill=false).verticalScroll(panelScroll),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        SessionTabs(tab){tab=it}
                        HorizontalDivider(Modifier.padding(vertical=10.dp))
                        when(tab) {
                            "Mouse"->{
                                Text("Mouse & Navigation",style=MaterialTheme.typography.titleSmall)
                                Controls {
                                    listOf("Trackpad" to "trackpad","Direct Touch" to "direct","Pan" to "pan").forEach{(name,value)->
                                        Action(name,enabled,mode==value){mode=value;cmd("mode","mode",value)}
                                    }
                                }
                                Text(when(mode){"trackpad"->"One finger moves the pointer; tap to click, double-tap to double-click. Move two fingers together to scroll, pinch to zoom, or tap with two fingers to right-click. The view follows the pointer at its edges.";"direct"->"Tap the desktop to point. Long-press for right click. Two fingers scroll.";else->"Drag to pan. Pinch to zoom around your fingers. Pan mode sends no remote clicks."},style=MaterialTheme.typography.bodySmall)
                                if(mode=="trackpad") {
                                    Text("Pointer Speed · ${"%.2f".format(java.util.Locale.ROOT,pointerSpeed)}×",style=MaterialTheme.typography.titleSmall)
                                    Slider(pointerSpeed,{pointerSpeed=it;cmd("pointerSpeed","value",it)},valueRange=.5f..4f,steps=13,
                                        onValueChangeFinished={preferences.edit().putFloat("pointer-speed",pointerSpeed).apply()},
                                        modifier=Modifier.fillMaxWidth().semantics{contentDescription="Pointer speed"})
                                }
                                Text("Scroll speed · ${"%.2f".format(java.util.Locale.ROOT,scrollSpeed)}×",style=MaterialTheme.typography.titleSmall)
                                Slider(scrollSpeed,{scrollSpeed=it;cmd("scrollSpeed","value",it);preferences.edit().putFloat("scroll-speed",it).apply()},valueRange=.25f..3f,steps=10,
                                    modifier=Modifier.fillMaxWidth().semantics{contentDescription="Scroll speed"})
                                Controls {
                                    Action("Left Click",enabled){cmd("click","right",false)};Action("Right Click",enabled){cmd("click","right",true)}
                                    Action(if(drag)"End Drag" else "Drag Lock",enabled,drag){drag=!drag;controller.command("drag")}
                                    Action("Scroll ↑",enabled){cmd("scroll","up",true)};Action("Scroll ↓",enabled){cmd("scroll","up",false)}
                                }
                            }
                            "Keys"->{
                                Action("Show Keyboard",enabled){controls=false;controller.keyboard()}
                                Text("Held Modifiers",style=MaterialTheme.typography.titleSmall)
                                Text("Tap sends a press and release. Hold to latch; tap a held modifier to release it.",style=MaterialTheme.typography.bodySmall)
                                val modifierKeys=listOf("Ctrl" to 0xFFE3,"Alt" to 0xFFE9,"Shift" to 0xFFE1,"Super" to 0xFFEB)
                                Controls(columns=4) {modifierKeys.forEach{(name,key)->ModifierAction(name,enabled,key in modifiers,{cmd("modifierTap","key",key)},{cmd("modifier","key",key)})}}
                                Text(if(modifiers.isEmpty())"No modifiers held" else "Held: "+modifierKeys.filter{it.second in modifiers}.joinToString(" + "){it.first},style=MaterialTheme.typography.bodySmall)
                                Controls(columns=4) {listOf("Tab" to 0xFF09,"Esc" to 0xFF1B,"Enter" to 0xFF0D,"⌫" to 0xFF08).forEach{(name,key)->Action(name,enabled){cmd("key","key",key)}}}
                                Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                    Action("↑",enabled,modifier=Modifier.width(72.dp)){cmd("key","key",0xFF52)}
                                    Row(Modifier.widthIn(max=232.dp).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf("←" to 0xFF51,"↓" to 0xFF54,"→" to 0xFF53).forEach{(name,key)->Action(name,enabled,modifier=Modifier.weight(1f)){cmd("key","key",key)}}}
                                }
                                Action("Ctrl+Alt+Delete",enabled){cad=true}
                                TextButton(onClick={controller.release()},enabled=enabled){Text("Release all keys (recovery)")}
                                Text("Typing view settings are at the bottom of Display.",style=MaterialTheme.typography.bodySmall)
                            }
                            "Display"->{
                                Text("View On This Phone",style=MaterialTheme.typography.titleSmall)
                                Controls {
                                    Action("Fit Screen",enabled,viewMode=="fit"){controller.command("fit")}
                                    Action("Fill Height",enabled,viewMode=="fill"){controller.command("fill")}
                                    Action("Actual Size",enabled,viewMode=="actual"){controller.command("one")}
                                }
                                Controls(columns=2) {
                                    Action("Zoom −",enabled){cmd("zoom","factor",.8)}
                                    Action("Zoom +",enabled){cmd("zoom","factor",1.25)}
                                }
                                Text("Remote: ${geometry.substringBefore(" · ")}\nView: ${viewMode.replaceFirstChar{it.uppercase()}} · ${geometry.substringAfter(" · ","—")}",style=MaterialTheme.typography.bodySmall)
                                Text("Fit centers the whole desktop. Fill height reaches the top and bottom; pan to reach the sides. Actual size is one remote pixel per phone pixel. Pinch to zoom in Trackpad or Pan mode.",style=MaterialTheme.typography.bodySmall)
                                Controls(columns=4) {listOf("Pan ←" to(-1 to 0),"Pan →" to(1 to 0),"Pan ↑" to(0 to -1),"Pan ↓" to(0 to 1)).forEach{(name,xy)->Action(name,enabled){controller.command(JSONObject().put("type","pan").put("x",xy.first).put("y",xy.second))}}}
                                HorizontalDivider()
                                Text("Remote Desktop Resolution",style=MaterialTheme.typography.titleSmall)
                                Row(verticalAlignment=Alignment.CenterVertically){Switch(desktop.automatic,{configure(desktop.copy(automatic=it))},modifier=Modifier.semantics{contentDescription="Auto-resize remote desktop"});Text("Auto-resize",Modifier.padding(start=10.dp))}
                                Action("Choose Resolution"){controller.release();resolutionPanel=true}
                                Text("Remote resolution is separate from local zoom. Auto follows rotation and keyboard space; it needs server support.",style=MaterialTheme.typography.bodySmall)
                                HorizontalDivider()
                                Row(verticalAlignment=Alignment.CenterVertically){
                                    Switch(showBars,{showBars=it;preferences.edit().putBoolean("show-system-bars",it).apply()},modifier=Modifier.semantics{contentDescription="Show Android system bars"})
                                    Text("Show System Bars",Modifier.padding(start=10.dp))
                                }
                                Text("Off uses the full window. Edge swipes still reveal Android navigation. Pan can bring desktop edges clear of a camera cutout.",style=MaterialTheme.typography.bodySmall)
                                HorizontalDivider()
                                Text("Typing View",style=MaterialTheme.typography.titleSmall)
                                fun typingSetting(value:TypingViewSettings){typingSettings=value;value.save(preferences);controller.command(value.json())}
                                Row(verticalAlignment=Alignment.CenterVertically){Switch(typingSettings.opening,{typingSetting(typingSettings.copy(opening=it))},modifier=Modifier.semantics{contentDescription="Zoom on keyboard open"});Text("Zoom on keyboard open",Modifier.padding(start=8.dp))}
                                Row(verticalAlignment=Alignment.CenterVertically){Switch(typingSettings.restore,{typingSetting(typingSettings.copy(restore=it))},modifier=Modifier.semantics{contentDescription="Restore view on keyboard close"});Text("Restore view on keyboard close",Modifier.padding(start=8.dp))}
                                TextButton(onClick={typingSetting(typingSettings.copy(opening=false,following=false))},enabled=!typingSettings.disabled){Text(if(typingSettings.disabled)"Typing assistance is off" else "Turn off typing assistance")}
                                TextButton(onClick={experimentalExpanded=!experimentalExpanded},modifier=Modifier.semantics{contentDescription="Advanced typing settings";stateDescription=if(experimentalExpanded)"Expanded" else "Collapsed"}){Text("Advanced / Experimental · "+if(typingSettings.following)"On" else "Off")}
                                if(experimentalExpanded){
                                    Row(verticalAlignment=Alignment.CenterVertically){Switch(typingSettings.following,{typingSetting(typingSettings.copy(following=it))},modifier=Modifier.semantics{contentDescription="Experimental pixel caret following"});Text("Experimental caret following",Modifier.padding(start=8.dp))}
                                    Text("Continuous pixel following may miss the caret, choose an incorrect target or affect responsiveness. Off by default. Your explicit saved choice is preserved.",style=MaterialTheme.typography.bodySmall)
                                }
                                Text(if(typingSettings.disabled)"No typing zoom, recentering or pixel analysis. Manual navigation and keyboard resizing still work." else when(typingState){
                                    "tracking"->"Following a detected caret-shaped pixel pattern."
                                    "paused"->"Following paused for navigation. Typing or Show Keyboard resumes the search."
                                    "ambiguous"->"Multiple possible carets; following stopped."
                                    "lost"->"Caret lost; following stopped."
                                    "no-target"->"Click a remote text field to start a search."
                                    "unavailable"->"Pixel detection unavailable; view remains adjustable."
                                    "searching"->"Searching for a caret; keeping the current view."
                                    else->if(typingSettings.following)"Following is experimental and can miss or mistake targets." else "Moving-caret following is off. Opening zoom uses the last remote click, which may not be a text field."
                                },style=MaterialTheme.typography.bodySmall)
                                Text("Following uses local pixels, not remote focus information. With following on, opening zoom keeps the viewing center until a caret is detected. Pan and pinch take priority. Restore applies only if you have not manually adjusted the view; off keeps your current zoom with normal desktop bounds.",style=MaterialTheme.typography.bodySmall)
                            }
                            "Session"->{
                                Text(connection.name,style=MaterialTheme.typography.titleLarge)
                                Text("${status.replaceFirstChar{it.uppercase()}} · WebSocket",color=MaterialTheme.colorScheme.primary)
                                Text("Remote Desktop: ${geometry.substringBefore(" · ")}")
                                Text("Local Zoom: ${geometry.substringAfter(" · ","—")}")
                                Text("View: ${viewMode.replaceFirstChar{it.uppercase()}} · ${if(desktop.automatic)"Auto resolution" else "Custom resolution"}",style=MaterialTheme.typography.bodySmall)
                                if(resolutionStatus.isNotEmpty())Text(resolutionStatus,style=MaterialTheme.typography.bodySmall)
                                if(detail.isNotEmpty())Text(detail,style=MaterialTheme.typography.bodySmall)
                                if(scriptWarning)Text("A script warning was recorded. Copy diagnostics if display or input is affected.",style=MaterialTheme.typography.bodySmall)
                                Controls {Action("Reconnect",!ending){reconnect()};Action("Disconnect",!ending){exitAfterDisconnect=false;disconnect=true};Action("Disconnect and exit",!ending){exitAfterDisconnect=true;disconnect=true};Action(if(diagnosticsCopied)"Diagnostics Copied" else "Copy Diagnostics"){copyDiagnostics()}}
                                if(BuildConfig.DEBUG)Action(if(debugViewport)"Hide Viewport Diagnostics" else "Show Viewport Diagnostics"){debugViewport=!debugViewport;controls=false}
                                Text("Reconnect opens a new tunnel and may open a new remote session.",style=MaterialTheme.typography.bodySmall)
                                Text("Home keeps this session active. Use Disconnect when finished. Android or loss of network can still end it.",style=MaterialTheme.typography.bodySmall)
                                if(!androidx.core.app.NotificationManagerCompat.from(activity).areNotificationsEnabled())Text("Session notifications are disabled in Android settings. You can still return through the app icon or disconnect here.",style=MaterialTheme.typography.bodySmall)
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Switch(audioEnabled,{audioEnabled=it;preferences.edit().putBoolean("remote-audio",it).apply();cmd("audio","enabled",it)},modifier=Modifier.semantics{contentDescription="Remote audio"})
                                    Text("Remote Audio",Modifier.padding(start=10.dp))
                                }
                                Text(audioStatus,style=MaterialTheme.typography.bodySmall)
                                Text("Sound needs audio enabled in the saved Guacamole connection and remote system. Use Android media volume.",style=MaterialTheme.typography.bodySmall)
                                HorizontalDivider()
                                FileControls(controller.files,enabled,
                                    {saveFileId=controller.files.offerId;saveDocument.launch(controller.files.offerName)},
                                    {if(controller.files.prepareUpload())openDocument.launch(arrayOf("*/*"))})
                            }
                            "Clip"->ClipboardContent(activity,received,clipStatus,enabled){text,shortcut->controller.command(JSONObject().put("type","clipboard").put("text",text).put("paste",shortcut))}
                        }
                    }
                    if(panelScroll.canScrollForward)Text("Swipe up for more controls",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(top=8.dp))
                }
            }
        }
        } else FloatingControl(preferences){controller.command("pointerRelease");controls=true}
        if(!controls&&controller.files.offerId!=0)Surface(Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(12.dp),shape=RoundedCornerShape(12.dp)) {
            TextButton(onClick={tab="Session";controls=true}){Text("Download ready · open Session controls")}
        }
    }
    if(disconnect)SessionConfirmation("Disconnect from this desktop?",if(exitAfterDisconnect)"This closes the tunnel and exits GuacAndroid." else "Your Guacamole login stays active. You will return to Connections.","Disconnect",{disconnect=false;exitAfterDisconnect=false}){endSession()}
    if(cad)SessionConfirmation("Send Ctrl+Alt+Delete?","This goes to ${connection.name}.","Send",{cad=false}){controller.command("cad");cad=false}
    if(resolutionPanel)DesktopSizePanel(desktop,{resolutionPanel=false}){configure(it);resolutionPanel=false}
    if(requiredFields.isNotEmpty())key(credentialPrompt){RemoteCredentialPanel(connection.name,requiredFields,{requiredFields=emptyList();endSession()}){values->requiredFields=emptyList();controller.command(JSONObject().put("type","arguments").put("values",JSONObject(values)))}}
}

@Composable private fun FileControls(files:RemoteFiles,enabled:Boolean,save:()->Unit,open:()->Unit) {
    Text("Files",style=MaterialTheme.typography.titleSmall)
    Text(files.message,style=MaterialTheme.typography.bodySmall)
    if(files.offerId!=0)Action("Save download",enabled,onClick=save)
    if(files.busy){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Transferred: ${files.bytes} bytes",style=MaterialTheme.typography.bodySmall)}
    if(files.busy||files.offerId!=0)Action("Cancel transfer"){files.cancel()}
    if(files.systems.isNotEmpty()&&!files.busy&&files.offerId==0) {
        files.systems.forEach{system->Action("Browse ${system.name}",enabled){files.browse(system.id)}}
        if(files.directory.isNotEmpty()) {
            Text("Directory: ${files.directory}",style=MaterialTheme.typography.bodySmall)
            Action("Upload document here",enabled,onClick=open)
            Text("Uploads receive a unique filename to avoid replacing remote files. Maximum 2 GiB per transfer.",style=MaterialTheme.typography.bodySmall)
            files.entries.forEach{entry->Action((if(entry.directory)"Open " else "Download ")+RemoteFiles.safeName(entry.path),enabled){if(entry.directory)files.browse(files.systemId,entry.path)else files.download(entry.path)}}
        }
    }
    Text("Available only when the connection exposes stock file streams or a filesystem. Server upload/download restrictions still apply.",style=MaterialTheme.typography.bodySmall)
}

/** Keep labels intact at larger font scales; the usual five-tab row remains unchanged. */
@Composable private fun SessionTabs(selectedTab:String,select:(String)->Unit) {
    val labels=listOf("Mouse","Keys","Display","Session","Clip")
    val style=MaterialTheme.typography.labelMedium
    val measurer=androidx.compose.ui.text.rememberTextMeasurer()
    val density=LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val widest=labels.maxOf{measurer.measure(it,style=style,softWrap=false).size.width}
        val minimum=with(density){widest.toDp()+12.dp}.coerceAtLeast(48.dp)
        val columns=listOf(5,3,2,1).first{minimum*it+4.dp*(it-1)<=maxWidth||it==1}
        Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
            labels.chunked(columns).forEach{row->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                row.forEach{label->Surface(onClick={select(label)},
                    color=if(selectedTab==label)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    shape=RoundedCornerShape(8.dp),modifier=Modifier.weight(1f).semantics{selected=selectedTab==label}) {
                    Box(Modifier.heightIn(min=48.dp).padding(horizontal=6.dp,vertical=12.dp),contentAlignment=Alignment.Center){Text(label,style=style,maxLines=1,softWrap=false)}
                }}
            }}
        }
    }
}

/** Equal cells preserve alignment across rows, including a partially filled final row. */
@Composable private fun Controls(columns:Int=3,content:@Composable ()->Unit) {
    androidx.compose.ui.layout.Layout(content=content,modifier=Modifier.fillMaxWidth()) {items,constraints->
        val gap=8.dp.roundToPx()
        val minimum=items.maxOfOrNull { it.maxIntrinsicWidth(androidx.compose.ui.unit.Constraints.Infinity) }?.coerceAtLeast(64.dp.roundToPx())?:64.dp.roundToPx()
        val count=columns.coerceAtMost(((constraints.maxWidth+gap)/(minimum+gap)).coerceAtLeast(1))
        val width=((constraints.maxWidth-gap*(count-1))/count).coerceAtLeast(0)
        val cells=items.map{it.measure(constraints.copy(minWidth=width,maxWidth=width,minHeight=0))}
        val rows=cells.chunked(count);val heights=rows.map{row->row.maxOf{it.height}}
        layout(constraints.maxWidth,heights.sum()+gap*(rows.size-1).coerceAtLeast(0)) {
            var y=0
            rows.forEachIndexed{index,row->row.forEachIndexed{x,item->item.placeRelative(x*(width+gap),y+(heights[index]-item.height)/2)};y+=heights[index]+gap}
        }
    }
}
@Composable private fun ActionRow(content:@Composable RowScope.()->Unit){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),content=content)}
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun ModifierAction(text:String,enabled:Boolean,active:Boolean,tap:()->Unit,hold:()->Unit) {
    Surface(shape=RoundedCornerShape(8.dp),border=BorderStroke(1.dp,MaterialTheme.colorScheme.outline),
        color=if(active)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        modifier=Modifier.heightIn(min=48.dp).semantics{selected=active;stateDescription=if(active)"Held" else "Released"}
            .combinedClickable(enabled=enabled,role=Role.Button,onClick=tap,onLongClick=hold,onLongClickLabel="Latch $text")) {
        Box(Modifier.padding(12.dp),contentAlignment=Alignment.Center){Text(text,style=MaterialTheme.typography.labelMedium)}
    }
}
@Composable private fun Action(text:String,enabled:Boolean=true,active:Boolean=false,modifier:Modifier=Modifier,onClick:()->Unit){
    OutlinedButton(onClick=onClick,enabled=enabled,shape=RoundedCornerShape(8.dp),modifier=modifier.heightIn(min=48.dp).semantics{selected=active;if(text=="⌫")contentDescription="Backspace"},
        colors=ButtonDefaults.outlinedButtonColors(containerColor=if(active)MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent),
        contentPadding=PaddingValues(horizontal=12.dp,vertical=6.dp)){Text(text,style=MaterialTheme.typography.labelMedium,textAlign=androidx.compose.ui.text.style.TextAlign.Center)}
}
@Composable private fun ClipboardContent(context:Context,received:String?,status:String,enabled:Boolean,send:(String,String)->Unit) {
    var localStatus by remember(received,status){mutableStateOf("")}
    var shortcut by remember{mutableStateOf("ctrl-v")}
    Text("Plain-text Clipboard",style=MaterialTheme.typography.titleSmall)
    Text("Focus the remote application first. Paste transfers Android text, then sends the selected shortcut without clicking or pressing Enter.",style=MaterialTheme.typography.bodySmall)
    Controls {listOf("Ctrl+V" to "ctrl-v","Ctrl+Shift+V" to "ctrl-shift-v","Shift+Insert" to "shift-insert").forEach{(label,value)->Action(label,enabled,shortcut==value){shortcut=value}}}
    Action("Paste to remote",enabled){
        val clip=(context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
        val text=clip?.takeIf{it.itemCount>0}?.getItemAt(0)?.text?.toString()
        localStatus=when {
            text==null->"Android clipboard has no plain text."
            text.isEmpty()->"Android clipboard text is empty."
            text.length>65536->"Clipboard text exceeds the 65,536-character limit."
            else->{send(text,shortcut);""}
        }
    }
    HorizontalDivider()
    Text("Copy in the remote application first. Only text actually sent by the server can be copied here.",style=MaterialTheme.typography.bodySmall)
    Action("Copy from remote",received!=null){
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("GuacAndroid remote text",received.orEmpty()).apply{description.extras=android.os.PersistableBundle().apply{putBoolean("android.content.extra.IS_SENSITIVE",true)}})
        localStatus=if(received.isNullOrEmpty())"Copied received empty text to Android." else "Copied received remote text to Android."
    }
    Text(localStatus.ifEmpty{status},style=MaterialTheme.typography.bodySmall)
    Text("Server restrictions apply. Some stock servers do not acknowledge clipboard streams. Submission does not confirm application paste. Choose the shortcut supported by the focused application. Android clipboard access is explicit.",style=MaterialTheme.typography.bodySmall)
}
