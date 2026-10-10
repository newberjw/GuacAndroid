package dev.guacandroid

import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy

@Composable fun DesktopSizePanel(current:DesktopSettings,close:()->Unit,apply:(DesktopSettings)->Unit) {
    var automatic by remember {mutableStateOf(current.automatic)}
    var width by remember {mutableStateOf(current.width.toString())}
    var height by remember {mutableStateOf(current.height.toString())}
    val w=width.toIntOrNull();val h=height.toIntOrNull()
    val valid=w!=null&&h!=null&&w in 320..4096&&h in 240..4096
    AlertDialog(containerColor=MaterialTheme.colorScheme.surface,onDismissRequest=close,title={Text("Desktop Size")},text={Column(Modifier.heightIn(max=430.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Row {Switch(automatic,{automatic=it});Text("Auto-resize",Modifier.padding(12.dp))}
        Text("Auto follows the available screen, including rotation and keyboard space. Custom keeps the desktop at your chosen size; use fit, zoom and pan to view it.")
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf(1280 to 720,1920 to 1080,2560 to 1440).forEach{(pw,ph)->
                OutlinedButton(onClick={automatic=false;width=pw.toString();height=ph.toString()},shape=RoundedCornerShape(8.dp),modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("$pw × $ph")}
            }
        }
        OutlinedTextField(width,{width=it.filter(Char::isDigit).take(4)},enabled=!automatic,label={Text("Width in pixels")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
        OutlinedTextField(height,{height=it.filter(Char::isDigit).take(4)},enabled=!automatic,label={Text("Height in pixels")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
        if(!automatic&&!valid)Text("Width: 320–4096. Height: 240–4096.",color=MaterialTheme.colorScheme.error)
        Text("Saved for this connection. The remote server must allow live resizing; the app shows whether the requested size was applied.",style=MaterialTheme.typography.bodySmall)
    }},confirmButton={TextButton(onClick={apply(if(automatic)DesktopSettings() else DesktopSettings(false,w!!,h!!))},enabled=automatic||valid){Text("Apply")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
}

@Composable fun RemoteCredentialPanel(connectionName:String,fields:List<String>,cancel:()->Unit,submit:(Map<String,String>)->Unit) {
    var values by remember(fields){mutableStateOf(fields.associateWith{""})}
    fun clear() {values=fields.associateWith{""}}
    AlertDialog(containerColor=MaterialTheme.colorScheme.surface,onDismissRequest={clear();cancel()},properties=DialogProperties(securePolicy=SecureFlagPolicy.SecureOn),
        title={Text("Remote sign-in")},text={Column(Modifier.heightIn(max=430.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text("$connectionName is asking for remote login details. These are sent only to this session and are not saved.")
            fields.forEach {name->
                val secret=name=="password"
                OutlinedTextField(values[name].orEmpty(),{values=values+(name to it.take(4096))},
                    label={Text(name.replaceFirstChar{it.uppercase()})},singleLine=true,
                    visualTransformation=if(secret)PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions=KeyboardOptions(keyboardType=if(secret)KeyboardType.Password else KeyboardType.Text),modifier=Modifier.fillMaxWidth())
            }
        }},confirmButton={TextButton(onClick={val outgoing=values;clear();submit(outgoing)},enabled=fields.all{it=="domain"||!values[it].isNullOrEmpty()}){Text("Continue")}},dismissButton={TextButton(onClick={clear();cancel()}){Text("Cancel connection")}})
}
