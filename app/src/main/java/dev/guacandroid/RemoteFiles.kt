package dev.guacandroid

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.Executors

/** SAF-only files. A single worker owns streams; one acknowledged chunk is in flight. */
class RemoteFiles(context:Context,private val command:(JSONObject)->Unit) {
    data class System(val id:Int,val name:String)
    data class Entry(val path:String,val directory:Boolean)
    var systems by mutableStateOf<List<System>>(emptyList());private set
    var entries by mutableStateOf<List<Entry>>(emptyList());private set
    var systemId by mutableStateOf(0);private set
    var directory by mutableStateOf("");private set
    var offerId by mutableStateOf(0);private set
    var offerName by mutableStateOf("");private set
    var busy by mutableStateOf(false);private set
    var message by mutableStateOf("No file capability advertised. Server-initiated downloads will appear here.");private set
    var bytes by mutableStateOf(0L);private set
    private val resolver=context.applicationContext.contentResolver
    private val main=Handler(Looper.getMainLooper())
    private val worker=Executors.newSingleThreadExecutor()
    @Volatile private var generation=0L
    private var transferId=0
    private var input:InputStream?=null
    private var output:OutputStream?=null
    private var destination:Uri?=null
    @Volatile private var descriptor:android.os.ParcelFileDescriptor?=null
    private var signal:android.os.CancellationSignal?=null
    private var count=0L
    private var closed=false
    private var pendingUpload:Pair<Int,String>?=null
    companion object {
        const val LIMIT=2L*1024*1024*1024
        fun safeName(value:String):String {
            val leaf=value.replace('\\','/').substringAfterLast('/').replace(Regex("[\\p{Cntrl}<>:\"/\\\\|?*]"),"_").trim().trimEnd('.')
            return leaf.take(100).takeIf{it.isNotBlank()&&it!="."&&it!=".."}?:"download.bin"
        }
        fun uploadName(value:String):String {
            val name=safeName(value);val split=name.lastIndexOf('.').takeIf{it>0}?:name.length
            return name.take(split)+"-"+java.util.UUID.randomUUID().toString().take(12)+name.substring(split)
        }
    }
    private fun send(type:String,id:Int=transferId)=JSONObject().put("type",type).put("id",id)
    private fun cleanup(deletePartial:Boolean) {
        runCatching{input?.close()};input=null
        runCatching{output?.close()};output=null
        runCatching{descriptor?.close()};descriptor=null
        if(deletePartial)destination?.let{runCatching{DocumentsContract.deleteDocument(resolver,it)}}
        destination=null
    }
    private fun reset(success:Boolean,text:String) {
        generation++;busy=false;offerId=0;message=text
        signal?.cancel();signal=null
        // Close the descriptor independently of a provider read/write blocked on the worker.
        runCatching{descriptor?.close()}
        worker.execute{cleanup(!success)}
    }
    fun cancel() {if(closed)return;command(send("fileCancel"));reset(false,"Cancelled. Partial downloads are removed where the provider permits; partial remote uploads may remain.")}
    fun close() {if(closed)return;pendingUpload=null;cancel();closed=true;worker.shutdown()}
    fun browse(id:Int,path:String="/") {if(busy||offerId!=0)return;command(send("fileBrowse",id).put("path",path))}
    fun download(path:String) {if(busy||offerId!=0)return;command(send("fileDownload",systemId).put("path",path))}
    fun save(uri:Uri?,id:Int) {
        if(closed||id<=0||id!=offerId){if(uri!=null)java.util.concurrent.ForkJoinPool.commonPool().execute{runCatching{DocumentsContract.deleteDocument(resolver,uri)}};return}
        if(uri==null){cancel();return}
        transferId=id;offerId=0;busy=true;bytes=0;val token=++generation
        val cancellation=android.os.CancellationSignal();signal=cancellation
        worker.execute {
            try {
                cleanup(true);destination=uri
                val fd=resolver.openFileDescriptor(uri,"w",cancellation)?:error("provider");descriptor=fd
                output=android.os.ParcelFileDescriptor.AutoCloseOutputStream(fd);count=0
                main.post{if(generation==token){message="Downloading…";command(send("fileAccept",id))}}
            }catch(_:Exception){main.post{if(generation==token){command(send("fileCancel"));reset(false,"Cannot open the selected document for writing.")}}}
        }
    }
    fun prepareUpload():Boolean {
        if(closed||busy||offerId!=0||directory.isEmpty())return false
        pendingUpload=systemId to directory;return true
    }
    fun upload(uri:Uri?) {
        val selection=pendingUpload;pendingUpload=null
        if(selection==null||selection!=(systemId to directory))return
        if(uri==null||closed||busy||offerId!=0||directory.isEmpty())return
        busy=true;bytes=0;transferId=0;val token=++generation;val targetId=systemId;val path=directory
        val cancellation=android.os.CancellationSignal();signal=cancellation
        worker.execute {
            try {
                cleanup(true)
                var name="upload.bin";var size=-1L
                resolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE),null,null,null)?.use{c->if(c.moveToFirst()){
                    val n=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(n>=0)name=c.getString(n)?:name
                    val s=c.getColumnIndex(OpenableColumns.SIZE);if(s>=0&&!c.isNull(s))size=c.getLong(s)
                }}
                require(size<=LIMIT)
                val fd=resolver.openFileDescriptor(uri,"r",cancellation)?:error("provider");descriptor=fd
                input=android.os.ParcelFileDescriptor.AutoCloseInputStream(fd);count=0
                val safe=uploadName(name)
                main.post{if(generation==token){message="Uploading as $safe (unique name)…";command(send("fileUpload",targetId).put("path",path).put("name",safe))}}
            }catch(_:Exception){main.post{if(generation==token)reset(false,"Cannot read this document, or it exceeds the 2 GiB transfer limit.")}}
        }
    }
    fun event(j:JSONObject) {
        if(closed)return
        when(j.optString("type")) {
            "fileSystems"->{val a=j.optJSONArray("items");systems=(0 until minOf(a?.length()?:0,16)).mapNotNull{a?.optJSONObject(it)?.let{v->System(v.optInt("id"),safeName(v.optString("name")))}};if(systems.none{it.id==systemId}){directory="";entries=emptyList()}}
            "fileDirectory"->{systemId=j.optInt("id");directory=j.optString("path").take(1024);val a=j.optJSONArray("items");entries=(0 until minOf(a?.length()?:0,256)).mapNotNull{a?.optJSONObject(it)?.let{v->Entry(v.optString("path").take(1024),v.optBoolean("directory"))}}}
            "fileStatus"->message=j.optString("message").take(512)
            "fileOffer"->{offerId=j.optInt("id");offerName=safeName(j.optString("name"));message="Download offered: $offerName. Choose Save download in Session controls."}
            "fileUploadStarted"->transferId=j.optInt("id")
            "fileDone"->{if(j.optInt("id")==transferId||!busy)reset(j.optBoolean("ok"),j.optString("message").take(512))}
            "fileChunk"->{
                val id=j.optInt("id");if(!busy||id!=transferId)return
                val data=j.optString("data");if(data.length>87384){cancel();return};val token=generation
                worker.execute {
                    try {
                        val buffer=Base64.decode(data,Base64.NO_WRAP);require(buffer.size<=65536&&count+buffer.size<=LIMIT)
                        (output?:error("closed")).write(buffer);count+=buffer.size;val total=count
                        main.post{if(generation==token){bytes=total;command(send("fileWritten",id))}}
                    }catch(_:Exception){main.post{if(generation==token){command(send("fileCancel"));reset(false,"Download write failed or exceeded the 2 GiB limit; partial document cleanup requested.")}}}
                }
            }
            "fileEnd"->{
                if(!busy||j.optInt("id")!=transferId)return;val token=generation
                worker.execute {
                    val ok=runCatching{output?.flush();output?.close();output=null}.isSuccess
                    main.post{if(generation==token)reset(ok,if(ok)"Download saved ($bytes bytes)." else "Could not finish saving the download; partial document cleanup requested.")}
                }
            }
            "fileRead"->{
                val id=j.optInt("id");if(!busy||id!=transferId)return;val token=generation
                worker.execute {
                    try {
                        val buffer=ByteArray(4096);val n=(input?:error("closed")).read(buffer);if(n>0)count+=n;require(count<=LIMIT)
                        val total=count;val data=if(n>0)Base64.encodeToString(buffer,0,n,Base64.NO_WRAP) else ""
                        main.post{if(generation==token){bytes=total;command(send("fileUploadChunk",id).put("data",data).put("eof",n<0))}}
                    }catch(_:Exception){main.post{if(generation==token){command(send("fileCancel"));reset(false,"Upload read failed or exceeded the 2 GiB limit. A partial remote file may remain.")}}}
                }
            }
        }
    }
}
