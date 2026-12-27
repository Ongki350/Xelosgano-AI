package com.example.ai.minecraft

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HolidayVillage
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Nature
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MinecraftBridgeScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val botState by MinecraftBridgeRepository.botState.collectAsStateWithLifecycle()
    val lastCommand by MinecraftBridgeRepository.lastCommandFlow.collectAsStateWithLifecycle()
    val lastResponse by MinecraftBridgeRepository.lastResponseFlow.collectAsStateWithLifecycle()
    val isObserverRunning by MinecraftBridgeRepository.isObserverRunning.collectAsStateWithLifecycle()
    val savedTask by MinecraftBridgeRepository.currentTask.collectAsStateWithLifecycle()
    val lastError by MinecraftBridgeRepository.lastError.collectAsStateWithLifecycle()
    val logs by MinecraftBridgeRepository.logs.collectAsStateWithLifecycle()
    val progress by MinecraftBridgeRepository.progress.collectAsStateWithLifecycle()

    var hostInput by rememberSaveable { mutableStateOf(MinecraftBridgeRepository.DEFAULT_HOST) }
    var portInput by rememberSaveable { mutableStateOf(MinecraftBridgeRepository.DEFAULT_PORT.toString()) }
    var targetPlayerInput by rememberSaveable { mutableStateOf("") }
    var taskInput by rememberSaveable { mutableStateOf(savedTask) }
    var useCloudAi by rememberSaveable { mutableStateOf(false) }

    var showGotoDialog by rememberSaveable { mutableStateOf(false) }
    var gotoX by rememberSaveable { mutableStateOf("0") }
    var gotoY by rememberSaveable { mutableStateOf("64") }
    var gotoZ by rememberSaveable { mutableStateOf("0") }

    var showCustomDialog by rememberSaveable { mutableStateOf(false) }
    var customBuildName by rememberSaveable { mutableStateOf("menara_custom") }
    var customBuildJson by rememberSaveable {
        mutableStateOf("""[{"dx":0,"dy":0,"dz":0,"item":4,"face":1},{"dx":0,"dy":1,"dz":0,"item":4,"face":1}]""")
    }
    var customBuildError by remember { mutableStateOf<String?>(null) }

    var isTestingConn by remember { mutableStateOf(false) }
    var isConnecting by remember { mutableStateOf(false) }
    var connFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var observerJob by remember { mutableStateOf<Job?>(null) }

    fun stopObserver() {
        MinecraftObserver.stopObserverLoop()
        observerJob?.cancel()
        observerJob = null
    }

    fun startObserver() {
        stopObserver()
        val effectiveTask = taskInput.trim().ifBlank { "ikuti pemain terdekat lalu lompat" }
        observerJob = scope.launch {
            MinecraftObserver.runObserverLoop(
                context = context,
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
        isObserverRunning -> "AI Observer Aktif — SteveAI"
        botState.connected && botState.loggedIn -> "Terhubung • ${botState.botName} (EID ${botState.eid})"
        botState.connected -> "Terhubung ke ${botState.host}:${botState.port}"
        else -> "RakNet UDP Protokol 9 • ${hostInput.ifBlank { "127.0.0.1" }}:${portInput.ifBlank { "19132" }}"
    }
    val statusColor = when {
        isObserverRunning -> CyberNeonGreen
        botState.connected -> CyberNeonCyan
        else -> Color.White.copy(alpha = 0.65f)
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("minecraft_bridge_screen"),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = CyberDarkBase,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.SportsEsports,
                            contentDescription = null,
                            tint = CyberNeonGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Minecraft PE 0.6.1 Bridge",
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
                        modifier = Modifier.testTag("minecraft_bridge_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali",
                            tint = CyberNeonCyan
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF0A1020),
                    titleContentColor = Color.White
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card 1: Koneksi RakNet UDP
            BridgeSectionCard(title = "Koneksi RakNet UDP (Protokol 9)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = { hostInput = it },
                        label = { Text("Host / IP") },
                        singleLine = true,
                        colors = bridgeFieldColors(),
                        modifier = Modifier
                            .weight(1.7f)
                            .testTag("mc_host_input")
                    )
                    OutlinedTextField(
                        value = portInput,
                        onValueChange = { portInput = it.filter { ch -> ch.isDigit() }.take(5) },
                        label = { Text("Port") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = bridgeFieldColors(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mc_port_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (!isTestingConn) {
                                isTestingConn = true
                                connFeedback = null
                                val parsedPort = portInput.toIntOrNull() ?: MinecraftBridgeRepository.DEFAULT_PORT
                                scope.launch {
                                    connFeedback = SteveBot.testConnection(hostInput, parsedPort)
                                    isTestingConn = false
                                }
                            }
                        },
                        enabled = !isTestingConn && !isConnecting,
                        border = BorderStroke(1.dp, CyberBorderCyan),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("mc_test_connection_button")
                    ) {
                        if (isTestingConn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = CyberNeonCyan
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.WifiTethering,
                                contentDescription = null,
                                tint = CyberNeonCyan,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isTestingConn) "Menguji..." else "Test Connection",
                            color = CyberNeonCyan,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = {
                            if (botState.connected) {
                                stopObserver()
                                SteveBot.disconnect()
                                connFeedback = true to "Bot SteveAI diputuskan."
                            } else if (!isConnecting) {
                                isConnecting = true
                                connFeedback = null
                                val parsedPort = portInput.toIntOrNull() ?: MinecraftBridgeRepository.DEFAULT_PORT
                                scope.launch {
                                    connFeedback = SteveBot.connect(hostInput, parsedPort)
                                    isConnecting = false
                                }
                            }
                        },
                        enabled = !isConnecting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (botState.connected) Color(0xFFFF5252) else CyberNeonGreen,
                            contentColor = CyberDarkBase
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("mc_start_bot_button")
                    ) {
                        if (isConnecting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = CyberDarkBase
                            )
                        } else {
                            Icon(
                                imageVector = if (botState.connected) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                isConnecting -> "Menghubungkan..."
                                botState.connected -> "Disconnect"
                                else -> "Start Bot"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }

                AnimatedVisibility(visible = connFeedback != null) {
                    connFeedback?.let { (ok, msg) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (ok) CyberNeonGreen.copy(alpha = 0.14f) else CyberNeonMagenta.copy(alpha = 0.16f),
                            border = BorderStroke(
                                1.dp,
                                if (ok) CyberNeonGreen.copy(alpha = 0.55f) else CyberNeonMagenta.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mc_connection_feedback")
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ok) CyberNeonGreen else Color(0xFFFFB3C1),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            // Card 2: State SteveAI
            BridgeSectionCard(title = "State SteveAI") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StateMetricPill(
                        icon = Icons.Default.LocationOn,
                        label = "Posisi",
                        value = String.format(Locale.US, "%.1f, %.1f, %.1f", botState.x, botState.y, botState.z),
                        accent = CyberNeonCyan,
                        modifier = Modifier.weight(1.3f)
                    )
                    StateMetricPill(
                        icon = Icons.Default.SmartToy,
                        label = "Entity ID",
                        value = "${botState.eid}",
                        accent = CyberNeonAmber,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StateMetricPill(
                        icon = Icons.Default.People,
                        label = "Pemain Terdekat",
                        value = if (botState.nearestDistance >= 0f) {
                            "${botState.nearestPlayer} (${String.format(Locale.US, "%.1f", botState.nearestDistance)}m)"
                        } else {
                            botState.nearestPlayer
                        },
                        accent = CyberNeonGreen,
                        modifier = Modifier.weight(1.3f)
                    )
                    StateMetricPill(
                        icon = Icons.Default.Layers,
                        label = "Bangunan",
                        value = "${botState.placedBlocks.size} blok",
                        accent = CyberNeonPurple,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                Text(
                    text = "Status: ${botState.statusMessage} • Aksi: ${botState.activeCommand} • Antrean: ${botState.queueSize} • Belum ACK: ${botState.pendingAckCount} • Ping: ${if (botState.pingMs >= 0) "${botState.pingMs}ms" else "-"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = Color.White.copy(alpha = 0.72f)
                )
            }

            // Card 3: Kontrol Manual SteveAI
            BridgeSectionCard(title = "Kontrol Bot SteveAI") {
                OutlinedTextField(
                    value = targetPlayerInput,
                    onValueChange = { targetPlayerInput = it },
                    label = { Text("Nama pemain yang diikuti (kosong = terdekat)") },
                    singleLine = true,
                    colors = bridgeFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mc_target_player_input")
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 3
                ) {
                    BotActionButton(
                        label = "Follow",
                        icon = Icons.Default.DirectionsRun,
                        accent = CyberNeonGreen,
                        testTag = "mc_btn_follow",
                        modifier = Modifier.weight(1f)
                    ) {
                        SteveBot.follow(targetPlayerInput)
                    }
                    BotActionButton(
                        label = "Jump",
                        icon = Icons.Default.ArrowUpward,
                        accent = CyberNeonCyan,
                        testTag = "mc_btn_jump",
                        modifier = Modifier.weight(1f)
                    ) {
                        SteveBot.jump()
                    }
                    BotActionButton(
                        label = "Tower",
                        icon = Icons.Default.Build,
                        accent = CyberNeonAmber,
                        testTag = "mc_btn_tower",
                        modifier = Modifier.weight(1f)
                    ) {
                        SteveBot.buildTower()
                    }
                    BotActionButton(
                        label = "Wall",
                        icon = Icons.Default.Layers,
                        accent = CyberNeonPurple,
                        testTag = "mc_btn_wall",
                        modifier = Modifier.weight(1f)
                    ) {
                        SteveBot.buildWall()
                    }
                    BotActionButton(
                        label = "House",
                        icon = Icons.Default.Home,
                        accent = CyberNeonAmber,
                        testTag = "mc_btn_house",
                        modifier = Modifier.weight(1f)
                    ) {
                        stopObserver()
                        SteveBot.buildHouse()
                    }
                    BotActionButton(
                        label = "Modern",
                        icon = Icons.Default.HolidayVillage,
                        accent = CyberNeonAmber,
                        testTag = "mc_btn_modern_house",
                        modifier = Modifier.weight(1f)
                    ) {
                        stopObserver()
                        SteveBot.buildModernHouse()
                    }
                    BotActionButton(
                        label = "Destroy",
                        icon = Icons.Default.Delete,
                        accent = CyberNeonMagenta,
                        testTag = "mc_btn_destroy",
                        modifier = Modifier.weight(1f)
                    ) {
                        SteveBot.destroy()
                    }
                    // Baris 3: Bridge | Farm | Mine
                    BotActionButton(
                        label = "Bridge",
                        icon = Icons.Default.Landscape,
                        accent = CyberNeonCyan,
                        testTag = "mc_btn_bridge",
                        modifier = Modifier.weight(1f)
                    ) {
                        stopObserver()
                        SteveBot.buildBridge()
                    }
                    BotActionButton(
                        label = "Farm",
                        icon = Icons.Default.Nature,
                        accent = CyberNeonGreen,
                        testTag = "mc_btn_farm",
                        modifier = Modifier.weight(1f)
                    ) {
                        stopObserver()
                        SteveBot.buildFarm()
                    }
                    BotActionButton(
                        label = "Mine",
                        icon = Icons.Default.Terrain,
                        accent = CyberNeonAmber,
                        testTag = "mc_btn_mine",
                        modifier = Modifier.weight(1f)
                    ) {
                        stopObserver()
                        SteveBot.mine()
                    }
                    // Baris 4: Goto | Clear | Cancel -> pindah Cancel ke baris 5 agar simetris bersama Stop
                    BotActionButton(
                        label = "Goto",
                        icon = Icons.Default.DirectionsWalk,
                        accent = CyberNeonPurple,
                        testTag = "mc_btn_goto",
                        modifier = Modifier.weight(1f)
                    ) {
                        val nearest = botState.players.firstOrNull { it.name == botState.nearestPlayer }
                            ?: botState.players.firstOrNull()
                        gotoX = (nearest?.x ?: botState.x).roundToInt().toString()
                        gotoY = (nearest?.y ?: botState.y).roundToInt().toString()
                        gotoZ = (nearest?.z ?: botState.z).roundToInt().toString()
                        showGotoDialog = true
                    }
                    BotActionButton(
                        label = "Clear",
                        icon = Icons.Default.Clear,
                        accent = CyberNeonMagenta,
                        testTag = "mc_btn_clear",
                        modifier = Modifier.weight(1f)
                    ) {
                        stopObserver()
                        SteveBot.clearArea()
                    }
                    BotActionButton(
                        label = "Custom",
                        icon = Icons.Default.Construction,
                        accent = CyberNeonPurple,
                        testTag = "mc_btn_custom",
                        modifier = Modifier.weight(1f)
                    ) {
                        customBuildError = null
                        showCustomDialog = true
                    }
                }

                // Baris 5: Cancel | Stop
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BotActionButton(
                        label = "Cancel",
                        icon = Icons.Default.Cancel,
                        accent = Color(0xFFFF5252),
                        testTag = "mc_btn_cancel",
                        modifier = Modifier.weight(1f)
                    ) {
                        stopObserver()
                        SteveBot.cancelAll()
                    }
                    BotActionButton(
                        label = "Stop",
                        icon = Icons.Default.Stop,
                        accent = Color(0xFFFF758F),
                        testTag = "mc_btn_stop",
                        modifier = Modifier.weight(1f)
                    ) {
                        stopObserver()
                        SteveBot.stop()
                    }
                }

                progress?.let { p ->
                    val ratio = (p.current.toFloat() / p.total.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0x99070B14),
                        border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mc_progress_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = p.message,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CyberNeonCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${p.current}/${p.total}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                color = CyberNeonCyan,
                                trackColor = CyberBorderCyan.copy(alpha = 0.25f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                            )
                        }
                    }
                }
            }

            // Card 4: AI Observer Loop
            BridgeSectionCard(title = "AI Observer (Loop 2 detik)") {
                OutlinedTextField(
                    value = taskInput,
                    onValueChange = { taskInput = it },
                    label = { Text("Tugas untuk AI mengontrol SteveAI") },
                    minLines = 2,
                    maxLines = 3,
                    colors = bridgeFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mc_observer_task_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FilterChip(
                        selected = useCloudAi,
                        onClick = { useCloudAi = !useCloudAi },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Cloud,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(if (useCloudAi) "Cloud AI" else "AI Default") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberNeonMagenta.copy(alpha = 0.25f),
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = CyberNeonMagenta
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("mc_observer_cloud_chip")
                    )

                    Button(
                        onClick = {
                            if (isObserverRunning) stopObserver() else startObserver()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isObserverRunning) Color(0xFFFF5252) else CyberNeonCyan,
                            contentColor = CyberDarkBase
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("mc_start_ai_observer_button")
                    ) {
                        Icon(
                            imageVector = if (isObserverRunning) Icons.Default.Stop else Icons.Default.SmartToy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isObserverRunning) "Stop AI Observer" else "Start AI Observer",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }

                if (lastCommand.isNotBlank() || lastResponse.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0x99070B14),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Perintah terakhir: ${lastCommand.ifBlank { "-" }}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = CyberNeonCyan
                            )
                            Text(
                                text = "Respon: ${lastResponse.ifBlank { "-" }}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                lastError?.let { err ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = Color(0xFFFF758F),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFB3C1)
                        )
                    }
                }
            }

            // Card 5: Log Aktivitas
            BridgeSectionCard(
                title = "Log Aktivitas (${logs.size})",
                trailingAction = {
                    IconButton(
                        onClick = { MinecraftBridgeRepository.clearLogs() },
                        modifier = Modifier.testTag("mc_clear_logs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Bersihkan log",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xCC070B14),
                    border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 220.dp)
                ) {
                    if (logs.isEmpty()) {
                        Text(
                            text = "Belum ada aktivitas. Tekan 'Test Connection' atau 'Start Bot'.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.5f),
                            modifier = Modifier.padding(12.dp)
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            logs.asReversed().forEach { entry ->
                                Text(
                                    text = "[${entry.timestamp}] ${entry.message}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    ),
                                    color = if (entry.isError) Color(0xFFFF758F) else Color(0xFFB8F2FF)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGotoDialog) {
        AlertDialog(
            onDismissRequest = { showGotoDialog = false },
            containerColor = CyberCardBg,
            title = {
                Text(
                    text = "Goto Koordinat",
                    color = CyberNeonCyan,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Masukkan target X, Y, Z untuk SteveAI:",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    OutlinedTextField(
                        value = gotoX,
                        onValueChange = { gotoX = it },
                        label = { Text("X") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = bridgeFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mc_goto_x_input")
                    )
                    OutlinedTextField(
                        value = gotoY,
                        onValueChange = { gotoY = it },
                        label = { Text("Y") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = bridgeFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mc_goto_y_input")
                    )
                    OutlinedTextField(
                        value = gotoZ,
                        onValueChange = { gotoZ = it },
                        label = { Text("Z") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = bridgeFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mc_goto_z_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val tx = gotoX.toFloatOrNull() ?: botState.x
                        val ty = gotoY.toFloatOrNull() ?: botState.y
                        val tz = gotoZ.toFloatOrNull() ?: botState.z
                        showGotoDialog = false
                        stopObserver()
                        SteveBot.goto(tx, ty, tz)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberNeonGreen,
                        contentColor = CyberDarkBase
                    ),
                    modifier = Modifier.testTag("mc_goto_confirm_button")
                ) {
                    Text("Berangkat", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showGotoDialog = false },
                    modifier = Modifier.testTag("mc_goto_cancel_button")
                ) {
                    Text("Batal", color = Color.White.copy(alpha = 0.8f))
                }
            }
        )
    }

    if (showCustomDialog) {
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            containerColor = CyberCardBg,
            title = {
                Text(
                    text = "Custom Build (JSON)",
                    color = CyberNeonPurple,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Masukkan nama dan JSON daftar blok (dx, dy, dz, item, face) — maks ${CustomBlueprintParser.MAX_STEPS} blok.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    OutlinedTextField(
                        value = customBuildName,
                        onValueChange = { customBuildName = it },
                        label = { Text("Nama bangunan") },
                        singleLine = true,
                        colors = bridgeFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mc_custom_name_input")
                    )
                    OutlinedTextField(
                        value = customBuildJson,
                        onValueChange = {
                            customBuildJson = it
                            customBuildError = null
                        },
                        label = { Text("JSON steps / build_custom") },
                        minLines = 4,
                        maxLines = 7,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        colors = bridgeFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mc_custom_json_input")
                    )
                    customBuildError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFF758F)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val bp = CustomBlueprintParser.parseManualInput(
                            nameInput = customBuildName,
                            jsonText = customBuildJson
                        ) { warn ->
                            MinecraftBridgeRepository.addLog(warn)
                        }
                        if (bp == null) {
                            customBuildError = "JSON tidak valid, kosong, atau > ${CustomBlueprintParser.MAX_STEPS} blok."
                        } else {
                            customBuildError = null
                            showCustomDialog = false
                            stopObserver()
                            SteveBot.buildCustom(bp)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberNeonPurple,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("mc_custom_confirm_button")
                ) {
                    Text("Bangun", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCustomDialog = false },
                    modifier = Modifier.testTag("mc_custom_cancel_button")
                ) {
                    Text("Batal", color = Color.White.copy(alpha = 0.8f))
                }
            }
        )
    }
}

@Composable
private fun BridgeSectionCard(
    title: String,
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
        border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CyberNeonCyan
                )
                trailingAction?.invoke()
            }
            HorizontalDivider(color = CyberBorderCyan.copy(alpha = 0.25f))
            content()
        }
    }
}

@Composable
private fun StateMetricPill(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0x99070B14),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = Color.White.copy(alpha = 0.6f)
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BotActionButton(
    label: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun bridgeFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CyberNeonCyan,
    unfocusedBorderColor = CyberBorderCyan.copy(alpha = 0.45f),
    focusedLabelColor = CyberNeonCyan,
    unfocusedLabelColor = Color.White.copy(alpha = 0.65f),
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    cursorColor = CyberNeonCyan
)
