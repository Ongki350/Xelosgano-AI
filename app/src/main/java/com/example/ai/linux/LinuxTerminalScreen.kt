package com.example.ai.linux

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LinuxTerminalScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val info by LinuxEnvironmentRepository.runtimeInfo.collectAsStateWithLifecycle()
    val selectedMode by LinuxEnvironmentRepository.selectedMode.collectAsStateWithLifecycle()
    val workingDir by LinuxEnvironmentRepository.workingDir.collectAsStateWithLifecycle()
    val bindHostStorage by LinuxEnvironmentRepository.bindHostStorage.collectAsStateWithLifecycle()
    val isExecuting by LinuxEnvironmentRepository.isExecuting.collectAsStateWithLifecycle()
    val installProgress by LinuxEnvironmentRepository.installProgress.collectAsStateWithLifecycle()
    val lastResult by LinuxEnvironmentRepository.lastResult.collectAsStateWithLifecycle()
    val logs by LinuxEnvironmentRepository.logs.collectAsStateWithLifecycle()
    val isObserverRunning by LinuxEnvironmentRepository.isObserverRunning.collectAsStateWithLifecycle()
    val savedTask by LinuxEnvironmentRepository.currentTask.collectAsStateWithLifecycle()
    val lastError by LinuxEnvironmentRepository.lastError.collectAsStateWithLifecycle()

    var commandInput by rememberSaveable { mutableStateOf("") }
    var taskInput by rememberSaveable { mutableStateOf(savedTask) }
    var useCloudAi by rememberSaveable { mutableStateOf(false) }
    var showGuideCard by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var observerJob by remember { mutableStateOf<Job?>(null) }

    val rootfsPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                LinuxBridge.installRootfsFromUri(context, uri)
            }
        }
    }

    fun stopObserver() {
        LinuxObserver.stopAgentLoop()
        observerJob?.cancel()
        observerJob = null
    }

    fun startObserver() {
        stopObserver()
        val task = taskInput.trim().ifBlank { "cek versi OS Linux, arsitektur CPU, dan ruang disk" }
        observerJob = scope.launch {
            LinuxObserver.runAgentLoop(
                context = context,
                task = task,
                preferredMode = selectedMode,
                preferCloudAi = if (useCloudAi) true else null
            )
        }
    }

    fun runCommand(cmd: String) {
        val trimmed = cmd.trim()
        if (trimmed.isEmpty() || isExecuting) return
        scope.launch {
            LinuxBridge.executeCommand(
                context = context,
                command = trimmed,
                preferredMode = selectedMode,
                workingDir = workingDir,
                bindHostStorage = bindHostStorage
            )
        }
    }

    LaunchedEffect(Unit) {
        LinuxBridge.inspectEnvironment(context, forceRootRecheck = true)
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

    val activeEngine = info.resolveEngine(selectedMode)
    val statusColor = when {
        isObserverRunning -> CyberNeonMagenta
        isExecuting -> CyberNeonAmber
        activeEngine == LinuxEngine.ROOT_CHROOT -> CyberNeonGreen
        activeEngine == LinuxEngine.PROOT_NON_ROOT -> CyberNeonCyan
        else -> CyberNeonAmber
    }
    val statusSubtitle = when {
        isObserverRunning -> "AI Agent sedang bekerja di Linux..."
        isExecuting -> "Menjalankan perintah..."
        activeEngine != LinuxEngine.NONE -> "${activeEngine.displayName} • ${info.rootfsDistroName} (${info.abi})"
        else -> "Belum siap • ABI ${info.abi}"
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("linux_terminal_scaffold"),
        containerColor = CyberDarkBase,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CyberCardBg,
                    titleContentColor = Color.White
                ),
                navigationIcon = {
                    IconButton(
                        onClick = {
                            stopObserver()
                            onBack()
                        },
                        modifier = Modifier.testTag("linux_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali",
                            tint = CyberNeonCyan
                        )
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Terminal,
                            contentDescription = null,
                            tint = CyberNeonGreen,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Linux Sandbox",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = statusSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            scope.launch {
                                LinuxBridge.inspectEnvironment(context, forceRootRecheck = true)
                            }
                        },
                        modifier = Modifier.testTag("linux_refresh_status_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Periksa ulang lingkungan Linux",
                            tint = CyberNeonCyan
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            // 1. Kartu Status Kesiapan Runtime (Root / PRoot / Rootfs)
            RuntimeStatusCard(
                info = info,
                selectedMode = selectedMode,
                onSelectMode = { LinuxEnvironmentRepository.setSelectedMode(it) },
                showGuide = showGuideCard,
                onToggleGuide = { showGuideCard = !showGuideCard }
            )

            // 2. Kartu Manajemen Rootfs (SAF Import, Fix DNS, Hapus)
            RootfsManagementCard(
                info = info,
                bindHostStorage = bindHostStorage,
                installProgress = installProgress,
                onToggleBindStorage = { LinuxEnvironmentRepository.setBindHostStorage(it) },
                onImportRootfs = {
                    rootfsPicker.launch(
                        arrayOf(
                            "application/gzip",
                            "application/x-gzip",
                            "application/x-tar",
                            "application/x-compressed-tar",
                            "application/octet-stream",
                            "*/*"
                        )
                    )
                },
                onRepairConfig = {
                    scope.launch { LinuxBridge.repairRootfsConfig(context) }
                },
                onDeleteRootfs = { showDeleteConfirm = true }
            )

            // Error Banner (jika ada)
            AnimatedVisibility(visible = !lastError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x33FF1744),
                    border = BorderStroke(1.dp, Color(0xFFFF5252)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("linux_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Peringatan",
                            tint = Color(0xFFFF8A80),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = lastError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFCDD2)
                        )
                    }
                }
            }

            // 3. Kartu AI Agent Linux Runner
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, if (isObserverRunning) CyberNeonMagenta else CyberNeonPurple.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SmartToy,
                                contentDescription = null,
                                tint = CyberNeonPurple,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "AI Agent Linux",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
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
                            label = {
                                Text(
                                    text = if (useCloudAi) "Cloud AI" else "Lokal",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyberNeonMagenta.copy(alpha = 0.25f),
                                selectedLabelColor = CyberNeonMagenta,
                                selectedLeadingIconColor = CyberNeonMagenta,
                                labelColor = Color.White.copy(alpha = 0.75f)
                            ),
                            modifier = Modifier.testTag("linux_ai_cloud_chip")
                        )
                    }

                    OutlinedTextField(
                        value = taskInput,
                        onValueChange = { taskInput = it },
                        label = { Text("Tugas AI Agent di Linux") },
                        placeholder = { Text("Contoh: buat skrip Python cek bilangan prima lalu jalankan") },
                        colors = terminalTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("linux_ai_task_input"),
                        maxLines = 3
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { if (isObserverRunning) stopObserver() else startObserver() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isObserverRunning) Color(0xFFFF0055) else CyberNeonPurple,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("linux_ai_run_button")
                        ) {
                            Icon(
                                imageVector = if (isObserverRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isObserverRunning) "Hentikan AI Agent" else "Jalankan AI Agent",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 4. Quick Command Chips + Terminal Input
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, CyberBorderCyan),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Terminal Shell ($workingDir)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = CyberNeonCyan
                        )
                        lastResult?.let { res ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (res.isSuccess) CyberNeonGreen.copy(alpha = 0.2f) else Color(0x33FF5252),
                                border = BorderStroke(1.dp, if (res.isSuccess) CyberNeonGreen else Color(0xFFFF5252))
                            ) {
                                Text(
                                    text = "exit ${res.exitCode} • ${res.durationMs}ms",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = if (res.isSuccess) CyberNeonGreen else Color(0xFFFF8A80),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val quickCommands = listOf(
                            "uname -a",
                            "whoami",
                            "cat /etc/os-release",
                            "ls -la",
                            "df -h",
                            "python3 --version"
                        )
                        quickCommands.forEach { qCmd ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    commandInput = qCmd
                                    runCommand(qCmd)
                                },
                                enabled = !isExecuting,
                                label = {
                                    Text(
                                        text = qCmd,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Color(0x33070B14),
                                    labelColor = CyberNeonCyan
                                ),
                                modifier = Modifier.testTag("linux_quick_${qCmd.replace(" ", "_").replace("/", "_")}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = commandInput,
                            onValueChange = { commandInput = it },
                            placeholder = { Text("Masukkan perintah Linux...") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                color = Color.White
                            ),
                            colors = terminalTextFieldColors(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("linux_command_input")
                        )
                        if (isExecuting) {
                            IconButton(
                                onClick = { LinuxBridge.cancelRunningProcess() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFFF0055))
                                    .testTag("linux_stop_command_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = "Hentikan perintah",
                                    tint = Color.White
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val cmd = commandInput
                                    commandInput = ""
                                    runCommand(cmd)
                                },
                                enabled = commandInput.isNotBlank(),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (commandInput.isNotBlank()) CyberNeonCyan else Color(0xFF263248)
                                    )
                                    .testTag("linux_send_command_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Jalankan perintah Linux",
                                    tint = if (commandInput.isNotBlank()) Color(0xFF04101C) else Color.White.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }

                    // Console Output Log
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF060A14),
                        border = BorderStroke(1.dp, Color(0x3300F0FF)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 340.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Output Log (${logs.size})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = Color.White.copy(alpha = 0.6f)
                                )
                                Row {
                                    IconButton(
                                        onClick = {
                                            val allText = logs.joinToString("\n") { it.text }
                                            clipboard.setText(AnnotatedString(allText))
                                        },
                                        modifier = Modifier.testTag("linux_copy_logs_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = "Salin output",
                                            tint = CyberNeonCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { LinuxEnvironmentRepository.clearLogs() },
                                        modifier = Modifier.testTag("linux_clear_logs_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteSweep,
                                            contentDescription = "Bersihkan log",
                                            tint = Color.White.copy(alpha = 0.7f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = Color(0x2200F0FF))
                            SelectionContainer {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState())
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (logs.isEmpty()) {
                                        Text(
                                            text = "Belum ada output. Impor rootfs dan pastikan libproot.so tersedia (non-root) atau akses root (su) aktif.",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            color = Color.White.copy(alpha = 0.45f)
                                        )
                                    } else {
                                        logs.forEach { entry ->
                                            val entryColor = when {
                                                entry.isCommand -> CyberNeonCyan
                                                entry.isError -> Color(0xFFFF8A80)
                                                else -> Color(0xFFE0F2FE)
                                            }
                                            Text(
                                                text = entry.text,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.5.sp,
                                                    lineHeight = 16.sp
                                                ),
                                                color = entryColor
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = CyberCardBg,
            title = { Text("Hapus Rootfs Linux?", color = Color.White) },
            text = {
                Text(
                    "Semua file dan paket yang sudah dipasang di dalam rootfs Linux akan dihapus permanen.",
                    color = Color.White.copy(alpha = 0.8f)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch { LinuxBridge.removeRootfs(context) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF1744))
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Batal", color = CyberNeonCyan)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuntimeStatusCard(
    info: LinuxRuntimeInfo,
    selectedMode: LinuxMode,
    onSelectMode: (LinuxMode) -> Unit,
    showGuide: Boolean,
    onToggleGuide: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
        border = BorderStroke(1.dp, CyberBorderCyan),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Status Engine Linux",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CyberNeonCyan.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = info.abi,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = CyberNeonCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LinuxMode.entries.forEach { mode ->
                    FilterChip(
                        selected = selectedMode == mode,
                        onClick = { onSelectMode(mode) },
                        label = { Text(mode.shortLabel, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberNeonGreen.copy(alpha = 0.24f),
                            selectedLabelColor = CyberNeonGreen,
                            containerColor = Color(0x33070B14),
                            labelColor = Color.White.copy(alpha = 0.75f)
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selectedMode == mode,
                            borderColor = if (selectedMode == mode) CyberNeonGreen else Color(0x3300F0FF)
                        ),
                        modifier = Modifier.testTag("linux_mode_chip_${mode.id}")
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill("libproot.so", info.hasProotBinary)
                StatusPill("loader", info.hasProotLoader)
                StatusPill("loader32", info.hasProotLoader32)
                StatusPill("libtalloc.so", info.hasTallocLib)
                StatusPill("Root (su)", info.isRootAvailable)
                StatusPill("Rootfs", info.rootfsInstalled)
                StatusPill("DNS", info.hasDnsConfig)
            }

            val missing = info.missingRequirements(selectedMode)
            if (missing.isNotEmpty()) {
                Text(
                    text = "Belum lengkap: ${missing.joinToString(" • ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = CyberNeonAmber
                )
            } else {
                Text(
                    text = "Siap dijalankan dengan engine ${info.resolveEngine(selectedMode).displayName}." +
                        if (info.prootVersionOutput.isNotBlank()) "\n${info.prootVersionOutput}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = CyberNeonGreen
                )
            }

            Surface(
                onClick = onToggleGuide,
                shape = RoundedCornerShape(10.dp),
                color = Color(0x2200F0FF),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("linux_toggle_guide_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = CyberNeonCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Panduan Unduh & Build libproot.so",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberNeonCyan
                        )
                    }
                    Icon(
                        imageVector = if (showGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = CyberNeonCyan
                    )
                }
            }

            AnimatedVisibility(visible = showGuide) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "• Jalankan script: scripts/build_proot_android.sh\n" +
                            "• Output otomatis: app/src/main/jniLibs/${info.abi}/libproot.so & libproot-loader.so\n" +
                            "• Unduh rootfs (contoh Alpine minirootfs .tar.gz) lalu tekan 'Impor Rootfs'.\n" +
                            "• Panduan lengkap ada di file PANDUAN_UNDUH_LINUX.md di root proyek.",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@Composable
private fun RootfsManagementCard(
    info: LinuxRuntimeInfo,
    bindHostStorage: Boolean,
    installProgress: RootfsInstallProgress,
    onToggleBindStorage: (Boolean) -> Unit,
    onImportRootfs: () -> Unit,
    onRepairConfig: () -> Unit,
    onDeleteRootfs: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
        border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Manajemen Rootfs",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = if (info.rootfsInstalled) {
                    "${info.rootfsDistroName} • ${formatBytes(info.rootfsSizeBytes)} • Shell: ${info.rootfsShellPath}"
                } else {
                    "Belum ada rootfs terpasang. Pilih file .tar.gz atau .tar (Alpine / Debian / Ubuntu)."
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f)
            )

            AnimatedVisibility(visible = installProgress.isRunning) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = CyberNeonCyan,
                        trackColor = Color(0x3300F0FF)
                    )
                    Text(
                        text = "${installProgress.statusText} ${installProgress.currentFile}".trim(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = CyberNeonCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onImportRootfs,
                    enabled = !installProgress.isRunning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberNeonCyan,
                        contentColor = Color(0xFF04101C)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("linux_import_rootfs_button")
                ) {
                    if (installProgress.isRunning) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF04101C))
                    } else {
                        Icon(imageVector = Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Impor Rootfs", fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onRepairConfig,
                    enabled = info.rootfsInstalled && !installProgress.isRunning,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("linux_repair_rootfs_button")
                ) {
                    Icon(imageVector = Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Fix DNS", maxLines = 1)
                }
                if (info.rootfsInstalled) {
                    IconButton(
                        onClick = onDeleteRootfs,
                        modifier = Modifier.testTag("linux_delete_rootfs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Hapus Rootfs",
                            tint = Color(0xFFFF5252)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mount /sdcard ke Linux",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = "Opsional. Folder privat /host selalu tersedia.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.6f)
                    )
                }
                Switch(
                    checked = bindHostStorage,
                    onCheckedChange = onToggleBindStorage,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = CyberNeonCyan,
                        checkedTrackColor = CyberNeonCyan.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.testTag("linux_bind_sdcard_switch")
                )
            }
        }
    }
}

@Composable
private fun StatusPill(label: String, ready: Boolean) {
    val accent = if (ready) CyberNeonGreen else Color(0xFF94A3B8)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.5.sp),
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun terminalTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CyberNeonCyan,
    unfocusedBorderColor = CyberBorderCyan.copy(alpha = 0.6f),
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedLabelColor = CyberNeonCyan,
    unfocusedLabelColor = Color.White.copy(alpha = 0.65f),
    cursorColor = CyberNeonCyan
)

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb) else "${bytes / 1024L} KB"
}
