package dev.guacandroid

import okhttp3.*
import java.util.concurrent.TimeUnit

/** WebSocket I/O only. Apache's WebSocketTunnel still owns parsing, pings and protocol state. */
class RemoteTransport(private val api: GuacamoleApi, private val session: LoginSession,
                      private val connection: RemoteConnection, private val emit: (String, String, Int) -> Unit) {
    private var socket: WebSocket? = null
    @Volatile private var generation = 0
    private var started = false
    @Volatile private var closing = false
    private val completion=mutableListOf<()->Unit>()
    private val main=android.os.Handler(android.os.Looper.getMainLooper())
    @Synchronized private fun finished(webSocket:WebSocket?) {
        if(webSocket!=null && socket!==webSocket)return
        socket=null
        val callbacks=completion.toList();completion.clear()
        callbacks.forEach{main.post(it)}
    }
    private val client = api.http.newBuilder().callTimeout(0, TimeUnit.SECONDS).readTimeout(0, TimeUnit.SECONDS).build()

    @Synchronized fun open(width: Int, height: Int, dpi: Int, audio:List<String> = emptyList()) {
        if (started || closing) return
        started = true
        val epoch = ++generation
        val request = try { api.authorize(session, Request.Builder().url(api.tunnelUrl(session, connection, width, height, dpi,audio))
            .header("Sec-WebSocket-Protocol", "guacamole")).build() }
        catch(e: Exception) { if(SessionFailure.invalidates(e))emit("authCheck","",0);emit("error", safeError(e), 1006); return }
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (epoch != generation) { webSocket.close(1000, null); return }
                if (response.header("Sec-WebSocket-Protocol") != "guacamole") {
                    webSocket.cancel(); emit("error", "Server did not negotiate the Guacamole WebSocket protocol.", 1002)
                } else {
                    if(BuildConfig.DEBUG) android.util.Log.i("GuacAndroid", "WebSocket transport opened")
                    emit("open", "", 0)
                }
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (epoch == generation) {
                    if (text.length > 4 * 1024 * 1024) { webSocket.cancel(); emit("error", "Tunnel message exceeded the safety limit.", 1009) }
                    else emit("message", text, 0)
                }
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(code, null) }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (epoch == generation) emit("close", reason.toIntOrNull()?.toString() ?: "", code)
                if(closing)finished(webSocket)
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if(closing){response?.close();finished(webSocket);return}
                if(epoch!=generation){response?.close();return}
                if(BuildConfig.DEBUG) android.util.Log.w("GuacAndroid", "WebSocket failure type=${t.javaClass.simpleName} http=${response?.code ?: 0}")
                if(response?.code in setOf(401,403) || (session.access!=null && response?.code in 300..399))emit("authCheck","",0)
                if (epoch == generation) emit("error", when {
                    response?.code in 300..399 -> "Tunnel redirected. Checking server authorization; sign in again if requested."
                    response?.code == 403 || response?.code == 401 -> "Tunnel access was denied. Checking whether server sign-in has expired."
                    response != null -> "WebSocket tunnel failed (HTTP ${response.code}). Check server/proxy WebSocket support."
                    else -> safeError(t)
                }, 1006)
                response?.close()
            }
        })
    }
    @Synchronized fun send(data: String):Boolean {
        if(data.length>1024*1024)return false
        val accepted=socket?.send(data)
        if(accepted==false)emit("error", "Tunnel send queue is full or closed.", 1006)
        return accepted==true
    }
    @Synchronized fun close(done:()->Unit={}) {
        completion+=done
        if(closing){if(socket==null)finished(null);return}
        closing=true;++generation
        val current=socket
        if(current==null){finished(null);return}
        if(!current.close(1000,null)){current.cancel();finished(current);return}
        // Do not start a replacement tunnel until this socket closes or is cancelled.
        main.postDelayed({synchronized(this){if(socket===current){current.cancel();finished(current)}}},1500)
    }
}
