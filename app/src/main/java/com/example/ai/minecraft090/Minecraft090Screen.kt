package com.example.ai.minecraft090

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
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HolidayVillage
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Stop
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
import com.example.ai.minecraft.CustomBlueprintParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun Minecraft090Screen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val botState by Minecraft090Repository.botState.collectAsStateWithLifecycle()
    val lastCommand by Minecraft090Repository.lastCommandFlow.collectAsStateWithLifecycle()
    val lastResponse by Minecraft090Repository.lastResponseFlow.collectAsStateWithLifecycle()
    val rumahStatus by Minecraft090Repository.rumahFlow.collectAsStateWithLifecycle()
    val isObserverRunning by Minecraft090Repository.isObserverRunning.collectAsStateWithLifecycle()
    val savedTask by Minecraft090Repository.currentTask.collectAsStateWithLifecycle()
    val lastError by Minecraft090Repository.lastError.collectAsStateWithLifecycle()
    val logs by Minecraft090Repository.logs.collectAsStateWithLifecycle()

    var hostInput by rememberSaveable { mutableStateOf(Minecraft090Repository.DEFAULT_HOST) }
    var portInput by rememberSaveable { mutableStateOf(Minecraft090Repository.DEFAULT_PORT.toString()) }
    var targetPlayerInput by rememberSaveable { mutableStateOf("") }
    var taskInput by rememberSaveable { mutableStateOf(savedTask) }
    var useCloudAi by rememberSaveable { mutableStateOf(false) }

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
        Minecraft090Observer.stopObserverLoop()
        observerJob?.cancel()
        observerJob = null
    }

    fun startObserver() {
        stopObserver()
        val effectiveTask = taskInput.trim().ifBlank { "bangun rumah di dekat pemain" }
        observerJob = scope.launch {
            Minecraft090Observer.runObserverLoop(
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
        isObserverRunning -> "AI Observer Aktif — SteveAI 0.9.0"
        botState.connected && botState.loggedIn -> "Terhubung • ${botState.botName} (EID ${botState.eid}, RakNet v${botState.raknetVersion})"
        botState.connected -> "Terhubung ke ${botState.host}:${botState.port}"
        else -> "RakNet UDP Protokol 16 • ${hostInput.ifBlank { "127.0.0.1" }}:${portInput.ifBlank { "19132" }}"
    }
    val statusColor = when {
        isObserverRunning -> CyberNeonGreen
        botState.connected -> CyberNeonCyan
        else -> Color.White.copy(alpha = 0.65f)
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("minecraft_090_bridge_screen"),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = CyberDarkBase,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.SportsEsports,
                            contentDescription = null,
                            tint = CyberNeonCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Minecraft PE 0.9.0 Bridge",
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
                        modifier = Modifier.testTag("mc090_back_button")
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
            // Card 1: Koneksi RakNet UDP (Protokol 16)
            Section090Card(title = "Koneksi RakNet UDP (Protokol 16)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = { hostInput = it },
                        label = { Text("Host / IP") },
                        singleLine = true,
                        colors = field090Colors(),
                        modifier = Modifier
                            .weight(1.7f)
                            .testTag("mc090_host_input")
                    )
                    OutlinedTextField(
                        value = portInput,
                        onValueChange = { portInput = it.filter { ch -> ch.isDigit() }.take(5) },
                        label = { Text("Port") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = field090Colors(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mc090_port_input")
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
                                val parsedPort = portInput.toIntOrNull() ?: Minecraft090Repository.DEFAULT_PORT
                                scope.launch {
                                    connFeedback = SteveBot090.testConnection(hostInput, parsedPort)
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
                            .testTag("mc090_test_connection_button")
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
                                SteveBot090.disconnect()
                                connFeedback = true to "Bot SteveAI 0.9.0 diputuskan."
                            } else if (!isConnecting) {
                                isConnecting = true
                                connFeedback = null
                                val parsedPort = portInput.toIntOrNull() ?: Minecraft090Repository.DEFAULT_PORT
                                scope.launch {
                                    connFeedback = SteveBot090.connect(hostInput, parsedPort)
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
                            .testTag("mc090_start_bot_button")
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
                                .testTag("mc090_connection_feedback")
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
            Section090Card(title = "State SteveAI (0.9.0)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Metric090Pill(
                        icon = Icons.Default.LocationOn,
                        label = "Posisi",
                        value = String.format(Locale.US, "%.1f, %.1f, %.1f", botState.x, botState.y, botState.z),
                        accent = CyberNeonCyan,
                        modifier = Modifier.weight(1.3f)
                    )
                    Metric090Pill(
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
                    Metric090Pill(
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
                    Metric090Pill(
                        icon = Icons.Default.Home,
                        label = "Rumah",
                        value = rumahStatus,
                        accent = CyberNeonPurple,
                        modifier = Modifier.weight(0.9f)
                    )
                }
                Text(
                    text = "Status: ${botState.statusMessage} • RakNet v${botState.raknetVersion} • Aksi: ${botState.activeCommand} • Antrean: ${botState.queueSize} • Belum ACK: ${botState.pendingAckCount} • Ping: ${if (botState.pingMs >= 0) "${botState.pingMs}ms" else "-"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = Color.White.copy(alpha = 0.72f)
                )
            }

            // Card 3: Kontrol Manual
            Section090Card(title = "Kontrol Bot SteveAI 0.9.0") {
                OutlinedTextField(
                    value = targetPlayerInput,
                    onValueChange = { targetPlayerInput = it },
                    label = { Text("Nama pemain yang diikuti (kosong = terdekat)") },
                    singleLine = true,
                    colors = field090Colors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mc090_target_player_input")
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 3
                ) {
                    Action090Button(
                        label = "Follow",
                        icon = Icons.Default.DirectionsRun,
                        accent = CyberNeonGreen,
                        testTag = "mc090_btn_follow",
                        modifier = Modifier.weight(1f)
                    ) { SteveBot090.follow(targetPlayerInput) }

                    Action090Button(
                        label = "Jump",
                        icon = Icons.Default.ArrowUpward,
                        accent = CyberNeonCyan,
                        testTag = "mc090_btn_jump",
                        modifier = Modifier.weight(1f)
                    ) { SteveBot090.jump() }

                    Action090Button(
                        label = "Tower",
                        icon = Icons.Default.Build,
                        accent = CyberNeonAmber,
                        testTag = "mc090_btn_tower",
                        modifier = Modifier.weight(1f)
                    ) { SteveBot090.tower() }

                    Action090Button(
                        label = "Wall",
                        icon = Icons.Default.Layers,
                        accent = CyberNeonPurple,
                        testTag = "mc090_btn_wall",
                        modifier = Modifier.weight(1f)
                    ) { SteveBot090.wall() }

                    Action090Button(
                        label = "House",
                        icon = Icons.Default.Home,
                        accent = CyberNeonAmber,
                        testTag = "mc090_btn_house",
                        modifier = Modifier.weight(1f)
                    ) {
                        stopObserver()
                        SteveBot090.house()
                    }

                    Action090Button(
                        label = "Modern",
                        icon = Icons.Default.HolidayVillage,
                        accent = CyberNeonAmber,
                        testTag = "mc090_btn_modern_house",
                        modifier = Modifier.weight(1f)
                    ) {
                        stopObserver()
                        SteveBot090.buildModernHouse()
                    }

                    Action090Button(
                        label = "Destroy",
                        icon = Icons.Default.Delete,
                        accent = CyberNeonMagenta,
                        testTag = "mc090_btn_destroy",
                        modifier = Modifier.weight(1f)
                    ) { SteveBot090.destroy() }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Action090Button(
                        label = "Custom",
                        icon = Icons.Default.Construction,
                        accent = CyberNeonPurple,
                        testTag = "mc090_btn_custom",
                        modifier = Modifier.weight(1f)
                    ) {
                        customBuildError = null
                        showCustomDialog = true
                    }
                    Action090Button(
                        label = "Stop",
                        icon = Icons.Default.Stop,
                        accent = Color(0xFFFF758F),
                        testTag = "mc090_btn_stop",
                        modifier = Modifier.weight(1f)
                    ) {
                        stopObserver()
                        SteveBot090.stop()
                    }
                }
            }

            // Card 4: AI Observer Loop
            Section090Card(title = "AI Observer 0.9.0 (Loop 2 detik)") {
                OutlinedTextField(
                    value = taskInput,
                    onValueChange = { taskInput = it },
                    label = { Text("Tugas untuk AI mengontrol SteveAI") },
                    minLines = 2,
                    maxLines = 3,
                    colors = field090Colors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mc090_observer_task_input")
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
                            .testTag("mc090_observer_cloud_chip")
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
                            .testTag("mc090_start_ai_observer_button")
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

            // Card 5: Log Aktivitas (Hex TX/RX)
            Section090Card(
                title = "Log Aktivitas (${logs.size})",
                trailingAction = {
                    IconButton(
                        onClick = { Minecraft090Repository.clearLogs() },
                        modifier = Modifier.testTag("mc090_clear_logs_button")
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

    if (showCustomDialog) {
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            containerColor = CyberCardBg,
            title = {
                Text(
                    text = "Custom Build 0.9.0 (JSON)",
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
                        colors = field090Colors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mc090_custom_name_input")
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
                        colors = field090Colors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mc090_custom_json_input")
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
                            Minecraft090Repository.addLog(warn)
                        }
                        if (bp == null) {
                            customBuildError = "JSON tidak valid, kosong, atau > ${CustomBlueprintParser.MAX_STEPS} blok."
                        } else {
                            customBuildError = null
                            showCustomDialog = false
                            stopObserver()
                            SteveBot090.buildCustom(bp)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberNeonPurple,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("mc090_custom_confirm_button")
                ) {
                    Text("Bangun", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCustomDialog = false },
                    modifier = Modifier.testTag("mc090_custom_cancel_button")
                ) {
                    Text("Batal", color = Color.White.copy(alpha = 0.8f))
                }
            }
        )
    }
}

@Composable
private fun Section090Card(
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
private fun Metric090Pill(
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
private fun Action090Button(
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
private fun field090Colors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CyberNeonCyan,
    unfocusedBorderColor = CyberBorderCyan.copy(alpha = 0.45f),
    focusedLabelColor = CyberNeonCyan,
    unfocusedLabelColor = Color.White.copy(alpha = 0.65f),
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    cursorColor = CyberNeonCyan
)
