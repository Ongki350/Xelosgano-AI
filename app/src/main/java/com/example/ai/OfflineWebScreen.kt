package com.example.ai

import android.annotation.SuppressLint
import android.webkit.WebView
import android.widget.Toast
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

private val OFFLINE_WEB_CATEGORIES = listOf(
    "Ensiklopedia",
    "Sains",
    "Teknologi",
    "Sejarah",
    "Budaya",
    "Umum"
)

private val WIKI_SECTION_TEMPLATE = """
## Pendahuluan
Tuliskan definisi ringkas dan gambaran umum topik ini.

## Latar Belakang
Jelaskan sejarah, asal-usul, atau konteks penting mengenai topik ini.

## Fakta Penting
- Poin penting pertama
- Poin penting kedua
- Poin penting ketiga

## Kesimpulan
Rangkum hal utama yang perlu diketahui pembaca maupun AI.
""".trimIndent()

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OfflineWebScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        OfflineWebRepository.init(context)
    }

    val pages by OfflineWebRepository.pagesFlow.collectAsStateWithLifecycle()
    val isEnabled by OfflineWebRepository.enabledFlow.collectAsStateWithLifecycle()
    val activeMode by OfflineWebRepository.modeFlow.collectAsStateWithLifecycle()
    val headerLabel by OfflineWebRepository.headerLabelFlow.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var showSearchTestCard by remember { mutableStateOf(true) }
    var isTestingSearch by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<WebSearchResult?>(null) }
    var testError by remember { mutableStateOf<String?>(null) }

    var editingPage by remember { mutableStateOf<OfflineWebPage?>(null) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var previewPage by remember { mutableStateOf<OfflineWebPage?>(null) }
    var deleteCandidate by remember { mutableStateOf<OfflineWebPage?>(null) }
    var customHeaderInput by remember(headerLabel) { mutableStateOf(headerLabel) }

    BackHandler(enabled = previewPage != null || showEditorSheet || deleteCandidate != null) {
        when {
            previewPage != null -> previewPage = null
            showEditorSheet -> {
                showEditorSheet = false
                editingPage = null
            }
            deleteCandidate != null -> deleteCandidate = null
        }
    }

    val filteredPages = remember(pages, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            pages
        } else {
            pages.filter { page ->
                page.title.lowercase().contains(q) ||
                    page.summary.lowercase().contains(q) ||
                    page.content.lowercase().contains(q) ||
                    page.category.lowercase().contains(q) ||
                    page.displayUrl.lowercase().contains(q) ||
                    page.keywords.any { it.lowercase().contains(q) }
            }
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
                            text = "Web Offline (Wiki Lokal)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isEnabled) {
                                "${pages.size} halaman • ${activeMode.label}"
                            } else {
                                "${pages.size} halaman • Nonaktif"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isEnabled) CyberNeonAmber else Color.White.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("offline_web_back_button")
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
                        onClick = { showSearchTestCard = !showSearchTestCard },
                        modifier = Modifier.testTag("offline_web_toggle_test_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.TravelExplore,
                            contentDescription = "Tampilkan atau sembunyikan Tes Riset AI",
                            tint = if (showSearchTestCard) CyberNeonCyan else Color.White.copy(alpha = 0.7f)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xEE070B14),
                    titleContentColor = Color.White
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingPage = null
                    showEditorSheet = true
                },
                containerColor = CyberNeonAmber,
                contentColor = Color(0xFF070B14),
                icon = {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null
                    )
                },
                text = {
                    Text(
                        text = "Halaman Baru",
                        fontWeight = FontWeight.Bold
                    )
                },
                modifier = Modifier.testTag("offline_web_fab")
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Config Card
                item(key = "config_card") {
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Aktifkan Web Offline untuk AI",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "AI offline maupun online otomatis membaca halaman Wiki Lokal buatanmu saat pencarian web aktif.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.72f)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = isEnabled,
                                    onCheckedChange = { enabled ->
                                        OfflineWebRepository.setEnabled(context, enabled)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color(0xFF070B14),
                                        checkedTrackColor = CyberNeonAmber
                                    ),
                                    modifier = Modifier.testTag("offline_web_enable_switch")
                                )
                            }

                            HorizontalDivider(color = CyberBorderCyan.copy(alpha = 0.25f))

                            Text(
                                text = "Mode Pencarian",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyberNeonCyan,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OfflineWebMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = activeMode == mode,
                                        onClick = { OfflineWebRepository.setMode(context, mode) },
                                        label = { Text(mode.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CyberNeonCyan.copy(alpha = 0.22f),
                                            selectedLabelColor = CyberNeonCyan,
                                            labelColor = Color.White.copy(alpha = 0.8f)
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = activeMode == mode,
                                            selectedBorderColor = CyberNeonCyan,
                                            borderColor = Color.White.copy(alpha = 0.2f)
                                        ),
                                        modifier = Modifier.testTag("offline_web_mode_${mode.name.lowercase()}")
                                    )
                                }
                            }
                            Text(
                                text = activeMode.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f)
                            )

                            HorizontalDivider(color = CyberBorderCyan.copy(alpha = 0.25f))

                            Text(
                                text = "Label Header Konteks untuk AI",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyberNeonAmber,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                OfflineWebRepository.HEADER_PRESETS.forEach { preset ->
                                    val selected = headerLabel == preset
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            customHeaderInput = preset
                                            OfflineWebRepository.setHeaderLabel(context, preset)
                                        },
                                        label = { Text(preset) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CyberNeonAmber.copy(alpha = 0.22f),
                                            selectedLabelColor = CyberNeonAmber,
                                            labelColor = Color.White.copy(alpha = 0.8f)
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            selectedBorderColor = CyberNeonAmber,
                                            borderColor = Color.White.copy(alpha = 0.2f)
                                        )
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = customHeaderInput,
                                    onValueChange = { customHeaderInput = it },
                                    label = { Text("Label Kustom") },
                                    singleLine = true,
                                    colors = offlineTextFieldColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("offline_web_header_input")
                                )
                                OutlinedButton(
                                    onClick = {
                                        OfflineWebRepository.setHeaderLabel(context, customHeaderInput)
                                        Toast.makeText(
                                            context,
                                            "Label header disimpan",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.7f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyberNeonAmber),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("offline_web_save_header_button")
                                ) {
                                    Text("Pakai")
                                }
                            }
                            Text(
                                text = "Catatan: Label & URL ini hanya dikirim ke indeks pencarian lokal untuk riset AI pribadi di perangkat ini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.55f)
                            )
                        }
                    }
                }

                // Live Search & Test AI Research Card
                item(key = "search_test_card") {
                    AnimatedVisibility(visible = showSearchTestCard) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                            border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.TravelExplore,
                                        contentDescription = null,
                                        tint = CyberNeonAmber,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Cari & Tes Riset AI",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }

                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Ketik kata kunci untuk filter atau tes AI...") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = null,
                                            tint = CyberNeonCyan
                                        )
                                    },
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(
                                                onClick = {
                                                    searchQuery = ""
                                                    testResult = null
                                                    testError = null
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Hapus kata kunci",
                                                    tint = Color.White.copy(alpha = 0.7f)
                                                )
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    colors = offlineTextFieldColors(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("offline_web_search_input")
                                )

                                Button(
                                    onClick = {
                                        val q = searchQuery.trim()
                                        if (q.isEmpty()) {
                                            Toast.makeText(
                                                context,
                                                "Masukkan kata kunci pencarian dulu",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            return@Button
                                        }
                                        scope.launch {
                                            isTestingSearch = true
                                            testError = null
                                            try {
                                                testResult = WebSearchRepository.search(q, maxResults = 4)
                                            } catch (e: Exception) {
                                                testError = e.message ?: "Gagal menjalankan pencarian."
                                                testResult = null
                                            } finally {
                                                isTestingSearch = false
                                            }
                                        }
                                    },
                                    enabled = !isTestingSearch,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyberNeonCyan,
                                        contentColor = Color(0xFF070B14)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("offline_web_test_search_button")
                                ) {
                                    if (isTestingSearch) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = Color(0xFF070B14),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Menguji Pencarian...", fontWeight = FontWeight.Bold)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Tes Riset AI", fontWeight = FontWeight.Bold)
                                    }
                                }

                                testError?.let { err ->
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                testResult?.let { result ->
                                    Surface(
                                        color = Color(0xFF060A12),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Konteks yang Diterima AI",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = CyberNeonGreen,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (result.contextText.isBlank()) {
                                                Text(
                                                    text = "Tidak ada hasil yang cocok.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color.White.copy(alpha = 0.65f)
                                                )
                                            } else {
                                                Text(
                                                    text = result.contextText,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = FontFamily.Monospace
                                                    ),
                                                    color = Color.White.copy(alpha = 0.9f)
                                                )
                                            }
                                            if (result.sources.isNotEmpty()) {
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    result.sources.forEach { src ->
                                                        Surface(
                                                            color = CyberNeonCyan.copy(alpha = 0.14f),
                                                            shape = RoundedCornerShape(8.dp),
                                                            border = BorderStroke(
                                                                1.dp,
                                                                CyberNeonCyan.copy(alpha = 0.45f)
                                                            )
                                                        ) {
                                                            Text(
                                                                text = "${src.title} • ${src.url}",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = CyberNeonCyan,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.padding(
                                                                    horizontal = 8.dp,
                                                                    vertical = 4.dp
                                                                )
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

                // Section header
                item(key = "pages_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Daftar Halaman (${filteredPages.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = CyberNeonCyan
                        )
                        if (searchQuery.isNotBlank() && pages.size != filteredPages.size) {
                            Text(
                                text = "dari ${pages.size} total",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.6f)
                            )
                        }
                    }
                }

                // Empty State
                if (filteredPages.isEmpty()) {
                    item(key = "empty_state") {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MenuBook,
                                    contentDescription = null,
                                    tint = CyberNeonAmber,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = if (pages.isEmpty()) {
                                        "Belum ada halaman Wiki Lokal"
                                    } else {
                                        "Tidak ada halaman yang cocok"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = if (pages.isEmpty()) {
                                        "Buat artikel bergaya Wikipedia berisi pengetahuan kustom agar AI offline maupun online dapat mencarinya."
                                    } else {
                                        "Coba ubah kata kunci pencarianmu atau buat halaman baru."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.7f)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(
                                    onClick = {
                                        editingPage = null
                                        showEditorSheet = true
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyberNeonAmber,
                                        contentColor = Color(0xFF070B14)
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("offline_web_empty_create_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Buat Halaman Pertama", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    items(filteredPages, key = { it.id }) { page ->
                        OfflineWebPageCard(
                            page = page,
                            onPreview = { previewPage = page },
                            onEdit = {
                                editingPage = page
                                showEditorSheet = true
                            },
                            onDelete = { deleteCandidate = page }
                        )
                    }
                }
            }
        }
    }

    if (showEditorSheet) {
        OfflineWebEditorSheet(
            initialPage = editingPage,
            onDismiss = {
                showEditorSheet = false
                editingPage = null
            },
            onSave = { title, url, category, summary, content, keywords ->
                val saved = OfflineWebRepository.savePage(
                    context = context,
                    id = editingPage?.id,
                    title = title,
                    displayUrl = url,
                    category = category,
                    summary = summary,
                    content = content,
                    keywords = keywords
                )
                showEditorSheet = false
                editingPage = null
                Toast.makeText(
                    context,
                    "Halaman \"${saved.title}\" disimpan",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    previewPage?.let { page ->
        OfflineWebPreviewDialog(
            page = page,
            onDismiss = { previewPage = null },
            onEdit = {
                previewPage = null
                editingPage = page
                showEditorSheet = true
            }
        )
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            containerColor = Color(0xFF0D1426),
            titleContentColor = Color.White,
            textContentColor = Color.White.copy(alpha = 0.85f),
            title = { Text("Hapus halaman?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Halaman \"${target.title}\" akan dihapus permanen dari Wiki Lokal.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        OfflineWebRepository.deletePage(context, target.id)
                        deleteCandidate = null
                        Toast.makeText(context, "Halaman dihapus", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("offline_web_confirm_delete_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text("Batal", color = CyberNeonCyan)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfflineWebPageCard(
    page: OfflineWebPage,
    onPreview: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
        border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offline_web_page_card_${page.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = CyberNeonGreen.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = page.displayUrl,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = CyberNeonGreen.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = CyberNeonAmber.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = page.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberNeonAmber,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            val snippet = page.summary.ifBlank { page.content }.replace(Regex("\\s+"), " ").trim()
            if (snippet.isNotEmpty()) {
                Text(
                    text = snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (page.keywords.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    page.keywords.take(6).forEach { kw ->
                        Surface(
                            color = CyberNeonPurple.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "#$kw",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onPreview,
                    colors = ButtonDefaults.textButtonColors(contentColor = CyberNeonCyan),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("offline_web_preview_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Preview,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview Web")
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("offline_web_edit_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit halaman ${page.title}",
                        tint = CyberNeonAmber
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("offline_web_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Hapus halaman ${page.title}",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun OfflineWebEditorSheet(
    initialPage: OfflineWebPage?,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        displayUrl: String,
        category: String,
        summary: String,
        content: String,
        keywords: List<String>
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(initialPage) { mutableStateOf(initialPage?.title.orEmpty()) }
    var displayUrl by remember(initialPage) { mutableStateOf(initialPage?.displayUrl.orEmpty()) }
    var urlTouched by remember(initialPage) { mutableStateOf(initialPage != null) }
    var category by remember(initialPage) { mutableStateOf(initialPage?.category ?: OFFLINE_WEB_CATEGORIES.first()) }
    var summary by remember(initialPage) { mutableStateOf(initialPage?.summary.orEmpty()) }
    var content by remember(initialPage) { mutableStateOf(initialPage?.content.orEmpty()) }
    var keywordsText by remember(initialPage) {
        mutableStateOf(initialPage?.keywords?.joinToString(", ").orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0D1426),
        contentColor = Color.White,
        modifier = Modifier.testTag("offline_web_editor_sheet")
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (initialPage == null) "Halaman Wiki Baru" else "Edit Halaman Wiki",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup editor",
                        tint = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            HorizontalDivider(color = CyberBorderCyan.copy(alpha = 0.3f))

            OutlinedTextField(
                value = title,
                onValueChange = { newTitle ->
                    title = newTitle
                    validationError = null
                    if (!urlTouched) {
                        displayUrl = if (newTitle.isBlank()) "" else OfflineWebRepository.buildDefaultUrl(newTitle)
                    }
                },
                label = { Text("Judul Artikel *") },
                placeholder = { Text("Misal: Sejarah Kerajaan Nusantara") },
                singleLine = true,
                isError = validationError != null,
                colors = offlineTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("offline_web_editor_title")
            )
            validationError?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            OutlinedTextField(
                value = displayUrl,
                onValueChange = {
                    displayUrl = it
                    urlTouched = true
                },
                label = { Text("URL Tampilan (Opsional)") },
                placeholder = { Text("https://id.wikipedia.org/wiki/Judul_Artikel") },
                singleLine = true,
                colors = offlineTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("offline_web_editor_url")
            )

            Text(
                text = "Kategori",
                style = MaterialTheme.typography.labelMedium,
                color = CyberNeonCyan,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OFFLINE_WEB_CATEGORIES.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberNeonAmber.copy(alpha = 0.22f),
                            selectedLabelColor = CyberNeonAmber,
                            labelColor = Color.White.copy(alpha = 0.8f)
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = category == cat,
                            selectedBorderColor = CyberNeonAmber,
                            borderColor = Color.White.copy(alpha = 0.2f)
                        )
                    )
                }
            }

            OutlinedTextField(
                value = summary,
                onValueChange = { summary = it },
                label = { Text("Ringkasan Singkat") },
                placeholder = { Text("Paragraf pembuka yang paling penting untuk dikutip AI...") },
                minLines = 2,
                maxLines = 4,
                colors = offlineTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("offline_web_editor_summary")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Isi Artikel (dukung ## Subjudul & - poin)",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberNeonCyan,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                AssistChip(
                    onClick = {
                        content = if (content.isBlank()) {
                            WIKI_SECTION_TEMPLATE
                        } else {
                            "${content.trimEnd()}\n\n$WIKI_SECTION_TEMPLATE"
                        }
                    },
                    label = { Text("Template Wikipedia") },
                    colors = AssistChipDefaults.assistChipColors(
                        labelColor = CyberNeonAmber
                    ),
                    border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("offline_web_template_chip")
                )
            }

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                placeholder = { Text("## Pendahuluan\nTulis artikel lengkap di sini...") },
                minLines = 6,
                maxLines = 14,
                colors = offlineTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("offline_web_editor_content")
            )

            OutlinedTextField(
                value = keywordsText,
                onValueChange = { keywordsText = it },
                label = { Text("Kata Kunci (pisahkan dengan koma)") },
                placeholder = { Text("contoh: sejarah, nusantara, kerajaan") },
                singleLine = true,
                colors = offlineTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("offline_web_editor_keywords")
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Batal", color = Color.White)
                }
                Button(
                    onClick = {
                        val cleanTitle = title.trim()
                        if (cleanTitle.isEmpty()) {
                            validationError = "Judul artikel tidak boleh kosong."
                            return@Button
                        }
                        val kws = keywordsText
                            .split(",")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                        onSave(cleanTitle, displayUrl.trim(), category, summary, content, kws)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberNeonAmber,
                        contentColor = Color(0xFF070B14)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("offline_web_editor_save_button")
                ) {
                    Text("Simpan", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun OfflineWebPreviewDialog(
    page: OfflineWebPage,
    onDismiss: () -> Unit,
    onEdit: () -> Unit
) {
    val html = remember(page) { OfflineWebRepository.buildWikiHtml(page) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = CyberDarkBase,
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0D1426))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("offline_web_preview_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Tutup preview",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = page.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = page.displayUrl,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = CyberNeonGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("offline_web_preview_edit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit artikel",
                            tint = CyberNeonAmber
                        )
                    }
                }
                HorizontalDivider(color = CyberBorderCyan.copy(alpha = 0.3f))
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = false
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                        }
                    },
                    update = { webView ->
                        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("offline_web_preview_webview")
                )
            }
        }
    }
}

@Composable
private fun offlineTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = CyberNeonCyan,
    unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
    focusedLabelColor = CyberNeonCyan,
    unfocusedLabelColor = Color.White.copy(alpha = 0.65f),
    cursorColor = CyberNeonCyan,
    focusedPlaceholderColor = Color.White.copy(alpha = 0.45f),
    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.45f)
)
