package com.example.ai.minecraft120

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.example.ai.kotensor.otaktiru.OtakTiruFitur
import com.example.ai.kotensor.otaktiru.OtakTiruTrainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun Minecraft120Screen(
    onBack: () -> Unit,
    onOpenOtakTiru: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val botState by Minecraft120Repository.botState.collectAsStateWithLifecycle()
    val lastCommand by Minecraft120Repository.lastCommandFlow.collectAsStateWithLifecycle()
    val lastResponse by Minecraft120Repository.lastResponseFlow.collectAsStateWithLifecycle()
    val isObserverRunning by Minecraft120Repository.isObserverRunning.collectAsStateWithLifecycle()
    val savedTask by Minecraft120Repository.currentTask.collectAsStateWithLifecycle()
    val lastError by Minecraft120Repository.lastError.collectAsStateWithLifecycle()
    val progress by Minecraft120Repository.progress.collectAsStateWithLifecycle()
    val logs by Minecraft120Repository.logs.collectAsStateWithLifecycle()

    var hostInput by rememberSaveable { mutableStateOf(Minecraft120Repository.DEFAULT_HOST) }
    var portInput by rememberSaveable { mutableStateOf(Minecraft120Repository.DEFAULT_PORT.toString()) }
    var chatInput by rememberSaveable { mutableStateOf("") }
    var taskInput by rememberSaveable { mutableStateOf(savedTask) }
    var useCloudAi by rememberSaveable { mutableStateOf(false) }
    var isTestingConnection by remember { mutableStateOf(false) }
    var isConnecting by remember { mutableStateOf(false) }
    var showKuasaMenu by remember { mutableStateOf(false) }
    var showTujuanMenu by remember { mutableStateOf(false) }
    var observerJob by remember { mutableStateOf<Job?>(null) }

    val ktnPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val ok = runCatching {
                    val target = File(context.filesDir, "otak_tiru_imported.ktn")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                    Minecraft120Bot.loadOtakTiru(target.absolutePath)
                }.getOrDefault(false)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        if (ok) "Model Otak Tiru berhasil dimuat" else "Gagal memuat file .ktn",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    BackHandler { onBack() }

    DisposableEffect(Unit) {
        onDispose {
            observerJob?.cancel()
            Minecraft120Observer.stopObserverLoop()
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = CyberNeonCyan,
        unfocusedBorderColor = CyberBorderCyan.copy(alpha = 0.45f),
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        cursorColor = CyberNeonCyan,
        focusedLabelColor = CyberNeonCyan,
        unfocusedLabelColor = Color.White.copy(alpha = 0.6f)
    )

    Scaffold(
        containerColor = CyberDarkBase,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Minecraft PE 1.2.0 Bridge",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Protokol 137 • AES-256-CFB8 • JWT ES384",
                            color = CyberNeonPurple,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("mc120_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali",
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { Minecraft120Repository.clearLogs() },
                        modifier = Modifier.testTag("mc120_clear_logs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Bersihkan log",
                            tint = CyberNeonCyan
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CyberDarkBase)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Operator / Activate Cheats Warning Banner
            Surface(
                color = CyberNeonAmber.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Peringatan Operator",
                        tint = CyberNeonAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Untuk perintah /fill (Istana Negara) & Kuasa Presiden: aktifkan Activate Cheats + jadikan bot SteveAI sebagai Operator di game Minecraft PE 1.2.0.",
                        color = CyberNeonAmber,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            // Card 1: Koneksi RakNet v8
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, if (botState.connected) CyberNeonGreen.copy(alpha = 0.6f) else CyberBorderCyan.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.WifiTethering, contentDescription = null, tint = CyberNeonCyan)
                        Text(
                            text = "Koneksi LAN MCPE 1.2.0",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hostInput,
                            onValueChange = { hostInput = it },
                            label = { Text("Host / IP") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1.7f)
                                .testTag("mc120_host_input")
                        )
                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { portInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Port") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mc120_port_input")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val port = portInput.toIntOrNull() ?: Minecraft120Repository.DEFAULT_PORT
                                scope.launch {
                                    isTestingConnection = true
                                    Minecraft120Bot.testConnection(hostInput, port)
                                    isTestingConnection = false
                                }
                            },
                            enabled = !isTestingConnection && !isConnecting,
                            border = BorderStroke(1.dp, CyberNeonCyan),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("mc120_test_button")
                        ) {
                            if (isTestingConnection) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = CyberNeonCyan)
                            } else {
                                Text("Test Ping", color = CyberNeonCyan, fontSize = 13.sp)
                            }
                        }

                        Button(
                            onClick = {
                                if (botState.connected) {
                                    observerJob?.cancel()
                                    Minecraft120Observer.stopObserverLoop()
                                    Minecraft120Bot.disconnect()
                                } else {
                                    val port = portInput.toIntOrNull() ?: Minecraft120Repository.DEFAULT_PORT
                                    scope.launch {
                                        isConnecting = true
                                        Minecraft120Bot.connect(hostInput, port)
                                        isConnecting = false
                                    }
                                }
                            },
                            enabled = !isConnecting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (botState.connected) CyberNeonMagenta else CyberNeonGreen,
                                contentColor = CyberDarkBase
                            ),
                            modifier = Modifier
                                .weight(1.2f)
                                .heightIn(min = 48.dp)
                                .testTag("mc120_connect_button")
                        ) {
                            if (isConnecting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = CyberDarkBase)
                            } else {
                                Icon(
                                    imageVector = if (botState.connected) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (botState.connected) "Putus" else "Sambung",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                    Text(
                        text = botState.statusMessage,
                        color = if (botState.loggedIn) CyberNeonGreen else Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp
                    )
                }
            }

            // Card 2: Status Dunia & Enkripsi
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = if (botState.encryptionActive) CyberNeonGreen else CyberNeonAmber)
                        Text(
                            text = "Status SteveAI 1.2.0",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusChip120("RakNet v${botState.raknetVersion}", CyberNeonCyan)
                        StatusChip120(
                            if (botState.encryptionActive) "AES-256 Aktif" else "Belum Terenkripsi",
                            if (botState.encryptionActive) CyberNeonGreen else CyberNeonAmber
                        )
                        StatusChip120("Mode: ${botState.mode}", CyberNeonPurple)
                        if (botState.presiden) StatusChip120("PRESIDEN", CyberNeonAmber)
                        if (botState.operator) StatusChip120("OP", CyberNeonGreen)
                    }
                    HorizontalDivider(color = CyberBorderCyan.copy(alpha = 0.25f))
                    Text(
                        text = String.format(
                            Locale.US,
                            "EID: %d • Posisi: (%.1f, %.1f, %.1f)",
                            botState.eid, botState.x, botState.y, botState.z
                        ),
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "Pemain terdekat: ${botState.nearestPlayer} (${if (botState.nearestDistance >= 0f) String.format(Locale.US, "%.1fm", botState.nearestDistance) else "-"}) • Mob: ${botState.mobs.size}",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Istana Negara: ${botState.istanaStatus} • ${botState.tasSummary}",
                        color = CyberNeonCyan.copy(alpha = 0.9f),
                        fontSize = 12.sp
                    )
                }
            }

            // Card 3: Kontrol Bot, Presiden & Istana Negara
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Kontrol Bot & Presiden",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )

                    AnimatedVisibility(visible = progress != null) {
                        progress?.let { p ->
                            val frac = (p.current.toFloat() / p.total.coerceAtLeast(1)).coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "${p.label}: ${p.message} (${p.current}/${p.total})",
                                    color = CyberNeonGreen,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                LinearProgressIndicator(
                                    progress = { frac },
                                    color = CyberNeonGreen,
                                    trackColor = CyberBorderCyan.copy(alpha = 0.2f),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ActionBtn120("Ikuti", Icons.Default.DirectionsRun, CyberNeonGreen, botState.loggedIn, "mc120_btn_follow") { Minecraft120Bot.follow() }
                        ActionBtn120("Diam", Icons.Default.Stop, CyberNeonMagenta, botState.loggedIn, "mc120_btn_stop") { Minecraft120Bot.stop() }
                        ActionBtn120("Sini", Icons.Default.LocationOn, CyberNeonCyan, botState.loggedIn, "mc120_btn_come") { Minecraft120Bot.come() }
                        ActionBtn120("Jaga", Icons.Default.Shield, CyberNeonAmber, botState.loggedIn, "mc120_btn_guard") { Minecraft120Bot.guard() }
                        ActionBtn120("Tebang", Icons.Default.Forest, CyberNeonGreen, botState.loggedIn, "mc120_btn_chop") { Minecraft120Bot.chop() }
                        ActionBtn120("Pedang", Icons.Default.Shield, CyberNeonPurple, botState.loggedIn, "mc120_btn_sword") { Minecraft120Bot.equipSword() }
                        ActionBtn120("Lompat", Icons.Default.ArrowUpward, CyberNeonCyan, botState.loggedIn, "mc120_btn_jump") { Minecraft120Bot.jump() }
                        ActionBtn120("Presiden", Icons.Default.Gavel, CyberNeonAmber, botState.loggedIn, "mc120_btn_president") { Minecraft120Bot.jadiPresiden() }
                        ActionBtn120("Istana", Icons.Default.AccountBalance, CyberNeonPurple, botState.loggedIn, "mc120_btn_palace") { Minecraft120Bot.bangunIstana() }
                        ActionBtn120("Pulang", Icons.Default.Home, CyberNeonCyan, botState.loggedIn && botState.istana, "mc120_btn_home") { Minecraft120Bot.pulang() }
                        ActionBtn120("Pidato", Icons.Default.RecordVoiceOver, CyberNeonAmber, botState.loggedIn, "mc120_btn_speech") { Minecraft120Bot.pidato() }

                        // Dropdown Kuasa Presiden
                        Box {
                            OutlinedButton(
                                onClick = { showKuasaMenu = true },
                                enabled = botState.loggedIn,
                                border = BorderStroke(1.dp, CyberNeonAmber),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("mc120_btn_kuasa")
                            ) {
                                Icon(Icons.Default.Bolt, contentDescription = null, tint = CyberNeonAmber, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Kuasa", color = CyberNeonAmber, fontSize = 12.sp)
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = CyberNeonAmber, modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(
                                expanded = showKuasaMenu,
                                onDismissRequest = { showKuasaMenu = false }
                            ) {
                                Minecraft120Bot.KUASA_COMMANDS.keys.forEach { power ->
                                    DropdownMenuItem(
                                        text = { Text("Kuasa: ${power.replace('_', ' ')}") },
                                        onClick = {
                                            showKuasaMenu = false
                                            Minecraft120Bot.kuasa(power)
                                        },
                                        modifier = Modifier.testTag("mc120_kuasa_$power")
                                    )
                                }
                            }
                        }
                    }

                    // Chat / Command input
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = chatInput,
                            onValueChange = { chatInput = it },
                            label = { Text("Chat / perintah (/fill, /time, dll)") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mc120_chat_input")
                        )
                        IconButton(
                            onClick = {
                                if (chatInput.isNotBlank()) {
                                    Minecraft120Bot.sendChat(chatInput)
                                    chatInput = ""
                                }
                            },
                            enabled = botState.loggedIn && chatInput.isNotBlank(),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mc120_send_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Kirim chat atau command",
                                tint = if (botState.loggedIn) CyberNeonCyan else Color.White.copy(alpha = 0.35f)
                            )
                        }
                    }
                }
            }

            // Card 4: AI Observer Loop (2s)
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, if (isObserverRunning) CyberNeonPurple else CyberBorderCyan.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.SmartToy, contentDescription = null, tint = CyberNeonPurple)
                        Text(
                            text = "AI Observer (2 detik)",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                    OutlinedTextField(
                        value = taskInput,
                        onValueChange = { taskInput = it },
                        label = { Text("Tugas AI untuk SteveAI") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mc120_observer_task_input")
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilterChip(
                            selected = useCloudAi,
                            onClick = { useCloudAi = !useCloudAi },
                            label = { Text("Cloud AI", fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Default.Cloud, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyberNeonCyan.copy(alpha = 0.25f),
                                selectedLabelColor = CyberNeonCyan,
                                labelColor = Color.White.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("mc120_cloud_ai_chip")
                        )
                        Button(
                            onClick = {
                                if (isObserverRunning) {
                                    observerJob?.cancel()
                                    Minecraft120Observer.stopObserverLoop()
                                } else {
                                    observerJob = scope.launch {
                                        Minecraft120Observer.runObserverLoop(
                                            context = context,
                                            task = taskInput,
                                            intervalMs = 2000L,
                                            preferCloudAi = if (useCloudAi) true else null
                                        )
                                    }
                                }
                            },
                            enabled = botState.loggedIn || isObserverRunning,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isObserverRunning) CyberNeonMagenta else CyberNeonPurple,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("mc120_observer_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isObserverRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isObserverRunning) "Stop AI" else "Jalankan AI", fontWeight = FontWeight.Bold)
                        }
                    }
                    if (lastCommand.isNotBlank() || lastResponse.isNotBlank()) {
                        Text(
                            text = "Aksi terakhir: $lastCommand → $lastResponse",
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 11.sp
                        )
                    }
                    lastError?.let { err ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = CyberNeonMagenta, modifier = Modifier.size(16.dp))
                            Text(text = err, color = CyberNeonMagenta, fontSize = 11.sp)
                        }
                    }
                }
            }

            // Card 4b: Mode Tiru (Otak Tiru Transformer)
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(
                    1.dp,
                    if (botState.modeTiru) CyberNeonCyan else CyberBorderCyan.copy(alpha = 0.45f)
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("mc120_mode_tiru_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Psychology, contentDescription = null, tint = CyberNeonCyan)
                            Column {
                                Text(
                                    text = "Mode Tiru (Otak Tiru Transformer)",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = if (botState.otakTiruLoaded) {
                                        String.format(Locale.US, "Model siap • Akurasi %.1f%%", botState.otakTiruAccuracy)
                                    } else {
                                        "Model .ktn belum dimuat"
                                    },
                                    color = if (botState.otakTiruLoaded) CyberNeonGreen else CyberNeonAmber,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Switch(
                            checked = botState.modeTiru,
                            onCheckedChange = { enabled ->
                                scope.launch(Dispatchers.IO) {
                                    Minecraft120Bot.setModeTiru(enabled)
                                    if (enabled && !Minecraft120Bot.isModeTiru()) {
                                        withContext(Dispatchers.Main) {
                                            Toast.makeText(
                                                context,
                                                "Muat model .ktn dulu atau latih di Otak Tiru Trainer",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = CyberDarkBase,
                                checkedTrackColor = CyberNeonCyan
                            ),
                            modifier = Modifier.testTag("mc120_mode_tiru_switch")
                        )
                    }

                    Text(
                        text = "Mode Tiru menggantikan AI Observer untuk gerakan — LLM hanya set tujuan.",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { showTujuanMenu = true },
                                border = BorderStroke(1.dp, CyberNeonPurple),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("mc120_tujuan_dropdown")
                            ) {
                                Text(
                                    text = "Tujuan: ${botState.tujuanTiru}",
                                    color = CyberNeonPurple,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = CyberNeonPurple, modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(
                                expanded = showTujuanMenu,
                                onDismissRequest = { showTujuanMenu = false }
                            ) {
                                OtakTiruFitur.TUJUAN.forEach { t ->
                                    DropdownMenuItem(
                                        text = { Text(t) },
                                        onClick = {
                                            showTujuanMenu = false
                                            Minecraft120Bot.setTujuanTiru(t)
                                        },
                                        modifier = Modifier.testTag("mc120_tujuan_$t")
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val defaultFile = File(OtakTiruTrainer.DEFAULT_MODEL_PATH)
                                if (defaultFile.exists()) {
                                    scope.launch(Dispatchers.IO) {
                                        val ok = Minecraft120Bot.loadOtakTiru(defaultFile.absolutePath)
                                        withContext(Dispatchers.Main) {
                                            Toast.makeText(
                                                context,
                                                if (ok) "Model default dimuat" else "Gagal memuat model default",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                } else {
                                    ktnPickerLauncher.launch(arrayOf("*/*"))
                                }
                            },
                            border = BorderStroke(1.dp, CyberNeonCyan),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("mc120_load_model_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = CyberNeonCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Load Model", color = CyberNeonCyan, fontSize = 12.sp)
                        }
                    }

                    if (botState.modeTiru && botState.lastPrediksiText.isNotBlank()) {
                        Surface(
                            color = CyberNeonCyan.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CyberNeonCyan.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Prediksi aktif: ${botState.lastPrediksiText}",
                                color = CyberNeonCyan,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Button(
                        onClick = onOpenOtakTiru,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberNeonPurple,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("mc120_open_otak_tiru_button")
                    ) {
                        Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Buka Otak Tiru Trainer", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }

            // Card 5: Log Aktivitas
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Log Aktivitas (${logs.size})",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    if (logs.isEmpty()) {
                        Text(
                            text = "Belum ada log. Tekan Test Ping atau Sambung ke server MCPE 1.2.0.",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp
                        )
                    } else {
                        logs.takeLast(40).reversed().forEach { entry ->
                            Text(
                                text = "[${entry.timestamp}] ${entry.message}",
                                color = if (entry.isError) CyberNeonMagenta else Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusChip120(text: String, accent: Color) {
    Surface(
        color = accent.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
    ) {
        Text(
            text = text,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ActionBtn120(
    label: String,
    icon: ImageVector,
    accent: Color,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        border = BorderStroke(1.dp, if (enabled) accent else Color.White.copy(alpha = 0.2f)),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) accent else Color.White.copy(alpha = 0.35f),
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            color = if (enabled) accent else Color.White.copy(alpha = 0.35f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
