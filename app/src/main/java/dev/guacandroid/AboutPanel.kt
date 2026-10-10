package dev.guacandroid

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable fun AboutPanel(context:Context,close:()->Unit) {
    var document by remember {mutableStateOf<String?>(null)}
    val files=remember {linkedMapOf("Third-party notices" to "THIRD-PARTY-NOTICES.txt", "Runtime library notices" to "RUNTIME-NOTICES.txt", "Apache Guacamole notice" to "NOTICE",
        "Apache Guacamole license" to "LICENSE", "TweetNaCl license" to "TWEETNACL-LICENSE.txt", "Cloudflare reference license" to "CLOUDFLARED-LICENSE.txt")}
    val text=remember(document){document?.let{runCatching{context.assets.open("session/${files.getValue(it)}").bufferedReader().use{r->r.readText()}}.getOrDefault("License text could not be opened.")}}
    AlertDialog(onDismissRequest=close,containerColor=MaterialTheme.colorScheme.surface,
        title={Text(document?:"GuacAndroid ${BuildConfig.VERSION_NAME}")},
        text={Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(text!=null)Text(text,style=MaterialTheme.typography.bodySmall) else {
                Text("An unofficial Android client for Apache Guacamole with touch-friendly remote desktop controls.")
                Text("Independently developed. Not a product of, endorsed by, or affiliated with the Apache Software Foundation.")
                Text("Uses the official Apache Guacamole 1.6.0 client library. Apache Guacamole and Apache are trademarks of the Apache Software Foundation.",style=MaterialTheme.typography.bodySmall)
                if(BuildConfig.PROJECT_URL.isNotEmpty())TextButton(onClick={runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(BuildConfig.PROJECT_URL)))}}){Text("Project source and support")}
                else Text("Source, support and project licensing information are included with your download.",style=MaterialTheme.typography.bodySmall)
                files.keys.forEach{name->TextButton(onClick={document=name}){Text(name)}}
            }
        }},confirmButton={TextButton(onClick=close){Text("Close")}},
        dismissButton={if(document!=null)TextButton(onClick={document=null}){Text("Back")}})
}
