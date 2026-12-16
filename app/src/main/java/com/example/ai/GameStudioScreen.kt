package com.example.ai

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsEsports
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.example.ai.gamestudio.GamePorterTab
import com.example.ai.gamestudio.GameProjectZipper
import java.io.File
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameStudioScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var projectName by remember { mutableStateOf("neon_dodger") }
    var existingProjects by remember { mutableStateOf<List<String>>(emptyList()) }
    var projectFiles by remember { mutableStateOf(listOf("index.html", "game.js")) }
    var selectedFileName by remember { mutableStateOf("index.html") }
    var fileContent by remember { mutableStateOf("") }

    var createPrompt by remember { mutableStateOf("Game arcade dodge neon dengan skor dan tombol kiri/kanan") }
    var editPrompt by remember { mutableStateOf("") }
    var useCloudAi by remember { mutableStateOf(false) }

    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isErrorStatus by remember { mutableStateOf(false) }
    var lastAppliedEdits by remember { mutableStateOf<List<FileEdit>>(emptyList()) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var exportedZipFile by remember { mutableStateOf<File?>(null) }
    var selectedStudioTab by remember { mutableIntStateOf(0) }

    val settingsSnapshot = remember { SettingsRepository.load(context) }
    val isLocalModelReady = ModelHandleHolder.handle != 0L && LlamaNativeBridge.isNativeLibLoaded
    val isCloudKeyReady = settingsSnapshot.openRouterApiKey.isNotBlank()

    fun refreshWorkspace(preferredFile: String? = null) {
        val safeProj = GameAgentHelper.sanitizeProjectFolder(projectName)
        existingProjects = GameAgentHelper.listProjects(context)
        val files = GameAgentHelper.listProjectFiles(context, safeProj)
        projectFiles = files
        val activeFile = when {
            preferredFile != null && files.contains(preferredFile) -> preferredFile
            files.contains(selectedFileName) -> selectedFileName
            else -> files.firstOrNull() ?: "index.html"
        }
        selectedFileName = activeFile
        fileContent = GameAgentHelper.readProjectFile(context, safeProj, activeFile)
    }

    LaunchedEffect(projectName) {
        refreshWorkspace()
    }

    BackHandler {
        if (showPreviewDialog) {
            showPreviewDialog = false
        } else {
            onBack()
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = CyberNeonCyan,
        unfocusedBorderColor = CyberBorderCyan,
        focusedLabelColor = CyberNeonCyan,
        unfocusedLabelColor = Color.White.copy(alpha = 0.72f),
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        cursorColor = CyberNeonCyan
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        CyberDarkBase,
                        Color(0xFF0B1120),
                        Color(0xFF060912)
                    )
                )
            )
            .testTag("game_studio_screen_root")
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("game_studio_back_button")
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
                                imageVector = Icons.Default.SportsEsports,
                                contentDescription = null,
                                tint = CyberNeonCyan,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Game Studio",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = Color.White
                            )
                        }
                    },
                    actions = {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (useCloudAi) {
                                CyberNeonMagenta.copy(alpha = 0.16f)
                            } else {
                                CyberNeonCyan.copy(alpha = 0.16f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (useCloudAi) CyberBorderMagenta else CyberBorderCyan
                            ),
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Text(
                                text = if (useCloudAi) "Cloud AI" else "AI Lokal",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (useCloudAi) CyberNeonMagenta else CyberNeonCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xEE070B14),
                        titleContentColor = Color.White
                    )
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                TabRow(
                    selectedTabIndex = selectedStudioTab,
                    containerColor = Color(0xEE070B14),
                    contentColor = CyberNeonCyan,
                    indicator = { tabPositions ->
                        if (selectedStudioTab < tabPositions.size) {
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedStudioTab]),
                                color = if (selectedStudioTab == 0) CyberNeonCyan else CyberNeonMagenta
                            )
                        }
                    },
                    modifier = Modifier.testTag("game_studio_tab_row")
                ) {
                    Tab(
                        selected = selectedStudioTab == 0,
                        onClick = { selectedStudioTab = 0 },
                        text = {
                            Text(
                                text = "Studio & Editor",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (selectedStudioTab == 0) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedStudioTab == 0) CyberNeonCyan else Color.White.copy(alpha = 0.72f)
                            )
                        },
                        modifier = Modifier.testTag("tab_studio_editor")
                    )
                    Tab(
                        selected = selectedStudioTab == 1,
                        onClick = { selectedStudioTab = 1 },
                        text = {
                            Text(
                                text = "Port Game PC",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (selectedStudioTab == 1) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedStudioTab == 1) CyberNeonMagenta else Color.White.copy(alpha = 0.72f)
                            )
                        },
                        modifier = Modifier.testTag("tab_port_game_pc")
                    )
                }

                if (selectedStudioTab == 1) {
                    GamePorterTab(
                        projectName = projectName,
                        onProjectNameChange = { projectName = it },
                        useCloudAi = useCloudAi,
                        onUseCloudAiChange = { useCloudAi = it },
                        isLocalModelReady = isLocalModelReady,
                        isCloudKeyReady = isCloudKeyReady,
                        onTemplateSaved = { primaryFile ->
                            refreshWorkspace(primaryFile)
                        },
                        onOpenEditorTab = { selectedStudioTab = 0 },
                        onPreviewGame = { showPreviewDialog = true }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("game_studio_scroll_list"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                // 1. Proyek & Mesin AI
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 760.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                        border = BorderStroke(1.dp, CyberBorderCyan)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Proyek & Mesin AI",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = CyberNeonCyan
                            )

                            OutlinedTextField(
                                value = projectName,
                                onValueChange = { projectName = it },
                                label = { Text("Nama Proyek Game") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("game_project_name_input")
                            )

                            if (existingProjects.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Proyek Tersimpan:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.72f)
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(existingProjects) { proj ->
                                            val isSelected = GameAgentHelper.sanitizeProjectFolder(projectName) == proj
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = { projectName = proj },
                                                label = {
                                                    Text(
                                                        text = proj,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 12.sp
                                                    )
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = CyberNeonCyan.copy(alpha = 0.22f),
                                                    selectedLabelColor = CyberNeonCyan,
                                                    labelColor = Color.White.copy(alpha = 0.85f)
                                                ),
                                                modifier = Modifier.testTag("game_project_chip_$proj")
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilterChip(
                                    selected = !useCloudAi,
                                    onClick = { useCloudAi = false },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Memory,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (isLocalModelReady) "AI Lokal (Siap)" else "AI Lokal (Offline)",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 12.sp
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyberNeonCyan.copy(alpha = 0.2f),
                                        selectedLabelColor = CyberNeonCyan,
                                        selectedLeadingIconColor = CyberNeonCyan,
                                        labelColor = Color.White.copy(alpha = 0.82f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("engine_local_chip")
                                )

                                FilterChip(
                                    selected = useCloudAi,
                                    onClick = { useCloudAi = true },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Cloud,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (isCloudKeyReady) "Cloud (Siap)" else "Cloud (Perlu Key)",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 12.sp
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyberNeonMagenta.copy(alpha = 0.2f),
                                        selectedLabelColor = CyberNeonMagenta,
                                        selectedLeadingIconColor = CyberNeonMagenta,
                                        labelColor = Color.White.copy(alpha = 0.82f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("engine_cloud_chip")
                                )
                            }
                        }
                    }
                }

                // 2. Buat Game Baru & Edit Per Baris
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 760.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                        border = BorderStroke(1.dp, CyberBorderMagenta)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Asisten Pembuat & Editor Game",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = CyberNeonMagenta
                            )

                            OutlinedTextField(
                                value = createPrompt,
                                onValueChange = { createPrompt = it },
                                label = { Text("Konsep Game Baru (HTML/JS/Canvas)") },
                                minLines = 2,
                                maxLines = 4,
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("game_create_prompt_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (createPrompt.isBlank()) {
                                            statusMessage = "Isi konsep game terlebih dahulu."
                                            isErrorStatus = true
                                            return@Button
                                        }
                                        isBusy = true
                                        isErrorStatus = false
                                        statusMessage = "AI sedang membuat index.html dan game.js..."
                                        lastAppliedEdits = emptyList()
                                        coroutineScope.launch {
                                            try {
                                                GameAgentHelper.createGameWithAi(
                                                    context = context,
                                                    projectFolder = projectName,
                                                    gameIdea = createPrompt,
                                                    useCloudAi = useCloudAi
                                                )
                                                refreshWorkspace("index.html")
                                                statusMessage = "Game baru berhasil dibuat di proyek '${GameAgentHelper.sanitizeProjectFolder(projectName)}'."
                                                isErrorStatus = false
                                            } catch (t: Throwable) {
                                                statusMessage = t.localizedMessage ?: t.message ?: "Gagal membuat game baru."
                                                isErrorStatus = true
                                            } finally {
                                                isBusy = false
                                            }
                                        }
                                    },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyberNeonCyan,
                                        contentColor = CyberDarkBase
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("create_new_game_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoFixHigh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Buat Game Baru", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }

                                OutlinedButton(
                                    onClick = {
                                        coroutineScope.launch {
                                            withContext(Dispatchers.IO) {
                                                GameAgentHelper.createStarterTemplate(
                                                    context = context,
                                                    projectFolder = projectName,
                                                    gameTitle = projectName
                                                )
                                            }
                                            refreshWorkspace("index.html")
                                            lastAppliedEdits = emptyList()
                                            statusMessage = "Template starter Canvas berhasil dibuat. Silakan preview atau edit per baris."
                                            isErrorStatus = false
                                        }
                                    },
                                    enabled = !isBusy,
                                    border = BorderStroke(1.dp, CyberBorderCyan),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyberNeonCyan),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("starter_template_button")
                                ) {
                                    Text("Template Dasar", fontSize = 12.sp)
                                }
                            }

                            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                            OutlinedTextField(
                                value = editPrompt,
                                onValueChange = { editPrompt = it },
                                label = { Text("Perintah Edit Berdasarkan Nomor Baris") },
                                placeholder = {
                                    Text(
                                        "Contoh: Ubah baris 42 di index.html menjadi tombol Mulai",
                                        color = Color.White.copy(alpha = 0.45f)
                                    )
                                },
                                minLines = 2,
                                maxLines = 4,
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("game_edit_prompt_input")
                            )

                            Button(
                                onClick = {
                                    if (editPrompt.isBlank()) {
                                        statusMessage = "Tulis perintah edit terlebih dahulu (misal: Ubah baris 12 di game.js...)."
                                        isErrorStatus = true
                                        return@Button
                                    }
                                    isBusy = true
                                    isErrorStatus = false
                                    statusMessage = "AI sedang menganalisis nomor baris dan menerapkan edit..."
                                    coroutineScope.launch {
                                        try {
                                            val result = GameAgentHelper.editGameWithAi(
                                                context = context,
                                                projectFolder = projectName,
                                                editCommand = editPrompt,
                                                useCloudAi = useCloudAi
                                            )
                                            lastAppliedEdits = result.edits
                                            if (result.applied) {
                                                val editedFile = result.edits.firstOrNull()?.fileName
                                                refreshWorkspace(editedFile)
                                                statusMessage = "Berhasil menerapkan ${result.edits.size} perubahan baris."
                                                isErrorStatus = false
                                            } else {
                                                statusMessage = "AI tidak mengembalikan blok [EDIT] yang valid. Coba perjelas nomor baris/file."
                                                isErrorStatus = true
                                            }
                                        } catch (t: Throwable) {
                                            statusMessage = t.localizedMessage ?: t.message ?: "Gagal mengedit game."
                                            isErrorStatus = true
                                        } finally {
                                            isBusy = false
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyberNeonMagenta,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("edit_game_by_line_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EditNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Edit Game (Berdasarkan Baris)",
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (isBusy) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = CyberNeonCyan
                                    )
                                    Text(
                                        text = statusMessage ?: "Memproses...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CyberNeonCyan
                                    )
                                }
                            } else if (!statusMessage.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isErrorStatus) {
                                        Color(0x33FF3B5C)
                                    } else {
                                        CyberNeonGreen.copy(alpha = 0.14f)
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (isErrorStatus) Color(0x99FF3B5C) else CyberNeonGreen.copy(alpha = 0.55f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("game_studio_status_banner")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = statusMessage.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isErrorStatus) Color(0xFFFF9DB0) else CyberNeonGreen
                                        )
                                        lastAppliedEdits.forEach { edit ->
                                            Text(
                                                text = "• [${edit.operation}] ${edit.fileName} baris ${edit.lineNumber}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                color = Color.White.copy(alpha = 0.85f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Code Viewer (dengan Nomor Baris) & Tombol Preview Game
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 760.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                        border = BorderStroke(1.dp, CyberBorderCyan)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Code,
                                    contentDescription = null,
                                    tint = CyberNeonCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Editor & Nomor Baris",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = CyberNeonCyan
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { showPreviewDialog = true },
                                    enabled = GameAgentHelper.readProjectFile(
                                        context,
                                        projectName,
                                        "index.html"
                                    ).isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyberNeonGreen,
                                        contentColor = CyberDarkBase
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("preview_game_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Preview Game", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }

                                OutlinedButton(
                                    onClick = {
                                        if (isBusy) return@OutlinedButton
                                        isBusy = true
                                        isErrorStatus = false
                                        statusMessage = "Mengompres proyek ke ZIP..."
                                        coroutineScope.launch {
                                            val zipResult = withContext(Dispatchers.IO) {
                                                GameProjectZipper.zipProject(context, projectName)
                                            }
                                            isBusy = false
                                            if (zipResult != null) {
                                                exportedZipFile = zipResult
                                                statusMessage = "Proyek diekspor ke ${zipResult.name}"
                                                isErrorStatus = false
                                            } else {
                                                statusMessage = "Gagal mengekspor ZIP: folder proyek kosong atau belum dibuat."
                                                isErrorStatus = true
                                            }
                                        }
                                    },
                                    enabled = !isBusy,
                                    border = BorderStroke(1.dp, CyberNeonCyan),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyberNeonCyan),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("export_zip_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Archive,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Ekspor ke ZIP", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(projectFiles) { fname ->
                                    FilterChip(
                                        selected = selectedFileName == fname,
                                        onClick = {
                                            selectedFileName = fname
                                            fileContent = GameAgentHelper.readProjectFile(
                                                context,
                                                projectName,
                                                fname
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = fname,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 12.sp
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CyberNeonCyan.copy(alpha = 0.22f),
                                            selectedLabelColor = CyberNeonCyan,
                                            labelColor = Color.White.copy(alpha = 0.85f)
                                        ),
                                        modifier = Modifier.testTag("file_tab_${fname.replace(".", "_")}")
                                    )
                                }
                            }

                            val numberedLines = remember(fileContent) {
                                if (fileContent.isBlank()) {
                                    emptyList()
                                } else {
                                    fileContent.replace("\r\n", "\n").split("\n")
                                }
                            }
                            val verticalCodeScroll = rememberScrollState()
                            val horizontalCodeScroll = rememberScrollState()

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF050811),
                                border = BorderStroke(1.dp, Color(0x3300F0FF)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 200.dp, max = 360.dp)
                                    .testTag("code_viewer_surface")
                            ) {
                                if (numberedLines.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Belum ada kode di $selectedFileName.\nKlik 'Buat Game Baru' atau 'Template Dasar'.",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = FontFamily.Monospace
                                            ),
                                            color = Color.White.copy(alpha = 0.6f)
                                        )
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(verticalCodeScroll)
                                            .horizontalScroll(horizontalCodeScroll)
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        val padWidth = numberedLines.size.toString().length.coerceAtLeast(3)
                                        numberedLines.forEachIndexed { idx, lineText ->
                                            val lineNum = (idx + 1).toString().padStart(padWidth, ' ')
                                            Row {
                                                Text(
                                                    text = "$lineNum | ",
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 12.sp
                                                    ),
                                                    color = CyberNeonCyan.copy(alpha = 0.78f)
                                                )
                                                Text(
                                                    text = lineText,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 12.sp
                                                    ),
                                                    color = Color(0xFFE6EDF3)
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
        }
    }

    if (showPreviewDialog) {
        GameWebViewPreviewDialog(
            projectFolder = projectName,
            onDismiss = { showPreviewDialog = false }
        )
    }

    val zipFileToDisplay = exportedZipFile
    if (zipFileToDisplay != null) {
        AlertDialog(
            onDismissRequest = { exportedZipFile = null },
            containerColor = Color(0xFF0D1426),
            titleContentColor = CyberNeonCyan,
            textContentColor = Color.White,
            title = {
                Text(
                    text = "Ekspor ZIP Berhasil",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "File proyek berhasil dikompres menjadi:",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Text(
                        text = zipFileToDisplay.name,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        ),
                        color = CyberNeonGreen
                    )
                    Text(
                        text = zipFileToDisplay.absolutePath,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        ),
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val shared = GameProjectZipper.shareZipFile(context, zipFileToDisplay)
                        if (!shared) {
                            statusMessage = "Tidak ada aplikasi penerima untuk membagikan file ZIP."
                            isErrorStatus = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberNeonCyan,
                        contentColor = CyberDarkBase
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("share_zip_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bagikan (Share)", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { exportedZipFile = null },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("close_export_dialog_button")
                ) {
                    Text("Tutup", color = CyberNeonMagenta)
                }
            },
            modifier = Modifier.testTag("export_zip_success_dialog")
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GameWebViewPreviewDialog(
    projectFolder: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val projectDir = remember(projectFolder) {
        GameAgentHelper.getProjectDir(context, projectFolder)
    }
    var reloadTrigger by remember { mutableIntStateOf(0) }
    val indexHtml = remember(projectFolder, reloadTrigger) {
        GameAgentHelper.readProjectFile(context, projectFolder, "index.html")
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .testTag("game_preview_dialog"),
            containerColor = CyberDarkBase,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Preview: ${GameAgentHelper.sanitizeProjectFolder(projectFolder)}",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = { reloadTrigger++ },
                            modifier = Modifier.testTag("preview_reload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Muat Ulang Game",
                                tint = CyberNeonCyan
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("preview_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Tutup Preview",
                                tint = CyberNeonMagenta
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFF070B14)
                    )
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (indexHtml.isBlank()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "File index.html kosong.",
                            color = Color.White.copy(alpha = 0.7f),
                            fontFamily = FontFamily.Monospace
                        )
                    }
                } else {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("game_webview"),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                settings.javaScriptEnabled = true
                                settings.allowFileAccess = true
                                settings.domStorageEnabled = true
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                webViewClient = WebViewClient()
                                webChromeClient = WebChromeClient()
                                webViewRef = this
                            }
                        },
                        update = { webView ->
                            val baseUrl = "file://${projectDir.absolutePath}/"
                            webView.loadDataWithBaseURL(
                                baseUrl,
                                indexHtml,
                                "text/html",
                                "UTF-8",
                                null
                            )
                        }
                    )
                }
            }
        }
    }
}
