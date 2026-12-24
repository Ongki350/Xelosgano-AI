package com.example.ai.ui

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.CyberBorderCyan
import com.example.ai.CyberCardBg
import com.example.ai.CyberDarkBase
import com.example.ai.CyberNeonAmber
import com.example.ai.CyberNeonCyan
import com.example.ai.CyberNeonGreen
import com.example.ai.ZipFolderHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ZipToolTab(val label: String) {
    CREATE_FOLDER("Buat Folder"),
    CREATE_ZIP("Buat ZIP"),
    EXTRACT_ZIP("Ekstrak ZIP"),
    LIST_ZIP("Lihat ZIP")
}

private enum class BrowseTarget {
    FOLDER_PATH,
    ZIP_SOURCE_FILE,
    ZIP_SOURCE_FOLDER,
    EXTRACT_ZIP_FILE,
    EXTRACT_DEST_FOLDER,
    LIST_ZIP_FILE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZipFolderScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appFilesDir = remember(context) { context.filesDir.absolutePath }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var isBusy by remember { mutableStateOf(false) }

    // Input fields pre-populated with safe app-internal storage path (no permission required)
    var folderPathInput by rememberSaveable { mutableStateOf("$appFilesDir/folder_baru") }
    var zipSourceInput by rememberSaveable { mutableStateOf("$appFilesDir/folder_baru") }
    var zipOutputInput by rememberSaveable { mutableStateOf("$appFilesDir/arsip.zip") }
    var extractZipInput by rememberSaveable { mutableStateOf("$appFilesDir/arsip.zip") }
    var extractDestInput by rememberSaveable { mutableStateOf("$appFilesDir/hasil_ekstrak") }
    var listZipInput by rememberSaveable { mutableStateOf("$appFilesDir/arsip.zip") }

    var zipEntries by remember { mutableStateOf<List<String>>(emptyList()) }
    var lastStatusSuccess by remember { mutableStateOf<Boolean?>(null) }
    var lastStatusMessage by remember { mutableStateOf<String?>(null) }
    val logs = remember { mutableStateListOf<String>() }

    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var activeBrowseTarget by remember { mutableStateOf<BrowseTarget?>(null) }

    BackHandler(enabled = showDeleteConfirmDialog) {
        showDeleteConfirmDialog = false
    }

    fun appendLog(success: Boolean, message: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val prefix = if (success) "[OK]" else "[GAGAL]"
        lastStatusSuccess = success
        lastStatusMessage = message
        logs.add(0, "$time $prefix $message")
        if (logs.size > 40) {
            logs.removeAt(logs.lastIndex)
        }
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val target = activeBrowseTarget
        activeBrowseTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult

        scope.launch {
            isBusy = true
            val copiedPath = withContext(Dispatchers.IO) {
                copyUriToAppCache(context, uri)
            }
            isBusy = false
            if (copiedPath != null) {
                when (target) {
                    BrowseTarget.ZIP_SOURCE_FILE -> zipSourceInput = copiedPath
                    BrowseTarget.EXTRACT_ZIP_FILE -> extractZipInput = copiedPath
                    BrowseTarget.LIST_ZIP_FILE -> listZipInput = copiedPath
                    else -> Unit
                }
                appendLog(true, "File dipilih: $copiedPath")
            } else {
                appendLog(false, "Gagal membaca file yang dipilih.")
            }
        }
    }

    val openFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        val target = activeBrowseTarget
        activeBrowseTarget = null
        if (treeUri == null || target == null) return@rememberLauncherForActivityResult

        val resolvedPath = resolveTreeUriToPath(treeUri)
        if (resolvedPath != null) {
            when (target) {
                BrowseTarget.FOLDER_PATH -> folderPathInput = resolvedPath
                BrowseTarget.ZIP_SOURCE_FOLDER -> zipSourceInput = resolvedPath
                BrowseTarget.EXTRACT_DEST_FOLDER -> extractDestInput = resolvedPath
                else -> Unit
            }
            appendLog(true, "Folder dipilih: $resolvedPath")
        } else {
            appendLog(
                false,
                "Path folder SAF tidak bisa dipetakan langsung. Gunakan path App Storage ($appFilesDir)."
            )
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = CyberDarkBase,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "ZIP & Folder Tools",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "100% Kotlin Murni • Tanpa Root & Native .so",
                            style = MaterialTheme.typography.bodySmall,
                            color = CyberNeonCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("zip_tools_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali",
                            tint = Color.White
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                PrimaryScrollableTabRow(
                    selectedTabIndex = selectedTabIndex,
                    containerColor = Color(0xFF0B1120),
                    contentColor = CyberNeonCyan,
                    edgePadding = 12.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ZipToolTab.entries.forEachIndexed { index, tab ->
                        Tab(
                            selected = selectedTabIndex == index,
                            onClick = { selectedTabIndex = index },
                            text = {
                                Text(
                                    text = tab.label,
                                    fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selectedTabIndex == index) CyberNeonCyan else Color.White.copy(alpha = 0.72f)
                                )
                            },
                            modifier = Modifier.testTag("zip_tab_${tab.name.lowercase()}")
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Storage note & quick-fill paths
                    item(key = "storage_info") {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                            border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Lokasi Penyimpanan Aman",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = CyberNeonAmber
                                )
                                Text(
                                    text = "Gunakan folder internal aplikasi (langsung aktif tanpa izin tambahan). Tombol Browse menyalin file pilihan ke penyimpanan aplikasi.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.75f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AssistChip(
                                        onClick = {
                                            when (ZipToolTab.entries[selectedTabIndex]) {
                                                ZipToolTab.CREATE_FOLDER -> folderPathInput = "$appFilesDir/folder_baru"
                                                ZipToolTab.CREATE_ZIP -> {
                                                    zipSourceInput = "$appFilesDir/folder_baru"
                                                    zipOutputInput = "$appFilesDir/arsip.zip"
                                                }
                                                ZipToolTab.EXTRACT_ZIP -> {
                                                    extractZipInput = "$appFilesDir/arsip.zip"
                                                    extractDestInput = "$appFilesDir/hasil_ekstrak"
                                                }
                                                ZipToolTab.LIST_ZIP -> listZipInput = "$appFilesDir/arsip.zip"
                                            }
                                            appendLog(true, "Path diisi ke App Storage.")
                                        },
                                        label = { Text("Pakai App Storage") },
                                        colors = AssistChipDefaults.assistChipColors(labelColor = CyberNeonCyan),
                                        border = BorderStroke(1.dp, CyberNeonCyan.copy(alpha = 0.55f))
                                    )
                                    AssistChip(
                                        onClick = {
                                            when (ZipToolTab.entries[selectedTabIndex]) {
                                                ZipToolTab.CREATE_FOLDER -> folderPathInput = "/sdcard/Download/folder_baru"
                                                ZipToolTab.CREATE_ZIP -> {
                                                    zipSourceInput = "/sdcard/Download/folder_baru"
                                                    zipOutputInput = "/sdcard/Download/arsip.zip"
                                                }
                                                ZipToolTab.EXTRACT_ZIP -> {
                                                    extractZipInput = "/sdcard/Download/arsip.zip"
                                                    extractDestInput = "/sdcard/Download/hasil_ekstrak"
                                                }
                                                ZipToolTab.LIST_ZIP -> listZipInput = "/sdcard/Download/arsip.zip"
                                            }
                                            appendLog(true, "Path diisi ke /sdcard/Download (butuh izin di Android 11+).")
                                        },
                                        label = { Text("Template /sdcard") },
                                        colors = AssistChipDefaults.assistChipColors(labelColor = CyberNeonAmber),
                                        border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.45f))
                                    )
                                }
                            }
                        }
                    }

                    // Active Tab Card
                    item(key = "active_tab") {
                        when (ZipToolTab.entries[selectedTabIndex]) {
                            ZipToolTab.CREATE_FOLDER -> {
                                CreateFolderCard(
                                    folderPath = folderPathInput,
                                    onFolderPathChange = { folderPathInput = it },
                                    isBusy = isBusy,
                                    onBrowseFolder = {
                                        activeBrowseTarget = BrowseTarget.FOLDER_PATH
                                        openFolderLauncher.launch(null)
                                    },
                                    onCreate = {
                                        val path = folderPathInput.trim()
                                        if (path.isEmpty()) {
                                            appendLog(false, "Path folder tidak boleh kosong.")
                                            return@CreateFolderCard
                                        }
                                        scope.launch {
                                            isBusy = true
                                            val ok = withContext(Dispatchers.IO) {
                                                ZipFolderHelper.createFolder(path)
                                            }
                                            isBusy = false
                                            if (ok) {
                                                appendLog(true, "Folder berhasil dibuat: $path")
                                            } else {
                                                appendLog(false, "Gagal membuat folder: $path")
                                            }
                                        }
                                    },
                                    onRequestDelete = {
                                        if (folderPathInput.trim().isEmpty()) {
                                            appendLog(false, "Path yang akan dihapus tidak boleh kosong.")
                                        } else {
                                            showDeleteConfirmDialog = true
                                        }
                                    }
                                )
                            }

                            ZipToolTab.CREATE_ZIP -> {
                                CreateZipCard(
                                    sourcePath = zipSourceInput,
                                    onSourcePathChange = { zipSourceInput = it },
                                    zipPath = zipOutputInput,
                                    onZipPathChange = { zipOutputInput = it },
                                    isBusy = isBusy,
                                    onBrowseSourceFile = {
                                        activeBrowseTarget = BrowseTarget.ZIP_SOURCE_FILE
                                        openFileLauncher.launch(arrayOf("*/*"))
                                    },
                                    onBrowseSourceFolder = {
                                        activeBrowseTarget = BrowseTarget.ZIP_SOURCE_FOLDER
                                        openFolderLauncher.launch(null)
                                    },
                                    onCreateZip = {
                                        val src = zipSourceInput.trim()
                                        val dst = zipOutputInput.trim()
                                        if (src.isEmpty() || dst.isEmpty()) {
                                            appendLog(false, "Path sumber dan path ZIP wajib diisi.")
                                            return@CreateZipCard
                                        }
                                        scope.launch {
                                            isBusy = true
                                            val ok = withContext(Dispatchers.IO) {
                                                ZipFolderHelper.createZip(src, dst)
                                            }
                                            isBusy = false
                                            if (ok) {
                                                val sizeText = withContext(Dispatchers.IO) {
                                                    val f = File(dst)
                                                    if (f.exists()) ZipFolderHelper.formatSize(f.length()) else ""
                                                }
                                                appendLog(
                                                    true,
                                                    "ZIP berhasil dibuat: $dst" + if (sizeText.isNotEmpty()) " ($sizeText)" else ""
                                                )
                                            } else {
                                                appendLog(false, "Gagal membuat ZIP dari '$src' ke '$dst'.")
                                            }
                                        }
                                    }
                                )
                            }

                            ZipToolTab.EXTRACT_ZIP -> {
                                ExtractZipCard(
                                    zipPath = extractZipInput,
                                    onZipPathChange = { extractZipInput = it },
                                    destFolder = extractDestInput,
                                    onDestFolderChange = { extractDestInput = it },
                                    isBusy = isBusy,
                                    onBrowseZip = {
                                        activeBrowseTarget = BrowseTarget.EXTRACT_ZIP_FILE
                                        openFileLauncher.launch(arrayOf("application/zip", "*/*"))
                                    },
                                    onBrowseDest = {
                                        activeBrowseTarget = BrowseTarget.EXTRACT_DEST_FOLDER
                                        openFolderLauncher.launch(null)
                                    },
                                    onExtract = {
                                        val src = extractZipInput.trim()
                                        val dst = extractDestInput.trim()
                                        if (src.isEmpty() || dst.isEmpty()) {
                                            appendLog(false, "Path ZIP dan folder tujuan wajib diisi.")
                                            return@ExtractZipCard
                                        }
                                        scope.launch {
                                            isBusy = true
                                            val ok = withContext(Dispatchers.IO) {
                                                ZipFolderHelper.extractZip(src, dst)
                                            }
                                            isBusy = false
                                            if (ok) {
                                                appendLog(true, "Berhasil mengekstrak '$src' ke '$dst'.")
                                            } else {
                                                appendLog(false, "Gagal mengekstrak ZIP '$src'. Pastikan file valid & izin tersedia.")
                                            }
                                        }
                                    }
                                )
                            }

                            ZipToolTab.LIST_ZIP -> {
                                ListZipCard(
                                    zipPath = listZipInput,
                                    onZipPathChange = { listZipInput = it },
                                    isBusy = isBusy,
                                    onBrowseZip = {
                                        activeBrowseTarget = BrowseTarget.LIST_ZIP_FILE
                                        openFileLauncher.launch(arrayOf("application/zip", "*/*"))
                                    },
                                    onListContents = {
                                        val src = listZipInput.trim()
                                        if (src.isEmpty()) {
                                            appendLog(false, "Path file ZIP tidak boleh kosong.")
                                            return@ListZipCard
                                        }
                                        scope.launch {
                                            isBusy = true
                                            val entries = withContext(Dispatchers.IO) {
                                                ZipFolderHelper.listZipContents(src)
                                            }
                                            isBusy = false
                                            zipEntries = entries
                                            if (entries.isNotEmpty()) {
                                                appendLog(true, "Ditemukan ${entries.size} item di dalam ZIP.")
                                            } else {
                                                appendLog(false, "ZIP kosong, tidak ditemukan, atau tidak valid: $src")
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Status Banner
                    if (lastStatusMessage != null && lastStatusSuccess != null) {
                        item(key = "status_banner") {
                            val ok = lastStatusSuccess == true
                            val accent = if (ok) CyberNeonGreen else MaterialTheme.colorScheme.error
                            Surface(
                                color = accent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("zip_tools_status_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                        contentDescription = if (ok) "Sukses" else "Gagal",
                                        tint = accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = lastStatusMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // ZIP Contents List (when on List tab and entries exist)
                    if (ZipToolTab.entries[selectedTabIndex] == ZipToolTab.LIST_ZIP && zipEntries.isNotEmpty()) {
                        item(key = "zip_entries_header") {
                            Text(
                                text = "Isi Arsip (${zipEntries.size} item)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = CyberNeonCyan
                            )
                        }
                        items(zipEntries) { entry ->
                            Surface(
                                color = CyberCardBg,
                                border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.28f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = entry,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }

                    // Activity Log
                    if (logs.isNotEmpty()) {
                        item(key = "activity_log") {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF060A12)),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Log Aktivitas",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = CyberNeonCyan
                                        )
                                        TextButton(
                                            onClick = { logs.clear() },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Bersihkan", color = Color.White.copy(alpha = 0.7f))
                                        }
                                    }
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                                    logs.take(15).forEach { line ->
                                        Text(
                                            text = line,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = if (line.contains("[OK]")) {
                                                CyberNeonGreen.copy(alpha = 0.92f)
                                            } else {
                                                Color(0xFFFF8A80)
                                            }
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

    if (showDeleteConfirmDialog) {
        val targetPath = folderPathInput.trim()
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = Color(0xFF0D1426),
            titleContentColor = Color.White,
            textContentColor = Color.White.copy(alpha = 0.85f),
            title = { Text("Hapus Path?", fontWeight = FontWeight.Bold) },
            text = {
                Text("File/folder ini akan dihapus permanen secara rekursif:\n$targetPath")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        scope.launch {
                            isBusy = true
                            val ok = withContext(Dispatchers.IO) {
                                ZipFolderHelper.deletePath(targetPath)
                            }
                            isBusy = false
                            if (ok) {
                                appendLog(true, "Berhasil menghapus: $targetPath")
                            } else {
                                appendLog(false, "Gagal menghapus atau path tidak ditemukan: $targetPath")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("zip_confirm_delete_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("Batal", color = CyberNeonCyan)
                }
            }
        )
    }
}

@Composable
private fun CreateFolderCard(
    folderPath: String,
    onFolderPathChange: (String) -> Unit,
    isBusy: Boolean,
    onBrowseFolder: () -> Unit,
    onCreate: () -> Unit,
    onRequestDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
        border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionTitle(icon = Icons.Default.CreateNewFolder, title = "Buat atau Hapus Folder", tint = CyberNeonCyan)
            OutlinedTextField(
                value = folderPath,
                onValueChange = onFolderPathChange,
                label = { Text("Path Folder") },
                placeholder = { Text("/data/user/0/.../folder_baru") },
                singleLine = true,
                colors = zipFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("zip_folder_path_input")
            )
            OutlinedButton(
                onClick = onBrowseFolder,
                enabled = !isBusy,
                border = BorderStroke(1.dp, CyberNeonCyan.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("zip_folder_browse_button")
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, tint = CyberNeonCyan, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Browse Folder", color = CyberNeonCyan)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onCreate,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = CyberNeonCyan, contentColor = Color(0xFF070B14)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("zip_create_folder_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = Color(0xFF070B14), modifier = Modifier.size(18.dp))
                    } else {
                        Text("Buat", fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onRequestDelete,
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("zip_delete_path_button")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Hapus path", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Hapus")
                }
            }
        }
    }
}

@Composable
private fun CreateZipCard(
    sourcePath: String,
    onSourcePathChange: (String) -> Unit,
    zipPath: String,
    onZipPathChange: (String) -> Unit,
    isBusy: Boolean,
    onBrowseSourceFile: () -> Unit,
    onBrowseSourceFolder: () -> Unit,
    onCreateZip: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
        border = BorderStroke(1.dp, CyberNeonGreen.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionTitle(icon = Icons.Default.Archive, title = "Kompres File / Folder jadi ZIP", tint = CyberNeonGreen)
            OutlinedTextField(
                value = sourcePath,
                onValueChange = onSourcePathChange,
                label = { Text("Source Path (File atau Folder)") },
                singleLine = true,
                colors = zipFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("zip_source_path_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onBrowseSourceFile,
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, CyberNeonGreen.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("zip_browse_source_file_button")
                ) {
                    Text("Browse File", color = CyberNeonGreen)
                }
                OutlinedButton(
                    onClick = onBrowseSourceFolder,
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, CyberNeonGreen.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("zip_browse_source_folder_button")
                ) {
                    Text("Browse Folder", color = CyberNeonGreen)
                }
            }
            OutlinedTextField(
                value = zipPath,
                onValueChange = onZipPathChange,
                label = { Text("Output ZIP Path") },
                singleLine = true,
                colors = zipFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("zip_output_path_input")
            )
            Button(
                onClick = onCreateZip,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = CyberNeonGreen, contentColor = Color(0xFF070B14)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("zip_create_archive_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = Color(0xFF070B14), modifier = Modifier.size(18.dp))
                } else {
                    Text("Buat ZIP", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ExtractZipCard(
    zipPath: String,
    onZipPathChange: (String) -> Unit,
    destFolder: String,
    onDestFolderChange: (String) -> Unit,
    isBusy: Boolean,
    onBrowseZip: () -> Unit,
    onBrowseDest: () -> Unit,
    onExtract: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
        border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionTitle(icon = Icons.Default.Unarchive, title = "Ekstrak Arsip ZIP", tint = CyberNeonAmber)
            OutlinedTextField(
                value = zipPath,
                onValueChange = onZipPathChange,
                label = { Text("ZIP Path") },
                singleLine = true,
                colors = zipFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("zip_extract_source_input")
            )
            OutlinedButton(
                onClick = onBrowseZip,
                enabled = !isBusy,
                border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("zip_extract_browse_zip_button")
            ) {
                Text("Browse ZIP", color = CyberNeonAmber)
            }
            OutlinedTextField(
                value = destFolder,
                onValueChange = onDestFolderChange,
                label = { Text("Folder Tujuan") },
                singleLine = true,
                colors = zipFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("zip_extract_dest_input")
            )
            OutlinedButton(
                onClick = onBrowseDest,
                enabled = !isBusy,
                border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("zip_extract_browse_dest_button")
            ) {
                Text("Browse Folder Tujuan", color = CyberNeonAmber)
            }
            Button(
                onClick = onExtract,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = CyberNeonAmber, contentColor = Color(0xFF070B14)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("zip_extract_action_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = Color(0xFF070B14), modifier = Modifier.size(18.dp))
                } else {
                    Text("Ekstrak", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ListZipCard(
    zipPath: String,
    onZipPathChange: (String) -> Unit,
    isBusy: Boolean,
    onBrowseZip: () -> Unit,
    onListContents: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
        border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionTitle(icon = Icons.Default.ListAlt, title = "Lihat Isi File ZIP", tint = CyberNeonCyan)
            OutlinedTextField(
                value = zipPath,
                onValueChange = onZipPathChange,
                label = { Text("ZIP Path") },
                singleLine = true,
                colors = zipFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("zip_list_path_input")
            )
            OutlinedButton(
                onClick = onBrowseZip,
                enabled = !isBusy,
                border = BorderStroke(1.dp, CyberNeonCyan.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("zip_list_browse_button")
            ) {
                Text("Browse ZIP", color = CyberNeonCyan)
            }
            Button(
                onClick = onListContents,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = CyberNeonCyan, contentColor = Color(0xFF070B14)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("zip_list_action_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = Color(0xFF070B14), modifier = Modifier.size(18.dp))
                } else {
                    Text("Lihat Isi", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    tint: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}

@Composable
private fun zipFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = CyberNeonCyan,
    unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
    focusedLabelColor = CyberNeonCyan,
    unfocusedLabelColor = Color.White.copy(alpha = 0.65f),
    cursorColor = CyberNeonCyan
)

private fun copyUriToAppCache(context: Context, uri: Uri): String? {
    return runCatching {
        val displayName = queryDisplayName(context, uri)
            ?.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            ?.takeIf { it.isNotBlank() }
            ?: "file_${System.currentTimeMillis()}"
        val importDir = File(context.filesDir, "zip_tools_imports")
        if (!importDir.exists()) importDir.mkdirs()
        val destFile = File(importDir, displayName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
                output.flush()
            }
        } ?: return null
        destFile.absolutePath
    }.getOrNull()
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    }.getOrNull()
}

private fun resolveTreeUriToPath(treeUri: Uri): String? {
    return runCatching {
        val docId = DocumentsContract.getTreeDocumentId(treeUri) ?: return null
        val parts = docId.split(":")
        val volume = parts.firstOrNull()?.lowercase(Locale.ROOT)
        val relPath = parts.getOrNull(1).orEmpty()
        if (volume == "primary") {
            if (relPath.isEmpty()) "/sdcard" else "/sdcard/$relPath"
        } else {
            null
        }
    }.getOrNull()
}
