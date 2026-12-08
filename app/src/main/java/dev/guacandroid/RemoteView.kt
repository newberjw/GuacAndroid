package dev.guacandroid

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.*
import android.view.inputmethod.*
import android.webkit.*
import android.widget.FrameLayout
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject
import java.io.ByteArrayInputStream

@SuppressLint("SetJavaScriptEnabled")
class RemoteController(context: Context, api: GuacamoleApi, auth: LoginSession, connection: RemoteConnection,
                       private var desktop: DesktopSettings = DesktopSettings(),
                       private val modifierPolicy: String = "sticky",
                       private val lifecycle: (JSONObject) -> Unit) {
    val context=android.content.MutableContextWrapper(context.applicationContext)
    private val appContext=context.applicationContext
    private var uiOwner:Any?=null
    private var listener:((JSONObject)->Unit)?=null
    private val latest=linkedMapOf<String,JSONObject>()
    val sessionState get()=latest["status"]?.optString("state").orEmpty()
    var inputMode="trackpad";private set
    private var visible=true
    private val localId=java.util.UUID.randomUUID().toString().take(8)
    private fun event(j:JSONObject) {
        val type=j.optString("type")
        if(type=="requiredDone" || (type=="status" && j.optString("state") in setOf("error","disconnected")))latest.remove("required")
        if(type=="status" && latest["status"]?.optString("state")=="error")return
        if(type!="authCheck")latest[type]=j
        lifecycle(j);listener?.invoke(j)
    }
    fun attach(activity:MainActivity,callback:(JSONObject)->Unit){
        context.baseContext=activity;uiOwner=activity;listener=callback
        latest.values.toList().forEach(callback)
    }
    fun detach(activity:MainActivity){if(uiOwner===activity){release();listener=null;uiOwner=null;context.baseContext=appContext}}
    fun takeView():android.view.View{(view.parent as? android.view.ViewGroup)?.removeView(view);return view}
    fun foreground(value:Boolean){
        visible=value;record("Attempt=$localId visible=$value")
        if(!value){release();hideKeyboard()}
        command(JSONObject().put("type","foreground").put("visible",value))
    }
    fun stopTransport(){main.removeCallbacks(startupTimeout);files.close();release();transport.close();ended=true}
    fun halt(message:String){stopTransport();event(JSONObject().put("type","status").put("state","error").put("message",message))}
    companion object { const val ORIGIN = "https://appassets.androidplatform.net"; const val PAGE = "$ORIGIN/session/index.html" }
    private val main = Handler(Looper.getMainLooper())
    private var disposed = false
    private var disposing = false
    private val disposedCallbacks=mutableListOf<()->Unit>()
    private var ended = false
    val running get()=!ended && !disposing && !disposed
    private var ready = false
    private val diagnosticEvents=ArrayDeque<String>()
    private var audioDiagnostic="Audio not initialized"
    private var displayDiagnostic="Desktop dimensions pending"
    private var paintDiagnostic="Canvas paint coverage not sampled"
    private var boundsDiagnostic="CSS display bounds pending"
    private var chromeDiagnostic="Controls closed"
    fun chromeState(expanded:Boolean,bars:Boolean){chromeDiagnostic="Controls ${if(expanded)"open" else "closed"}; system bars ${if(bars)"requested visible" else "immersive"}"}
    private val born=android.os.SystemClock.elapsedRealtime()
    private fun record(value:String) {
        if(diagnosticEvents.size>=32)diagnosticEvents.removeFirst()
        diagnosticEvents.addLast("${(android.os.SystemClock.elapsedRealtime()-born)/1000}s $value")
        if(BuildConfig.DEBUG) android.util.Log.i("GuacAndroid",value)
    }
    fun geometryDiagnostics():String = "$chromeDiagnostic\n${viewportInfo()}\n$displayDiagnostic\n$boundsDiagnostic\n$paintDiagnostic"
    fun diagnostics():String = "GuacAndroid ${BuildConfig.VERSION_NAME}; Android ${android.os.Build.VERSION.SDK_INT}; WebView ${WebViewCompat.getCurrentWebViewPackage(context)?.versionName ?: "unknown"}\nTransport: WebSocket\n${geometryDiagnostics()}\n$audioDiagnostic\n"+diagnosticEvents.joinToString("\n")
    private var nativeTouches=0L
    private var bridgeMouse=0L
    private var bridgeKeys=0L
    private var acceptedMouse=0L
    fun captureDiagnostics(done:(String)->Unit) {
        val base=diagnostics()+"\nNative touch events=$nativeTouches; bridge mouse packets=$bridgeMouse; bridge key packets=$bridgeKeys; socket accepted mouse=$acceptedMouse; visible=$visible; ready=$ready; ended=$ended"
        if(disposed || !ready){done(base+"\nInput snapshot unavailable");return}
        var finished=false
        fun finish(value:String){if(!finished){finished=true;done(value)}}
        val timeout=Runnable{finish(base+"\nInput snapshot timed out")}
        main.postDelayed(timeout,2000)
        web.evaluateJavascript("JSON.stringify(window.inputDiagnostics())") { raw ->
            main.removeCallbacks(timeout)
            val result=runCatching {
                val j=JSONObject(org.json.JSONTokener(raw).nextValue().toString())
                val counts=listOf("starts","moves","ends","cancels","forwarded","blocked","invalid","motionChanges","cursorUpdates","serverMouse","serverMouseMatches","epoch","planeWidth","planeHeight").joinToString("; "){"$it=${j.optLong(it,0).coerceAtLeast(0)}"}
                val flags=listOf("ready","connected","rendered","required","terminal","foreground","hidden","hit","pointerFinite","cursorMatchesPointer").joinToString("; "){"$it=${j.optBoolean(it)}"}
                val mode=j.optString("mode").takeIf{it in setOf("trackpad","direct","pan")}?:"unknown"
                val block=j.optString("lastBlock").takeIf{it in setOf("none","retired","not-ready","background","gesture")}?:"unknown"
                "\nInput mode=$mode; last block=$block\n$counts\n$flags"
            }.getOrDefault("\nInput snapshot unavailable")
            finish(base+result)
        }
    }
    val web = WebView(this.context)
    val ime = RemoteImeView(this.context, ::command)
    private var imeWasVisible=false
    // WebView still receives gestures, but must not steal focus from the native
    // InputConnection while the user navigates with the Android keyboard open.
    private fun keyboardFocus(keep:Boolean){web.isFocusable=!keep;web.isFocusableInTouchMode=!keep}
    val files=RemoteFiles(appContext,::command)
    val view = FrameLayout(this.context)
    @SuppressLint("ClickableViewAccessibility") // Non-consuming observer: WebView retains all click/accessibility handling.
    private fun observeTouches(){web.setOnTouchListener { _, _ -> nativeTouches++; false }}
    private fun viewportInfo():String {
        val xy=IntArray(2);web.getLocationInWindow(xy)
        val insets=androidx.core.view.ViewCompat.getRootWindowInsets(web)
        fun rect(v:View?):String{if(v==null)return "unknown";val p=IntArray(2);v.getLocationInWindow(p);return "${v.width}x${v.height} at ${p[0]},${p[1]}"}
        val content=(web.rootView.findViewById<View>(android.R.id.content) as? android.view.ViewGroup)?.getChildAt(0)
        fun area(type:Int)=insets?.getInsets(type)?.let{"${it.left},${it.top},${it.right},${it.bottom}"}?:"unknown"
        return "Window ${web.rootView.width} x ${web.rootView.height}; WebView ${web.width} x ${web.height} at ${xy[0]},${xy[1]}; density ${web.resources.displayMetrics.density}\n"+
            "Compose ${rect(content)}; remote container ${rect(view)}; native scroll ${web.scrollX},${web.scrollY}\n"+
            "Insets L,T,R,B: bars ${area(androidx.core.view.WindowInsetsCompat.Type.systemBars())}; cutout ${area(androidx.core.view.WindowInsetsCompat.Type.displayCutout())}; gestures ${area(androidx.core.view.WindowInsetsCompat.Type.systemGestures())}; IME ${area(androidx.core.view.WindowInsetsCompat.Type.ime())}, visible=${insets?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())}"
    }
    private fun publishSafeArea() {
        val insets=androidx.core.view.ViewCompat.getRootWindowInsets(web)?:return
        val keyboardVisible=insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
        if(keyboardVisible)imeWasVisible=true
        else if(imeWasVisible){imeWasVisible=false;keyboardFocus(false)}
        command(JSONObject().put("type","typingIme").put("visible",insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) && ime.hasFocus()))
        val safe=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.displayCutout() or androidx.core.view.WindowInsetsCompat.Type.systemGestures() or androidx.core.view.WindowInsetsCompat.Type.systemBars())
        val xy=IntArray(2);web.getLocationInWindow(xy)
        command(JSONObject().put("type","safeArea")
            .put("left",(safe.left-xy[0]).coerceAtLeast(0)).put("top",(safe.top-xy[1]).coerceAtLeast(0))
            .put("right",(xy[0]+web.width-web.rootView.width+safe.right).coerceAtLeast(0))
            .put("bottom",(xy[1]+web.height-web.rootView.height+safe.bottom).coerceAtLeast(0)))
    }
    private val startupTimeout: Runnable = Runnable {
        if(!disposed && !disposing && !ended) {
            transport.close();ended=true
            event(JSONObject().put("type","status").put("state","error").put("message","The remote session did not become ready in time. Reconnect explicitly."))
        }
    }
    private val transport: RemoteTransport = RemoteTransport(api, auth, connection) { type, data, code ->
        main.post { if (!disposed && !disposing && !ended) {
            if(type=="authCheck"){event(JSONObject().put("type","authCheck"));return@post}
            if(type in setOf("open","error","close"))record("Transport $type code=$code")
            if (type == "error") { main.removeCallbacks(startupTimeout); event(JSONObject().put("type", "status").put("state", "error").put("message", data)) }
            web.evaluateJavascript("window.transportEvent(${JSONObject().put("type", type).put("data", data).put("code", code)});", null)
        } }
    }
    init {
        view.setBackgroundColor(Color.rgb(16, 22, 25))
        view.addView(web, FrameLayout.LayoutParams(-1, -1))
        view.addView(ime, FrameLayout.LayoutParams(1, 1))
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        web.setBackgroundColor(Color.rgb(16, 22, 25))
        web.isSaveEnabled = false
        observeTouches()
        web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT,false)
        // Reconcile after the native layout, not from stale dimensions during an inset animation.
        fun updateViewport(){web.post{publishSafeArea();command("viewportChanged")}}
        web.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->updateViewport()}
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(view){_,insets->updateViewport();insets}
        web.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        web.settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            domStorageEnabled = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_NO_CACHE
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
            // Playback follows the native user selecting a desktop. This WebView can load only our assets.
            mediaPlaybackRequiresUserGesture = false
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false)
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                val path = request.url.path
                if (request.method == "GET" && request.url.scheme == "https" && request.url.host == "appassets.androidplatform.net"
                    && request.url.port in setOf(-1,443) && request.url.userInfo == null && request.url.query == null
                    && path in setOf("/session/index.html", "/session/session.js", "/session/session.css", "/session/viewport.js", "/session/caret.js", "/session/typing.js", "/session/keys.js", "/session/clipboard.js", "/session/files.js", "/session/audio.js", "/session/progress.js", "/session/scroll.js", "/session/guacamole-1.6.0.js")) {
                    // Use only a fixed allowlist of bundled assets. Never fall back to the network.
                    val name = path!!.removePrefix("/session/")
                    val mime = if(name.endsWith(".js")) "application/javascript" else if(name.endsWith(".css")) "text/css" else "text/html"
                    return WebResourceResponse(mime, "utf-8", 200, "OK", mapOf("Cache-Control" to "no-store", "X-Content-Type-Options" to "nosniff"), context.assets.open("session/$name"))
                }
                return WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(byteArrayOf()))
            }
            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) { handler.cancel() }
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if(request.isForMainFrame) event(JSONObject().put("type","status").put("state","error").put("message","The bundled session page could not load."))
            }
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                transport.close(); ended = true
                event(JSONObject().put("type", "status").put("state", "error").put("message", "The renderer stopped. Reconnect explicitly."))
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) { request.deny() }
            override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                // Never log page content, tokens, clipboard contents or remote input.
                if (consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    // Console output is not a tunnel state change. Chromium may log recoverable errors.
                    record("WebView console error line=${consoleMessage.lineNumber()}")
                }
                return true
            }
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            ended = true
            event(JSONObject().put("type", "status").put("state", "error").put("message", "Update Android System WebView to use the origin-checked session bridge."))
        } else {
            installBridge()
            main.postDelayed(startupTimeout,50000)
            web.loadUrl(PAGE)
        }
    }
    @SuppressLint("RequiresFeature") // Called only after the explicit feature check above.
    private fun installBridge() {
        WebViewCompat.addWebMessageListener(web, "GuacBridge", setOf(ORIGIN)) { _, message, sourceOrigin, mainFrame, _ ->
            if (disposed || disposing || !mainFrame || sourceOrigin.toString().trimEnd('/') != ORIGIN || web.url != PAGE) return@addWebMessageListener
            val data = message.data ?: return@addWebMessageListener
            if (data.length > 2 * 1024 * 1024) return@addWebMessageListener
            try {
                val j = JSONObject(data)
                when (j.optString("type")) {
                    "fileSystems","fileDirectory","fileStatus","fileOffer","fileUploadStarted","fileDone","fileChunk","fileEnd","fileRead" -> files.event(j)
                    "ready" -> { ready = true;command(JSONObject().put("type","foreground").put("visible",visible)); publishSafeArea(); command(desktop.json()); command(JSONObject().put("type","modifierMode").put("mode",modifierPolicy)); val prefs=context.getSharedPreferences("session-controls",Context.MODE_PRIVATE);command(JSONObject().put("type","pointerSpeed").put("value",prefs.getFloat("pointer-speed",1f)));command(JSONObject().put("type","scrollSpeed").put("value",prefs.getFloat("scroll-speed",1f)));command(JSONObject().put("type","audio").put("enabled",prefs.getBoolean("remote-audio",true)));command(TypingViewSettings.read(prefs).json()) }
                    "open" -> if (ready && !ended) transport.open(j.optDouble("width", 1280.0).toInt(), j.optDouble("height", 720.0).toInt(), j.optDouble("dpi", 96.0).toInt(),(j.optJSONArray("audio")?:org.json.JSONArray()).let{a->(0 until minOf(a.length(),2)).map{a.optString(it)}.filter{it in setOf("audio/L8","audio/L16")}.distinct()})
                    "send" -> if (ready && !ended) {
                        val instruction=j.getString("data")
                        if(instruction.startsWith("5.mouse,"))bridgeMouse++
                        if(instruction.startsWith("3.key,"))bridgeKeys++
                        if(transport.send(instruction) && instruction.startsWith("5.mouse,"))acceptedMouse++
                    }
                    "close" -> { transport.close(); ended = true }
                    "bounds" -> {
                        fun number(value:Double)=(kotlin.math.round(value*100)/100).toString()
                        fun rect(name:String):String {val r=j.optJSONObject(name)?:return "unknown";return "${number(r.optDouble("width",0.0))}x${number(r.optDouble("height",0.0))} at ${number(r.optDouble("x",0.0))},${number(r.optDouble("y",0.0))}"}
                        boundsDiagnostic="CSS viewport [${rect("viewport")}]; display [${rect("display")}]\n"+
                            "Canvas [${rect("canvas")}]; backing ${j.optInt("backingWidth")}x${j.optInt("backingHeight")}; visual ${number(j.optDouble("visualWidth"))}x${number(j.optDouble("visualHeight"))}; page scroll ${number(j.optDouble("scrollX"))},${number(j.optDouble("scrollY"))}"
                    }
                    "paintCoverage" -> {
                        val coverage=j.optJSONArray("coverage");val clips=j.optJSONArray("clips")
                        val rows=(0 until minOf(coverage?.length()?:0,3)).joinToString("; "){i->val c=coverage!!.optJSONObject(i);"last=${c?.optInt("last",-1)} opaque=${c?.optInt("opaque",0)}"}
                        val bounds=(0 until minOf(clips?.length()?:0,6)).joinToString("; "){i->val c=clips!!.optJSONObject(i);"${c?.optInt("width",0)}x${c?.optInt("height",0)}"}
                        paintDiagnostic="Layout zoom; alpha columns L/C/R height=${j.optInt("height")}: $rows; layer bounds: $bounds"
                    }
                    "audio", "status", "geometry", "modifiers", "resolution", "requiredDone", "released", "pointerReleased", "clipboardStatus", "typingStatus" -> {
                        if(j.optString("type")=="audio") {
                            val state=j.optString("state").takeIf{it in setOf("waiting","offered","receiving","muted","unsupported","suspended","failed","unavailable","closed")}?:"unknown"
                            audioDiagnostic="Audio: $state; offered=${j.optLong("offered").coerceAtLeast(0)}; unsupported=${j.optLong("unsupported").coerceAtLeast(0)}; chunks=${j.optLong("chunks").coerceAtLeast(0)}; bytes=${j.optLong("bytes").coerceAtLeast(0)}; ended=${j.optLong("ended").coerceAtLeast(0)}"
                        }
                        if(j.optString("type")=="geometry") {
                            val mode=j.optString("view").takeIf{it in setOf("fit","fill","actual","custom")} ?: "unknown"
                            displayDiagnostic="Desktop ${j.optInt("width")} x ${j.optInt("height")}; physical zoom ${kotlin.math.round(j.optDouble("scale",1.0)*100).toInt()}%; view=$mode; CSS viewport ${j.optInt("vw")} x ${j.optInt("vh")}; offset ${j.optInt("x")},${j.optInt("y")}; DPR ${j.optDouble("dpr",1.0)}"
                        }
                        if(j.optString("type")=="status") {
                            val state=j.optString("state").takeIf{it in setOf("idle","connecting","waiting","credentials","connected","unstable","disconnecting","disconnected","error")} ?: "unknown"
                            if(state in setOf("connected","credentials","error","disconnected"))main.removeCallbacks(startupTimeout)
                            // A native watchdog also covers a stalled renderer after a credential prompt.
                            if(state=="waiting"){main.removeCallbacks(startupTimeout);main.postDelayed(startupTimeout,50000)}
                            record("Session state=$state code=${j.optInt("code",0)}")
                        }
                        event(j)
                    }
                    "scriptWarning" -> {
                        val source=j.optString("source").takeIf{it in setOf("glue","guacamole","promise")} ?: "other"
                        record("Script warning source=$source line=${j.optInt("line")} column=${j.optInt("column")}")
                        event(JSONObject().put("type","scriptWarning"))
                    }
                    "required" -> {
                        try { val fields=RemoteCredentials.fields(j.getJSONArray("fields"));record("Remote credential challenge fields=${fields.size}");event(j) }
                        catch(_:Exception) { event(JSONObject().put("type","status").put("state","error")
                            .put("message","This connection requested unsupported sign-in fields. This version supports username, password and domain.")) }
                    }
                    "clipboard" -> if (j.optString("text").length <= 65536) event(j)
                }
            } catch (_: Exception) {
                event(JSONObject().put("type", "status").put("state", "error").put("message", "The session bridge could not process a message."))
            }
        }
    }
    fun command(value: JSONObject) {
        if(value.optString("type")=="mode")inputMode=value.optString("mode","trackpad")
        if (!BuildConfig.DEBUG && value.optString("type")=="inspectDisplay") return
        if (!disposed && ready) {
            if(value.optString("type")=="arguments")record("Remote credential response submitted")
            web.evaluateJavascript("window.command($value);", null)
        }
    }
    fun command(type: String) = command(JSONObject().put("type", type))
    fun configure(settings: DesktopSettings) { desktop=settings; command(settings.json()) }
    fun keyboard() {
        val shown=androidx.core.view.ViewCompat.getRootWindowInsets(web)?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())==true
        command(JSONObject().put("type","typingFocus").put("alreadyVisible",shown))
        keyboardFocus(true);ime.requestFocus(); (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(ime, InputMethodManager.SHOW_IMPLICIT)
    }
    fun hideKeyboard() { ime.flushComposition();keyboardFocus(false); (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(ime.windowToken, 0) }
    fun release() { ime.clearComposition(); command("release") }
    fun dispose(done:()->Unit={}) {
        if(disposed){done();return}
        disposedCallbacks+=done
        if(disposing)return
        disposing=true;listener=null;uiOwner=null;context.baseContext=appContext;main.removeCallbacks(startupTimeout)
        files.close();release();hideKeyboard();command("disconnect")
        main.postDelayed({transport.close {
            disposed=true
            if(WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER))WebViewCompat.removeWebMessageListener(web,"GuacBridge")
            web.stopLoading();view.removeAllViews();web.destroy()
            val callbacks=disposedCallbacks.toList();disposedCallbacks.clear();callbacks.forEach{it()}
        }},150)
    }
}

/** A single IME path: composition stays local, committed text is sent once as Guacamole keysyms. */
@SuppressLint("ViewConstructor") // This programmatic view requires its session callback; it is never inflated from XML.
class RemoteImeView(context: Context, private val send: (JSONObject) -> Unit) : View(context) {
    private var composing = ""
    private val physicalKeys = mutableMapOf<Int, Int>()
    init { isFocusable = true; isFocusableInTouchMode = true; importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO; isSaveEnabled = false }
    override fun onCheckIsTextEditor() = true
    fun clearComposition() { composing = "" }
    fun flushComposition() { if (composing.isNotEmpty()) { text(composing); composing = "" } }
    private fun text(value: String) { if(value.isNotEmpty()) send(JSONObject().put("type", "text").put("text", value.take(65536))) }
    private fun key(value: Int) = send(JSONObject().put("type", "key").put("key", value))
    override fun onCreateInputConnection(info: EditorInfo): InputConnection {
        info.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        info.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_ACTION_NONE
        info.initialSelStart = 0; info.initialSelEnd = 0
        return object : BaseInputConnection(this, false) {
            override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean { composing = text?.toString().orEmpty(); return true }
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean { composing = ""; text(text?.toString().orEmpty()); return true }
            override fun finishComposingText(): Boolean { flushComposition(); return true }
            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                if (composing.isNotEmpty()) composing = composing.dropLast(beforeLength.coerceAtMost(composing.length))
                else repeat(beforeLength.coerceIn(0, 100)) { key(0xFF08) }
                repeat(afterLength.coerceIn(0, 100)) { key(0xFFFF) }; return true
            }
            override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int) = deleteSurroundingText(beforeLength, afterLength)
            override fun sendKeyEvent(event: KeyEvent): Boolean = dispatchKeyEvent(event)
            override fun performEditorAction(actionCode: Int): Boolean { flushComposition(); key(0xFF0D); return true }
            override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence = composing.takeLast(n)
            override fun getTextAfterCursor(n: Int, flags: Int): CharSequence = ""
            override fun getSelectedText(flags: Int): CharSequence = ""
        }
    }
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val sym = specialKey(keyCode) ?: event.getUnicodeChar(event.metaState).takeIf { it > 0 }?.let { if(it <= 255) it else 0x01000000 or it }
        if (sym != null) { physicalKeys[keyCode] = sym; send(JSONObject().put("type", "keyDown").put("key", sym)); return true }
        return super.onKeyDown(keyCode, event)
    }
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val sym = physicalKeys.remove(keyCode) ?: specialKey(keyCode)
        if(sym != null) { send(JSONObject().put("type", "keyUp").put("key", sym)); return true }
        return super.onKeyUp(keyCode, event)
    }
    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        if(!gainFocus) { clearComposition(); physicalKeys.clear(); send(JSONObject().put("type", "release")) }
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
    }
    private fun specialKey(code: Int): Int? = when(code) {
        KeyEvent.KEYCODE_DEL -> 0xFF08; KeyEvent.KEYCODE_FORWARD_DEL -> 0xFFFF; KeyEvent.KEYCODE_ENTER -> 0xFF0D
        KeyEvent.KEYCODE_TAB -> 0xFF09; KeyEvent.KEYCODE_ESCAPE -> 0xFF1B
        KeyEvent.KEYCODE_DPAD_LEFT -> 0xFF51; KeyEvent.KEYCODE_DPAD_UP -> 0xFF52; KeyEvent.KEYCODE_DPAD_RIGHT -> 0xFF53; KeyEvent.KEYCODE_DPAD_DOWN -> 0xFF54
        KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> 0xFFE3
        KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> 0xFFE9
        KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> 0xFFE1
        KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT -> 0xFFEB
        else -> null
    }
}
