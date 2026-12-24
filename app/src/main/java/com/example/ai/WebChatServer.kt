package com.example.ai

import android.content.Context
import android.util.Log
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface

class WebChatServer(
    port: Int = DEFAULT_PORT,
    private val onGenerate: suspend (String) -> String
) : NanoHTTPD("0.0.0.0", port) {

    companion object {
        private const val TAG = "WebChatServer"
        const val DEFAULT_PORT = 8080
        private const val SOCKET_TIMEOUT_MS = 60_000

        @Volatile
        private var activeServer: WebChatServer? = null

        @Volatile
        private var pausedRemoteControl: Boolean = false

        @Volatile
        private var appContextRef: Context? = null

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _serverUrl = MutableStateFlow("")
        val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

        private val _lastError = MutableStateFlow<String?>(null)
        val lastError: StateFlow<String?> = _lastError.asStateFlow()

        @Synchronized
        fun start(
            context: Context,
            port: Int = DEFAULT_PORT,
            onGenerate: suspend (String) -> String
        ): Boolean {
            val appCtx = context.applicationContext
            appContextRef = appCtx

            if (activeServer != null && _isRunning.value) {
                if (_serverUrl.value.isBlank()) {
                    _serverUrl.value = "http://${getLocalIpAddress() ?: "127.0.0.1"}:$port"
                }
                return true
            }

            return try {
                // Bebaskan port 8080 jika RemoteControlServer sedang menggunakannya
                val remoteServer = RemoteControlServer.getInstance(appCtx)
                if (port == DEFAULT_PORT && remoteServer.isServerRunning.value) {
                    remoteServer.stop()
                    pausedRemoteControl = true
                }

                val server = WebChatServer(port = port, onGenerate = onGenerate)
                server.start(SOCKET_TIMEOUT_MS, false)
                activeServer = server

                val ip = getLocalIpAddress() ?: "127.0.0.1"
                _serverUrl.value = "http://$ip:$port"
                _isRunning.value = true
                _lastError.value = null
                Log.i(TAG, "WebChatServer started on 0.0.0.0:$port (${_serverUrl.value})")
                true
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to start WebChatServer on port $port", t)
                activeServer = null
                _isRunning.value = false
                _serverUrl.value = ""
                _lastError.value = t.message ?: "Gagal menjalankan Web Chat Server di port $port"
                false
            }
        }

        @Synchronized
        fun stop() {
            try {
                activeServer?.stop()
            } catch (t: Throwable) {
                Log.w(TAG, "Error stopping WebChatServer", t)
            } finally {
                activeServer = null
                _isRunning.value = false
                _serverUrl.value = ""
            }

            if (pausedRemoteControl) {
                pausedRemoteControl = false
                appContextRef?.let { ctx ->
                    try {
                        RemoteControlServer.getInstance(ctx).start()
                    } catch (_: Throwable) {
                    }
                }
            }
        }

        fun getLocalIpAddress(): String? {
            return try {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                var fallbackIp: String? = null
                for (intf in interfaces) {
                    if (!intf.isUp || intf.isLoopback) continue
                    val name = intf.name.lowercase()
                    val addrs = intf.inetAddresses
                    for (addr in addrs) {
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            val host = addr.hostAddress ?: continue
                            if (name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("eth")) {
                                return host
                            }
                            if (fallbackIp == null) {
                                fallbackIp = host
                            }
                        }
                    }
                }
                fallbackIp
            } catch (t: Throwable) {
                Log.e(TAG, "Error getting local IP address", t)
                null
            }
        }
    }

    override fun serve(session: IHTTPSession): Response {
        if (session.method == Method.OPTIONS) {
            return withCors(newFixedLengthResponse(Response.Status.OK, MIME_PLAINTEXT, ""))
        }

        return when (session.uri) {
            "/", "/index.html" -> handleRoot()
            "/status" -> handleStatus()
            "/messages" -> handleMessages()
            "/send", "/chat" -> handleChat(session)
            else -> withCors(
                newFixedLengthResponse(
                    Response.Status.NOT_FOUND,
                    "application/json",
                    JSONObject().put("error", "Route tidak ditemukan").toString()
                )
            )
        }
    }

    private fun handleRoot(): Response {
        return withCors(
            newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", SHARED_ROOM_HTML)
        )
    }

    private fun handleMessages(): Response {
        val list = SharedChatRepository.getMessages()
        val arr = JSONArray()
        for (msg in list) {
            arr.put(
                JSONObject()
                    .put("sender", msg.sender)
                    .put("text", msg.text)
                    .put("timestamp", msg.timestamp)
                    .put("isAi", msg.isAi)
            )
        }
        val json = JSONObject()
            .put("messages", arr)
            .put("count", list.size)
        return withCors(newFixedLengthResponse(Response.Status.OK, "application/json", json.toString()))
    }

    private fun handleStatus(): Response {
        val loaded = ModelHandleHolder.handle != 0L
        val json = JSONObject()
            .put("modelLoaded", loaded)
            .put("status", if (loaded) "Model GGUF Siap" else "Model belum dimuat di HP host")
            .put("port", listeningPort)
            .put("messageCount", SharedChatRepository.getMessages().size)
        return withCors(newFixedLengthResponse(Response.Status.OK, "application/json", json.toString()))
    }

    private fun handleChat(session: IHTTPSession): Response {
        if (session.method != Method.POST) {
            val err = JSONObject().put("error", "Gunakan metode POST untuk ${session.uri}").toString()
            return withCors(newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED, "application/json", err))
        }

        return try {
            val bodyFiles = HashMap<String, String>()
            session.parseBody(bodyFiles)
            val rawBody = bodyFiles["postData"] ?: ""
            val reqJson = if (rawBody.isNotBlank()) JSONObject(rawBody) else JSONObject()
            val sender = reqJson.optString("sender", "").trim().ifEmpty { "Teman" }
            val message = reqJson.optString("message", "").trim()

            if (message.isEmpty()) {
                val err = JSONObject()
                    .put("error", "Pesan tidak boleh kosong.")
                    .put("reply", "")
                    .toString()
                return withCors(newFixedLengthResponse(Response.Status.BAD_REQUEST, "application/json", err))
            }

            SharedChatRepository.addMessage(
                SharedMessage(
                    sender = sender,
                    text = message,
                    timestamp = System.currentTimeMillis(),
                    isAi = false
                )
            )

            if (ModelHandleHolder.handle == 0L) {
                val notice = "Maaf, model GGUF belum dimuat di HP host Xelosgano AI."
                SharedChatRepository.addMessage(
                    SharedMessage(
                        sender = "AI",
                        text = notice,
                        timestamp = System.currentTimeMillis(),
                        isAi = true
                    )
                )
                val err = JSONObject()
                    .put("error", "Model belum dimuat")
                    .put("reply", notice)
                    .put("ok", false)
                    .toString()
                return withCors(newFixedLengthResponse(Response.Status.SERVICE_UNAVAILABLE, "application/json", err))
            }

            val reply = runBlocking { onGenerate(message) }.ifBlank { "(Model tidak menghasilkan teks)" }
            SharedChatRepository.addMessage(
                SharedMessage(
                    sender = "AI",
                    text = reply,
                    timestamp = System.currentTimeMillis(),
                    isAi = true
                )
            )
            val respJson = JSONObject()
                .put("reply", reply)
                .put("ok", true)
                .toString()
            withCors(newFixedLengthResponse(Response.Status.OK, "application/json", respJson))
        } catch (t: Throwable) {
            Log.e(TAG, "Error processing ${session.uri} request", t)
            val errMsg = t.message ?: "Terjadi kesalahan server"
            SharedChatRepository.addMessage(
                SharedMessage(
                    sender = "AI",
                    text = "Error: $errMsg",
                    timestamp = System.currentTimeMillis(),
                    isAi = true
                )
            )
            val errJson = JSONObject()
                .put("error", errMsg)
                .put("reply", "Terjadi kesalahan saat memproses pesan: $errMsg")
                .put("ok", false)
                .toString()
            withCors(newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "application/json", errJson))
        }
    }

    private fun withCors(response: Response): Response {
        response.addHeader("Access-Control-Allow-Origin", "*")
        response.addHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        response.addHeader("Access-Control-Allow-Headers", "Content-Type")
        return response
    }
}
