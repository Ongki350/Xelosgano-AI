package com.example.ai

import android.content.Context
import android.content.res.Resources
import android.os.Build
import android.util.DisplayMetrics
import android.util.Log
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.ApplicationEngine
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.request.receive
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.Inet4Address
import java.net.NetworkInterface

@Serializable
data class TapRequest(
    val x: Float,
    val y: Float,
    val durationMs: Long? = 50L
)

@Serializable
data class SwipeRequest(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val durationMs: Long? = 300L
)

@Serializable
data class RemoteControlStatus(
    val isRunning: Boolean,
    val accessibilityEnabled: Boolean,
    val screenWidth: Int,
    val screenHeight: Int,
    val port: Int,
    val hostIp: String
)

@Serializable
data class ApiResponse(
    val success: Boolean,
    val message: String
)

/**
 * RemoteControlServer:
 * Ktor-powered embedded HTTP server hosting:
 * - GET /: serves viewer.html with live remote control canvas and video stream
 * - GET /viewer.html: direct alias for viewer.html
 * - GET /status: returns screen resolution, accessibility status, and device metadata
 * - POST /tap: accepts { "x": 100, "y": 200 } and dispatches tap through RemoteControlService
 * - POST /swipe: accepts swipe start/end coordinates
 */
class RemoteControlServer(private val context: Context) {

    companion object {
        private const val TAG = "RemoteControlServer"
        const val DEFAULT_PORT = 8080

        @Volatile
        private var instance: RemoteControlServer? = null

        fun getInstance(context: Context): RemoteControlServer {
            return instance ?: synchronized(this) {
                instance ?: RemoteControlServer(context.applicationContext).also { instance = it }
            }
        }
    }

    private var engine: ApplicationEngine? = null

    private val _isServerRunning = MutableStateFlow(false)
    val isServerRunning = _isServerRunning.asStateFlow()

    private val _serverUrl = MutableStateFlow("")
    val serverUrl = _serverUrl.asStateFlow()

    fun start(port: Int = DEFAULT_PORT): Boolean {
        if (_isServerRunning.value) {
            Log.i(TAG, "Server already running at ${_serverUrl.value}")
            return true
        }

        return try {
            val ip = getLocalIpAddress() ?: "127.0.0.1"
            engine = embeddedServer(CIO, port = port, host = "0.0.0.0") {
                configureServer()
            }.start(wait = false)

            _isServerRunning.value = true
            _serverUrl.value = "http://$ip:$port"
            Log.i(TAG, "RemoteControlServer started at http://$ip:$port")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start RemoteControlServer on port $port", e)
            _isServerRunning.value = false
            _serverUrl.value = ""
            false
        }
    }

    fun stop() {
        try {
            engine?.stop(1000, 2000)
            engine = null
            _isServerRunning.value = false
            _serverUrl.value = ""
            Log.i(TAG, "RemoteControlServer stopped")
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping server", e)
        }
    }

    private fun Application.configureServer() {
        install(ContentNegotiation) {
            json(Json {
                ignoreUnknownKeys = true
                isLenient = true
                prettyPrint = true
            })
        }

        install(CORS) {
            anyHost()
            allowHeader("Content-Type")
            allowMethod(io.ktor.http.HttpMethod.Get)
            allowMethod(io.ktor.http.HttpMethod.Post)
            allowMethod(io.ktor.http.HttpMethod.Options)
        }

        routing {
            // Serve Web Viewer HTML
            get("/") {
                val html = ViewerHtmlProvider.getViewerHtml(this@RemoteControlServer.context)
                call.respondText(html, ContentType.Text.Html)
            }

            get("/viewer.html") {
                val html = ViewerHtmlProvider.getViewerHtml(this@RemoteControlServer.context)
                call.respondText(html, ContentType.Text.Html)
            }

            // Status endpoint
            get("/status") {
                val metrics = this@RemoteControlServer.context.resources.displayMetrics
                val status = RemoteControlStatus(
                    isRunning = true,
                    accessibilityEnabled = RemoteControlService.isRunning(),
                    screenWidth = metrics.widthPixels,
                    screenHeight = metrics.heightPixels,
                    port = DEFAULT_PORT,
                    hostIp = getLocalIpAddress() ?: "127.0.0.1"
                )
                call.respond(status)
            }

            // POST /tap endpoint: accepts { "x": 100, "y": 200 }
            post("/tap") {
                try {
                    val req = call.receive<TapRequest>()
                    val success = RemoteControlService.dispatchTap(
                        x = req.x,
                        y = req.y,
                        durationMs = req.durationMs ?: 50L
                    )

                    if (success) {
                        call.respond(
                            HttpStatusCode.OK,
                            ApiResponse(
                                success = true,
                                message = "Tap berhasil dieksekusi di (${req.x}, ${req.y})"
                            )
                        )
                    } else {
                        // Check if service is disabled
                        val isServiceActive = RemoteControlService.isRunning()
                        val msg = if (!isServiceActive) {
                            "AccessibilityService belum diaktifkan di Pengaturan HP Host! Aktifkan 'Xelosgano Remote Control Service' di Setelan Aksesibilitas."
                        } else {
                            "Sistem Android menolak gesture tap di (${req.x}, ${req.y})."
                        }
                        call.respond(
                            HttpStatusCode.ServiceUnavailable,
                            ApiResponse(success = false, message = msg)
                        )
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error in /tap endpoint", e)
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ApiResponse(success = false, message = "Format request tidak valid: ${e.message}")
                    )
                }
            }

            // POST /swipe endpoint: accepts start and end coordinates
            post("/swipe") {
                try {
                    val req = call.receive<SwipeRequest>()
                    val success = RemoteControlService.dispatchSwipe(
                        startX = req.startX,
                        startY = req.startY,
                        endX = req.endX,
                        endY = req.endY,
                        durationMs = req.durationMs ?: 300L
                    )

                    if (success) {
                        call.respond(
                            HttpStatusCode.OK,
                            ApiResponse(
                                success = true,
                                message = "Swipe berhasil dieksekusi dari (${req.startX}, ${req.startY}) ke (${req.endX}, ${req.endY})"
                            )
                        )
                    } else {
                        call.respond(
                            HttpStatusCode.ServiceUnavailable,
                            ApiResponse(
                                success = false,
                                message = "AccessibilityService belum aktif atau gesture swipe ditolak"
                            )
                        )
                    }
                } catch (e: Exception) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ApiResponse(success = false, message = "Format swipe request error: ${e.message}")
                    )
                }
            }

            // Block World state sync & decision endpoints
            post("/game_state") {
                try {
                    val body = call.receiveText()
                    if (body.isNotBlank()) {
                        BlockWorldRepository.updateState(body)
                    }
                    call.respondText("{\"ok\":true}", ContentType.Application.Json)
                } catch (e: Exception) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ApiResponse(success = false, message = "Gagal menerima state game: ${e.message}")
                    )
                }
            }

            get("/game_decision") {
                val seq = BlockWorldRepository.decisionSeq.value
                val decision = BlockWorldRepository.currentDecision.value
                val payload = if (decision.isNotBlank()) {
                    "{\"seq\":$seq,\"decision\":$decision}"
                } else {
                    "{\"seq\":$seq,\"decision\":null}"
                }
                call.respondText(payload, ContentType.Application.Json)
            }

            get("/games/block_world/{file}") {
                val fileName = call.parameters["file"]?.replace("..", "")?.trim().orEmpty()
                val safeFile = if (fileName.isBlank()) "index.html" else fileName
                try {
                    val text = this@RemoteControlServer.context.assets
                        .open("games/block_world/$safeFile")
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                    val contentType = when {
                        safeFile.endsWith(".js", ignoreCase = true) -> ContentType.Application.JavaScript
                        safeFile.endsWith(".css", ignoreCase = true) -> ContentType.Text.CSS
                        else -> ContentType.Text.Html
                    }
                    call.respondText(text, contentType)
                } catch (_: Exception) {
                    call.respond(HttpStatusCode.NotFound, "Asset not found: $safeFile")
                }
            }

            get("/lib/{file}") {
                val fileName = call.parameters["file"]?.replace("..", "")?.trim().orEmpty()
                if (fileName.isBlank()) {
                    call.respond(HttpStatusCode.NotFound, "Library file not specified")
                    return@get
                }
                try {
                    val text = this@RemoteControlServer.context.assets
                        .open("lib/$fileName")
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                    val contentType = if (fileName.endsWith(".js", ignoreCase = true)) {
                        ContentType.Application.JavaScript
                    } else {
                        ContentType.Text.Plain
                    }
                    call.respondText(text, contentType)
                } catch (_: Exception) {
                    call.respond(HttpStatusCode.NotFound, "Library not found: $fileName")
                }
            }
        }
    }

    private fun getLocalIpAddress(): String? {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            for (intf in interfaces) {
                val addrs = intf.inetAddresses
                for (addr in addrs) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        return addr.hostAddress
                    }
                }
            }
        } catch (ex: Exception) {
            Log.e(TAG, "Error getting local IP address", ex)
        }
        return null
    }
}
