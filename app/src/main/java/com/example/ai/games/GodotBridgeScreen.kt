package com.example.ai.games

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.CyberBorderCyan
import com.example.ai.CyberCardBg
import com.example.ai.CyberDarkBase
import com.example.ai.CyberNeonAmber
import com.example.ai.CyberNeonCyan
import com.example.ai.CyberNeonGreen
import com.example.ai.CyberNeonMagenta
import com.example.ai.CyberNeonPurple
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONObject

private val GODOT_ACTIONS = listOf(
    "move_to",
    "mine_block",
    "place_block",
    "craft",
    "attack",
    "eat",
    "explore",
    "wait"
)

private val POSITIONAL_ACTIONS = setOf("move_to", "mine_block", "place_block")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GodotBridgeScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val savedUrl by GodotBridgeRepository.serverUrl.collectAsStateWithLifecycle()
    val isConnected by GodotBridgeRepository.isConnected.collectAsStateWithLifecycle()
    val isObserverRunning by GodotBridgeRepository.isObserverRunning.collectAsStateWithLifecycle()
    val lastResponse by GodotBridgeRepository.lastResponse.collectAsStateWithLifecycle()
    val lastState by GodotBridgeRepository.lastState.collectAsStateWithLifecycle()
    val lastError by GodotBridgeRepository.lastError.collectAsStateWithLifecycle()
    val savedTask by GodotBridgeRepository.currentTask.collectAsStateWithLifecycle()
    val logs by GodotBridgeRepository.logs.collectAsStateWithLifecycle()

    var urlInput by rememberSaveable { mutableStateOf(savedUrl.ifBlank { GodotBridgeClient.DEFAULT_URL }) }
    var selectedAction by rememberSaveable { mutableStateOf("move_to") }
    var argX by rememberSaveable { mutableStateOf("10") }
    var argY by rememberSaveable { mutableStateOf("64") }
    var argZ by rememberSaveable { mutableStateOf("20") }
    var extraArgsJson by rememberSaveable { mutableStateOf("") }
    var reasonInput by rememberSaveable { mutableStateOf("mendekati pohon") }
    var taskInput by rememberSaveable { mutableStateOf(savedTask) }
    var useCloudAi by rememberSaveable { mutableStateOf(false) }

    var isTestingConn by remember { mutableStateOf(false) }
    var isSendingCmd by remember { mutableStateOf(false) }
    var isRefreshingState by remember { mutableStateOf(false) }
    var observerJob by remember { mutableStateOf<Job?>(null) }

    fun stopObserver() {
        BlockWorldObserver.stopGodotObserverLoop()
        observerJob?.cancel()
        observerJob = null
    }

    fun startObserver() {
        stopObserver()
        val effectiveUrl = GodotBridgeClient.normalizeBaseUrl(urlInput)
        val effectiveTask = taskInput.trim().ifBlank { "jelajahi dunia dan kumpulkan kayu" }
        urlInput = effectiveUrl
        observerJob = scope.launch {
            BlockWorldObserver.runGodotObserverLoop(
                context = context,
                godotUrl = effectiveUrl,
                task = effectiveTask,
                intervalMs = 2000L,
                preferCloudAi = if (useCloudAi) true else null
            )
        }
    }

    BackHandler {
        stopObserver()
        onBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            stopObserver()
        }
    }

    val statusText = when {
        isObserverRunning -> "AI Observer Aktif — Xelosgano Craft"
        isConnected == true -> "Terhubung ke Xelosgano Craft"
        isConnected == false -> "Xelosgano Craft tidak terdeteksi"
        else -> "Terhubung ke Xelosgano Craft (game Godot) di http://localhost:8080"
    }
    val statusColor = when {
        isObserverRunning -> CyberNeonGreen
        isConnected == true -> CyberNeonCyan
        isConnected == false -> Color(0xFFFF758F)
        else -> Color.White.copy(alpha = 0.65f)
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("godot_bridge_screen"),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = CyberDarkBase,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Cable,
                            contentDescription = null,
                            tint = CyberNeonCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Godot Bridge — Xelosgano Craft",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            stopObserver()
                            onBack()
                        },
                        modifier = Modifier.testTag("godot_bridge_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali",
                            tint = CyberNeonCyan
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (!isRefreshingState) {
                                isRefreshingState = true
                                val base = GodotBridgeClient.normalizeBaseUrl(urlInput)
                                urlInput = base
                                GodotBridgeRepository.setServerUrl(base)
                                scope.launch {
                                    val fetched = GodotBridgeClient.fetchState(base)
                                    if (fetched != null) {
                                        GodotBridgeRepository.updateState(fetched)
                                        GodotBridgeRepository.setConnected(true)
                                        GodotBridgeRepository.addSystemLog("GET /state berhasil diperbarui")
                                    } else {
                                        GodotBridgeRepository.addSystemLog("GET /state tidak tersedia / gagal", isError = true)
                                    }
                                    isRefreshingState = false
                                }
                            }
                        },
                        modifier = Modifier.testTag("godot_refresh_state_button")
                    ) {
                        if (isRefreshingState) {
                            CircularProgressIndicator(
                                color = CyberNeonCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Ambil state terbaru dari Godot",
                                tint = CyberNeonCyan
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF070B14)
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(CyberDarkBase)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Server URL & Test Connection Card
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Koneksi Server Godot",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = CyberNeonCyan
                        )
                        ConnectionBadge(connected = isConnected)
                    }

                    Text(
                        text = "Terhubung ke Xelosgano Craft (game Godot) di http://localhost:8080",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )

                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = {
                            urlInput = it
                            GodotBridgeRepository.setServerUrl(it)
                        },
                        label = { Text("URL Server Godot") },
                        placeholder = { Text("http://localhost:8080") },
                        singleLine = true,
                        enabled = !isObserverRunning,
                        colors = darkFieldColors(),
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("godot_url_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = urlInput.trim().trimEnd('/') == "http://localhost:8080",
                            onClick = {
                                urlInput = "http://localhost:8080"
                                GodotBridgeRepository.setServerUrl(urlInput)
                            },
                            enabled = !isObserverRunning,
                            label = { Text("localhost", fontSize = 11.sp) },
                            colors = cyberChipColors(),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = urlInput.trim().trimEnd('/') == "http://10.0.2.2:8080",
                            onClick = {
                                urlInput = "http://10.0.2.2:8080"
                                GodotBridgeRepository.setServerUrl(urlInput)
                            },
                            enabled = !isObserverRunning,
                            label = { Text("10.0.2.2", fontSize = 11.sp) },
                            colors = cyberChipColors(),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Button(
                            onClick = {
                                if (!isTestingConn) {
                                    isTestingConn = true
                                    val base = GodotBridgeClient.normalizeBaseUrl(urlInput)
                                    urlInput = base
                                    GodotBridgeRepository.setServerUrl(base)
                                    scope.launch {
                                        val ok = GodotBridgeClient.testConnection(base)
                                        GodotBridgeRepository.setConnected(ok)
                                        val msg = if (ok) {
                                            "Xelosgano Craft terdeteksi!"
                                        } else {
                                            "Xelosgano Craft tidak terdeteksi. Pastikan game berjalan di port 8080."
                                        }
                                        GodotBridgeRepository.setError(if (ok) null else msg)
                                        GodotBridgeRepository.addSystemLog(
                                            summary = msg,
                                            detail = base,
                                            isError = !ok
                                        )
                                        if (ok) {
                                            val st = GodotBridgeClient.fetchState(base)
                                            if (st != null) GodotBridgeRepository.updateState(st)
                                        }
                                        isTestingConn = false
                                    }
                                }
                            },
                            enabled = !isTestingConn,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberNeonCyan,
                                contentColor = CyberDarkBase
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("godot_test_connection_button")
                        ) {
                            if (isTestingConn) {
                                CircularProgressIndicator(
                                    color = CyberDarkBase,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.WifiTethering,
                                    contentDescription = "Test Koneksi",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Test Connection",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                    AnimatedVisibility(visible = isConnected != null) {
                        val ok = isConnected == true
                        Surface(
                            color = if (ok) CyberNeonGreen.copy(alpha = 0.14f) else CyberNeonMagenta.copy(alpha = 0.14f),
                            border = BorderStroke(
                                1.dp,
                                if (ok) CyberNeonGreen.copy(alpha = 0.6f) else CyberNeonMagenta.copy(alpha = 0.6f)
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("godot_connection_status_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (ok) CyberNeonGreen else Color(0xFFFF758F),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (ok) {
                                        "Xelosgano Craft terdeteksi!"
                                    } else {
                                        "Xelosgano Craft tidak terdeteksi. Pastikan game berjalan di port 8080."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (ok) CyberNeonGreen else Color(0xFFFFB3C1)
                                )
                            }
                        }
                    }
                }
            }

            // 2. AI Observer Control Card
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0E172A)),
                border = BorderStroke(
                    1.dp,
                    if (isObserverRunning) CyberNeonGreen.copy(alpha = 0.8f) else CyberNeonPurple.copy(alpha = 0.55f)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SmartToy,
                            contentDescription = null,
                            tint = if (isObserverRunning) CyberNeonGreen else Color(0xFFD0A9FF),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "AI Observer (Mode Godot)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Text(
                        text = "Baca state Godot → AI rencanakan langkah → POST /command → ulang tiap 2 detik sampai [DONE].",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                    OutlinedTextField(
                        value = taskInput,
                        onValueChange = {
                            taskInput = it
                            GodotBridgeRepository.setCurrentTask(it)
                        },
                        label = { Text("Tugas AI untuk Steve") },
                        placeholder = { Text("Contoh: kumpulkan 5 kayu lalu pulang") },
                        singleLine = true,
                        enabled = !isObserverRunning,
                        colors = darkFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("godot_task_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (isObserverRunning) stopObserver() else startObserver()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isObserverRunning) CyberNeonMagenta else CyberNeonGreen,
                                contentColor = if (isObserverRunning) Color.White else CyberDarkBase
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("godot_observer_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isObserverRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isObserverRunning) "Stop" else "Start AI Observer",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        }

                        FilterChip(
                            selected = useCloudAi,
                            onClick = { useCloudAi = !useCloudAi },
                            enabled = !isObserverRunning,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Cloud,
                                    contentDescription = "Mode Cloud AI",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(if (useCloudAi) "Cloud" else "Auto", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyberNeonMagenta.copy(alpha = 0.25f),
                                selectedLabelColor = CyberNeonMagenta,
                                selectedLeadingIconColor = CyberNeonMagenta,
                                containerColor = CyberCardBg,
                                labelColor = Color.White.copy(alpha = 0.8f),
                                iconColor = Color.White.copy(alpha = 0.8f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("godot_cloud_chip")
                        )
                    }

                    AnimatedVisibility(visible = !lastError.isNullOrBlank()) {
                        Surface(
                            color = CyberNeonMagenta.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, CyberNeonMagenta.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = lastError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                color = Color(0xFFFFB3C1),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // 3. Steve State Card (from Godot Response / /state)
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("godot_steve_state_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "State Steve (dari Godot)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = CyberNeonAmber
                    )

                    if (lastState == null) {
                        Text(
                            text = "Belum ada state dari Godot. Klik \"Test Connection\", refresh, atau kirim perintah.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    } else {
                        val pos = lastState?.stevePos()
                        val hp = lastState?.steveHealth()
                        val hunger = lastState?.steveHunger()
                        val inv = lastState?.steveInventory().orEmpty()
                        val entityCount = lastState?.entities?.length() ?: 0

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatChip(
                                icon = Icons.Default.LocationOn,
                                text = if (pos != null) "Pos (${pos[0]}, ${pos[1]}, ${pos[2]})" else "Pos: -",
                                color = CyberNeonCyan
                            )
                            StatChip(
                                icon = Icons.Default.Favorite,
                                text = "HP ${hp ?: "-"}",
                                color = Color(0xFFFF5C77)
                            )
                            if (hunger != null) {
                                StatChip(
                                    icon = Icons.Default.Restaurant,
                                    text = "Hunger $hunger",
                                    color = CyberNeonAmber
                                )
                            }
                            if (entityCount > 0) {
                                StatChip(
                                    icon = Icons.Default.SmartToy,
                                    text = "Entities: $entityCount",
                                    color = Color(0xFFD0A9FF)
                                )
                            }
                        }

                        if (inv.isNotEmpty()) {
                            Text(
                                text = "Inventory:",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                inv.entries.take(12).forEach { (item, qty) ->
                                    Surface(
                                        color = Color(0xFF142238),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.3f))
                                    ) {
                                        Text(
                                            text = "$item: $qty",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp
                                            ),
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            color = Color(0x99070B14),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = lastState?.rawJson.orEmpty().take(360),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                ),
                                color = Color(0xFF9BE7FF),
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }

            // 4. Send Manual Command Card (POST /command)
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Kirim Perintah Manual (POST /command)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GODOT_ACTIONS.forEach { act ->
                            val active = act == selectedAction
                            FilterChip(
                                selected = active,
                                onClick = { selectedAction = act },
                                label = {
                                    Text(
                                        text = act,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    )
                                },
                                colors = cyberChipColors(),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("godot_action_chip_$act")
                            )
                        }
                    }

                    if (selectedAction in POSITIONAL_ACTIONS) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NumericField("X", argX, { argX = it }, Modifier.weight(1f), "godot_arg_x")
                            NumericField("Y", argY, { argY = it }, Modifier.weight(1f), "godot_arg_y")
                            NumericField("Z", argZ, { argZ = it }, Modifier.weight(1f), "godot_arg_z")
                        }
                    }

                    OutlinedTextField(
                        value = extraArgsJson,
                        onValueChange = { extraArgsJson = it },
                        label = { Text("Args JSON (opsional)") },
                        placeholder = { Text("Contoh: {\"item\":\"wooden_pickaxe\"}") },
                        singleLine = true,
                        colors = darkFieldColors(),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("godot_extra_args_input")
                    )

                    OutlinedTextField(
                        value = reasonInput,
                        onValueChange = { reasonInput = it },
                        label = { Text("Reason") },
                        placeholder = { Text("mendekati pohon") },
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("godot_reason_input")
                    )

                    Button(
                        onClick = {
                            if (!isSendingCmd) {
                                isSendingCmd = true
                                val base = GodotBridgeClient.normalizeBaseUrl(urlInput)
                                urlInput = base
                                GodotBridgeRepository.setServerUrl(base)

                                val posList = if (selectedAction in POSITIONAL_ACTIONS) {
                                    listOf(
                                        argX.toIntOrNull() ?: 0,
                                        argY.toIntOrNull() ?: 64,
                                        argZ.toIntOrNull() ?: 0
                                    )
                                } else null

                                val argsMap = mutableMapOf<String, Any?>()
                                if (extraArgsJson.isNotBlank()) {
                                    runCatching {
                                        val obj = JSONObject(extraArgsJson)
                                        val keys = obj.keys()
                                        while (keys.hasNext()) {
                                            val k = keys.next()
                                            argsMap[k] = obj.opt(k)
                                        }
                                    }.onFailure {
                                        GodotBridgeRepository.addSystemLog("Args JSON tidak valid: ${it.message}", isError = true)
                                    }
                                }

                                val cmd = GodotCommand(
                                    action = selectedAction,
                                    pos = posList,
                                    args = argsMap,
                                    reason = reasonInput.trim()
                                )
                                GodotBridgeRepository.updateCommand(cmd)
                                scope.launch {
                                    val resp = GodotBridgeClient.sendCommand(base, cmd)
                                    GodotBridgeRepository.updateResponse(resp)
                                    GodotBridgeRepository.setConnected(resp.httpCode in 200..399 || resp.success)
                                    isSendingCmd = false
                                }
                            }
                        },
                        enabled = !isSendingCmd,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberNeonAmber,
                            contentColor = CyberDarkBase
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("godot_send_command_button")
                    ) {
                        if (isSendingCmd) {
                            CircularProgressIndicator(
                                color = CyberDarkBase,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Kirim Perintah ke Godot",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSendingCmd) "Mengirim..." else "Send Command",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }

                    if (lastResponse != null) {
                        val resp = lastResponse!!
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (resp.success) CyberNeonGreen.copy(alpha = 0.14f) else CyberNeonMagenta.copy(alpha = 0.16f),
                            border = BorderStroke(
                                1.dp,
                                if (resp.success) CyberNeonGreen.copy(alpha = 0.6f) else CyberNeonMagenta.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("godot_last_response_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (resp.success) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (resp.success) CyberNeonGreen else Color(0xFFFF758F),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = resp.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (resp.success) CyberNeonGreen else Color(0xFFFFB3C1),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // 5. Activity Log Card
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Log HTTP (${logs.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        if (logs.isNotEmpty()) {
                            IconButton(
                                onClick = { GodotBridgeRepository.clearLogs() },
                                modifier = Modifier.testTag("godot_clear_logs_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = "Bersihkan log HTTP",
                                    tint = Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = CyberBorderCyan.copy(alpha = 0.2f))

                    if (logs.isEmpty()) {
                        Text(
                            text = "Belum ada aktivitas HTTP.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        logs.take(15).forEach { entry ->
                            val badgeColor = when (entry.direction) {
                                "TX" -> CyberNeonCyan
                                "RX" -> CyberNeonGreen
                                "ERR" -> Color(0xFFFF758F)
                                else -> CyberNeonAmber
                            }
                            Surface(
                                color = Color(0xFF0A1120),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "[${entry.direction}]",
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeColor
                                        )
                                        Text(
                                            text = entry.timestamp,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = Color.White.copy(alpha = 0.45f)
                                        )
                                        Text(
                                            text = entry.summary,
                                            fontSize = 10.sp,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (entry.detail.isNotBlank()) {
                                        Text(
                                            text = entry.detail,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = Color.White.copy(alpha = 0.58f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ConnectionBadge(connected: Boolean?) {
    val color = when (connected) {
        true -> CyberNeonGreen
        false -> Color(0xFFFF758F)
        null -> Color.White.copy(alpha = 0.5f)
    }
    val label = when (connected) {
        true -> "Aktif"
        false -> "Offline"
        null -> "Belum dicek"
    }
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
private fun StatChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    color: Color
) {
    Surface(
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
            Text(
                text = text,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun NumericField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    tag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw -> onValueChange(raw.filter { it.isDigit() || it == '-' }.take(5)) },
        label = { Text(label, fontSize = 10.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = darkFieldColors(),
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
        modifier = modifier.testTag(tag)
    )
}

@Composable
private fun darkFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CyberNeonCyan,
    unfocusedBorderColor = CyberBorderCyan.copy(alpha = 0.5f),
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedLabelColor = CyberNeonCyan,
    unfocusedLabelColor = Color.White.copy(alpha = 0.65f)
)

@Composable
private fun cyberChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = CyberNeonCyan.copy(alpha = 0.22f),
    selectedLabelColor = CyberNeonCyan,
    containerColor = CyberCardBg,
    labelColor = Color.White.copy(alpha = 0.8f)
)
