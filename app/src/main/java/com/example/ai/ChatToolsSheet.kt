package com.example.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatToolsBottomSheet(
    detailState: ChatDetailState,
    isModelLoaded: Boolean,
    isEmbeddingLoaded: Boolean,
    onDismiss: () -> Unit,
    onOpenCamera: () -> Unit,
    onPickImage: () -> Unit,
    onPickFile: () -> Unit,
    onPasteClipboard: () -> Unit,
    onOpenTaskQueue: () -> Unit,
    onToggleWebSearch: () -> Unit,
    onToggleTurboMode: () -> Unit,
    onToggleCloudAi: () -> Unit,
    onToggleTts: () -> Unit,
    onToggleTranslator: () -> Unit,
    onSetRootAgentEnabled: (Boolean) -> Unit,
    onStopRootAgent: () -> Unit,
    onToggleRetrievalOnlyMode: () -> Unit,
    onSelectKitab: (String?) -> Unit,
    onOpenBlockWorld: () -> Unit = {},
    onOpenGodotBridge: () -> Unit = {},
    onOpenMinecraftBridge: () -> Unit = {},
    onOpenMinecraft090Bridge: () -> Unit = {},
    onOpenMinecraft120Bridge: () -> Unit = {},
    onOpenLinuxTerminal: () -> Unit = {},
    onOpenOfflineWeb: () -> Unit = {},
    onOpenZipFolderTools: () -> Unit = {}
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val taskQueue = detailState.session?.taskQueue ?: emptyList()
    val completedTasks = taskQueue.count { it.isCompleted }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0D1426),
        contentColor = Color.White,
        modifier = Modifier.testTag("unified_tools_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tools & Mode Chat",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Lampiran, clipboard, fitur AI, dan kontrol agent",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_tools_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup menu Tools",
                        tint = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            HorizontalDivider(color = CyberBorderCyan.copy(alpha = 0.35f))

            // Bagian 1: Lampiran, Clipboard & Antrean Tugas
            Text(
                text = "Lampiran & Input",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = CyberNeonCyan
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ToolActionTile(
                    icon = Icons.Default.CameraAlt,
                    label = "Kamera",
                    accent = CyberNeonCyan,
                    enabled = !detailState.isGenerating,
                    testTag = "attachment_option_camera",
                    onClick = {
                        onDismiss()
                        onOpenCamera()
                    }
                )
                ToolActionTile(
                    icon = Icons.Default.Photo,
                    label = "Foto",
                    accent = CyberNeonPurple,
                    enabled = !detailState.isGenerating,
                    testTag = "attachment_option_photo",
                    onClick = {
                        onDismiss()
                        onPickImage()
                    }
                )
                ToolActionTile(
                    icon = Icons.Default.Description,
                    label = "File/ZIP",
                    accent = CyberNeonGreen,
                    enabled = !detailState.isGenerating,
                    testTag = "attachment_option_file",
                    onClick = {
                        onDismiss()
                        onPickFile()
                    }
                )
                ToolActionTile(
                    icon = Icons.Default.ContentPaste,
                    label = "Clipboard",
                    accent = CyberNeonAmber,
                    enabled = !detailState.isGenerating,
                    testTag = "tool_paste_clipboard",
                    onClick = {
                        onDismiss()
                        onPasteClipboard()
                    }
                )
                ToolActionTile(
                    icon = Icons.Default.Assignment,
                    label = if (taskQueue.isNotEmpty()) "Tugas ($completedTasks/${taskQueue.size})" else "Tugas",
                    accent = if (detailState.isTaskRunning) CyberNeonMagenta else CyberNeonCyan,
                    enabled = true,
                    testTag = "open_tasks_bottom_button",
                    onClick = {
                        onDismiss()
                        onOpenTaskQueue()
                    }
                )
                ToolActionTile(
                    icon = Icons.Default.SportsEsports,
                    label = "Block World",
                    accent = CyberNeonGreen,
                    enabled = true,
                    testTag = "open_block_world_tool_button",
                    onClick = {
                        onDismiss()
                        onOpenBlockWorld()
                    }
                )
                ToolActionTile(
                    icon = Icons.Default.SportsEsports,
                    label = "Godot Bridge",
                    accent = CyberNeonCyan,
                    enabled = true,
                    testTag = "open_godot_bridge_tool_button",
                    onClick = {
                        onDismiss()
                        onOpenGodotBridge()
                    }
                )
                ToolActionTile(
                    icon = Icons.Default.SportsEsports,
                    label = "MCPE 0.6.1",
                    accent = CyberNeonGreen,
                    enabled = true,
                    testTag = "open_minecraft_bridge_tool_button",
                    onClick = {
                        onDismiss()
                        onOpenMinecraftBridge()
                    }
                )
                ToolActionTile(
                    icon = Icons.Default.SportsEsports,
                    label = "MCPE 0.9.0",
                    accent = CyberNeonCyan,
                    enabled = true,
                    testTag = "open_minecraft_090_bridge_tool_button",
                    onClick = {
                        onDismiss()
                        onOpenMinecraft090Bridge()
                    }
                )
                ToolActionTile(
                    icon = Icons.Default.SportsEsports,
                    label = "MCPE 1.2.0",
                    accent = CyberNeonPurple,
                    enabled = true,
                    testTag = "open_minecraft_120_bridge_tool_button",
                    onClick = {
                        onDismiss()
                        onOpenMinecraft120Bridge()
                    }
                )
                ToolActionTile(
                    icon = Icons.Default.Terminal,
                    label = "Linux",
                    accent = CyberNeonGreen,
                    enabled = true,
                    testTag = "open_linux_terminal_tool_button",
                    onClick = {
                        onDismiss()
                        onOpenLinuxTerminal()
                    }
                )
                ToolActionTile(
                    icon = Icons.Default.MenuBook,
                    label = "Web Offline",
                    accent = CyberNeonAmber,
                    enabled = true,
                    testTag = "open_offline_web_tool_button",
                    onClick = {
                        onDismiss()
                        onOpenOfflineWeb()
                    }
                )
                ToolActionTile(
                    icon = Icons.Default.Archive,
                    label = "ZIP & Folder",
                    accent = CyberNeonPurple,
                    enabled = true,
                    testTag = "open_zip_folder_tools_button",
                    onClick = {
                        onDismiss()
                        onOpenZipFolderTools()
                    }
                )
            }

            // Bagian 2: Mode & Fitur Cepat (Cari, Turbo, Cloud, Suara, Terjemah)
            Text(
                text = "Mode & Fitur AI",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = CyberNeonCyan
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ToolToggleCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Language,
                        title = LanguageManager.getString(context, "chip_search"),
                        subtitle = if (detailState.isWebSearchEnabled) "Aktif" else "Nonaktif",
                        selected = detailState.isWebSearchEnabled,
                        accent = CyberNeonCyan,
                        testTag = "toggle_web_search_chip",
                        onClick = onToggleWebSearch
                    )
                    ToolToggleCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Cloud,
                        title = LanguageManager.getString(context, "chip_cloud"),
                        subtitle = if (detailState.isCloudAiEnabled) "OpenRouter" else "Lokal",
                        selected = detailState.isCloudAiEnabled,
                        accent = CyberNeonMagenta,
                        testTag = "toggle_cloud_ai_chip",
                        onClick = onToggleCloudAi
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ToolToggleCard(
                        modifier = Modifier.weight(1f),
                        icon = if (detailState.isTtsEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                        title = if (detailState.isTtsEnabled) {
                            LanguageManager.getString(context, "chip_tts_on")
                        } else {
                            LanguageManager.getString(context, "chip_tts_off")
                        },
                        subtitle = if (detailState.isTtsEnabled) "Suara Aktif" else "Bisu",
                        selected = detailState.isTtsEnabled,
                        accent = CyberNeonGreen,
                        testTag = "toggle_tts_chip",
                        onClick = onToggleTts
                    )
                    ToolToggleCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Translate,
                        title = LanguageManager.getString(context, "chip_translate"),
                        subtitle = if (detailState.isTranslatorEnabled) "Aktif" else "Nonaktif",
                        selected = detailState.isTranslatorEnabled,
                        accent = CyberNeonCyan,
                        testTag = "toggle_translator_chip",
                        onClick = onToggleTranslator
                    )
                }

                ToolToggleCard(
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Default.Bolt,
                    title = LanguageManager.getString(context, "chip_turbo"),
                    subtitle = if (!detailState.isRootAvailable) {
                        "Butuh akses root (su)"
                    } else if (detailState.isTurboModeEnabled) {
                        "CPU Performance + Drop Cache aktif"
                    } else {
                        "CPU Performance + Drop Cache (Root)"
                    },
                    selected = detailState.isTurboModeEnabled,
                    enabled = detailState.isRootAvailable,
                    accent = CyberNeonAmber,
                    testTag = "toggle_turbo_mode_chip",
                    onClick = onToggleTurboMode
                )
            }

            // Bagian 3: Root Agent Control
            Text(
                text = "Otomasi & Root Agent",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = CyberNeonCyan
            )
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("root_agent_control_card"),
                colors = CardDefaults.cardColors(
                    containerColor = if (detailState.rootAgentEnabled) Color(0x33FF0055) else CyberCardBg
                ),
                border = BorderStroke(
                    1.dp,
                    if (detailState.rootAgentEnabled) CyberNeonMagenta else CyberBorderCyan
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Switch(
                            checked = detailState.rootAgentEnabled,
                            onCheckedChange = onSetRootAgentEnabled,
                            enabled = detailState.isRootAvailable,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = CyberNeonMagenta,
                                checkedTrackColor = Color(0x66FF0055)
                            ),
                            modifier = Modifier.testTag("root_agent_switch")
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Root Agent",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (detailState.rootAgentEnabled) CyberNeonMagenta else Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (detailState.isRootAvailable) "ROOT OK" else "TIDAK ADA ROOT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (detailState.isRootAvailable) CyberNeonGreen else Color(0xFFFF5252),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = if (!detailState.isRootAvailable) {
                                    "Perangkat tidak memiliki akses root (su)"
                                } else if (detailState.isTaskRunning) {
                                    "Antrean tugas bertahap sedang berjalan..."
                                } else if (detailState.rootAgentEnabled) {
                                    "Kontrol layar & eksekusi tool aktif"
                                } else {
                                    "Jalankan agent & perintah shell otomatis"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }

                    if (detailState.rootAgentEnabled || detailState.isTaskRunning) {
                        Button(
                            onClick = {
                                onStopRootAgent()
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFF0055),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .padding(start = 8.dp)
                                .testTag("root_agent_stop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "STOP",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = "STOP", fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            // Bagian 4: Kitab & Pencarian Dokumen (jika tersedia)
            if (detailState.availableKitabs.isNotEmpty() || (isModelLoaded && isEmbeddingLoaded)) {
                Text(
                    text = "Pencarian Kitab / Dokumen",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = CyberNeonCyan
                )
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("kitab_filter_row"),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isModelLoaded && isEmbeddingLoaded) {
                        item(key = "__MODE_TOGGLE__") {
                            FilterChip(
                                selected = detailState.isRetrievalOnlyMode,
                                onClick = onToggleRetrievalOnlyMode,
                                label = {
                                    Text(
                                        if (detailState.isRetrievalOnlyMode) {
                                            LanguageManager.getString(context, "mode_search_kitab")
                                        } else {
                                            LanguageManager.getString(context, "mode_chat_ai")
                                        }
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0x3300F0FF),
                                    selectedLabelColor = CyberNeonCyan,
                                    containerColor = CyberCardBg,
                                    labelColor = Color.White.copy(alpha = 0.7f)
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = detailState.isRetrievalOnlyMode,
                                    borderColor = if (detailState.isRetrievalOnlyMode) CyberNeonCyan else Color(0x3300F0FF)
                                ),
                                modifier = Modifier.testTag("toggle_retrieval_mode_chip")
                            )
                        }
                    }
                    if (detailState.availableKitabs.isNotEmpty()) {
                        item(key = "__ALL_KITABS__") {
                            val isAllSelected = detailState.selectedKitab == null
                            FilterChip(
                                selected = isAllSelected,
                                onClick = { onSelectKitab(null) },
                                label = { Text(LanguageManager.getString(context, "all")) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0x3300F0FF),
                                    selectedLabelColor = CyberNeonCyan,
                                    containerColor = CyberCardBg,
                                    labelColor = Color.White.copy(alpha = 0.7f)
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isAllSelected,
                                    borderColor = if (isAllSelected) CyberNeonCyan else Color(0x3300F0FF)
                                ),
                                modifier = Modifier.testTag("filter_chip_all")
                            )
                        }
                        items(
                            items = detailState.availableKitabs,
                            key = { it }
                        ) { kitabName ->
                            val isSelected = detailState.selectedKitab == kitabName
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectKitab(kitabName) },
                                label = { Text(kitabName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0x3300F0FF),
                                    selectedLabelColor = CyberNeonCyan,
                                    containerColor = CyberCardBg,
                                    labelColor = Color.White.copy(alpha = 0.7f)
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = if (isSelected) CyberNeonCyan else Color(0x3300F0FF)
                                ),
                                modifier = Modifier.testTag("filter_chip_$kitabName")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CyberCardBg,
        border = BorderStroke(1.dp, if (enabled) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.15f)),
        modifier = Modifier
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (enabled) 0.18f else 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (enabled) accent else Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) Color.White else Color.White.copy(alpha = 0.4f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ToolToggleCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    enabled: Boolean = true,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else CyberCardBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accent else accent.copy(alpha = 0.28f)
        ),
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (selected) 0.28f else 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (!enabled) Color.White.copy(alpha = 0.3f) else if (selected) accent else Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size(17.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (!enabled) Color.White.copy(alpha = 0.4f) else if (selected) accent else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = Color.White.copy(alpha = if (enabled) 0.65f else 0.35f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ActiveModeBadge(
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
