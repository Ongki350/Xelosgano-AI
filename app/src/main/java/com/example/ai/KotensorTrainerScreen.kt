package com.example.ai

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KotensorTrainerScreen(
    onBack: () -> Unit,
    onOpenKotensorChat: () -> Unit,
    onOpenKotensorBaseChat: () -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val state by KotensorRepository.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        KotensorRepository.syncFromDisk(context)
    }

    // Terima broadcast status dari KotensorTrainingService agar UI tetap tersinkronisasi
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val status = intent?.getStringExtra(KotensorTrainingService.EXTRA_STATE_STATUS) ?: return
                val message = intent.getStringExtra(KotensorTrainingService.EXTRA_STATE_MESSAGE) ?: ""
                if (status == "completed") {
                    Toast.makeText(context, message.ifEmpty { "Native training selesai!" }, Toast.LENGTH_SHORT).show()
                } else if (status == "error" && message.isNotBlank()) {
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
        val filter = IntentFilter(KotensorTrainingService.ACTION_TRAINING_STATE)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Throwable) {
            }
        }
    }

    // 0 = Pre-training, 1 = Fine-tuning
    var selectedTabIndex by remember { mutableIntStateOf(0) }

    var epochsValue by remember { mutableFloatStateOf(5f) }
    var epochsText by remember { mutableStateOf("5") }
    var lrValue by remember { mutableFloatStateOf(0.002f) }
    var learningRateText by remember { mutableStateOf("0.0020") }
    var pendingServiceAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        pendingServiceAction?.invoke()
        pendingServiceAction = null
    }

    fun launchWithNotificationPermission(startAction: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingServiceAction = startAction
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startAction()
        }
    }

    val rawDatasetPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val ok = KotensorRepository.loadRawDataset(context, uri)
                if (ok) {
                    Toast.makeText(context, "Dataset mentah (.txt) dimuat", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val chatDatasetPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val ok = KotensorRepository.loadChatDataset(context, uri)
                if (ok) {
                    Toast.makeText(context, "Dataset ChatML (.json) dimuat", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val modelFilesPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            coroutineScope.launch {
                val ok = KotensorRepository.importModelFiles(context, uris)
                if (ok) {
                    Toast.makeText(context, "Model Kotensor berhasil dimuat", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val statusColor = when (state.stage) {
        KotensorStage.MODEL_LOADED -> CyberNeonGreen
        KotensorStage.TRAINED -> CyberNeonCyan
        KotensorStage.TRAINING -> CyberNeonCyan
        KotensorStage.FINETUNE_READY -> CyberNeonMagenta
        KotensorStage.PRETRAIN_READY -> CyberNeonAmber
        KotensorStage.TOKENIZER_READY -> CyberNeonGreen
        KotensorStage.IDLE -> Color(0xFF94A3B8)
    }

    val hasAnyDatasetForBpe = state.isRawFileSelected ||
        state.isPretrainDataReady ||
        state.isChatFileSelected ||
        state.isFinetuneDataReady

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF060913), Color(0xFF0D1426), Color(0xFF050811))
                )
            )
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = Color.Transparent,
            modifier = Modifier.testTag("kotensor_trainer_scaffold"),
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("kotensor_trainer_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali",
                                tint = CyberNeonCyan
                            )
                        }
                    },
                    title = {
                        Text(
                            text = "Kotensor - AI Training",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            ),
                            color = Color.White
                        )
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
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Card Paling Atas: Persiapan Tokenizer BPE
                BpeTokenizerPrepCard(
                    vocabSize = state.bpeVocabSize,
                    trainedVocabCount = state.trainedBpeVocabCount,
                    isTokenizerReady = state.isTokenizerReady,
                    isTrainingTokenizer = state.isTrainingTokenizer,
                    hasAnyDataset = hasAnyDatasetForBpe,
                    enabled = !state.isBusy && !state.isTraining && !state.isTrainingTokenizer,
                    onVocabSizeChange = { KotensorRepository.setBpeVocabSize(it) },
                    onTrainTokenizer = {
                        coroutineScope.launch {
                            val ok = KotensorRepository.trainTokenizer(context, state.bpeVocabSize)
                            if (ok) {
                                Toast.makeText(
                                    context,
                                    "Tokenizer BPE siap (${KotensorRepository.state.value.trainedBpeVocabCount} token)",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                )

                // Status Overview Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("kotensor_status_card"),
                    colors = CardDefaults.cardColors(containerColor = Color(0xCC0D1426)),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Status Pipeline",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = statusColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = state.statusText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor,
                                    modifier = Modifier
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                        .testTag("kotensor_status_text")
                                )
                            }
                        }

                        if (state.isBusy || state.isTraining || state.isTrainingTokenizer) {
                            LinearProgressIndicator(
                                progress = { state.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("kotensor_progress_bar")
                            )
                        }

                        state.trainingProgressText?.let { liveText ->
                            Text(
                                text = liveText,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = CyberNeonCyan,
                                modifier = Modifier.testTag("kotensor_live_loss_text")
                            )
                        }

                        if (state.isTraining) {
                            OutlinedButton(
                                onClick = { KotensorRepository.stopTraining(context) },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = CyberNeonMagenta
                                ),
                                border = BorderStroke(1.dp, CyberNeonMagenta),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("kotensor_stop_training_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = "Hentikan Training",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Hentikan Training Service", fontWeight = FontWeight.Bold)
                            }
                        }

                        state.loadedModelLabel?.let { label ->
                            Text(
                                text = "Model aktif: $label",
                                style = MaterialTheme.typography.bodySmall,
                                color = CyberNeonGreen
                            )
                        }

                        state.error?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("kotensor_error_text")
                            )
                        }

                        val hasPretrainedModel = state.isPretrainedModelAvailable ||
                            KotensorHelper.getPretrainedModelFile(context).let { it.exists() && it.length() > 0L }

                        if (hasPretrainedModel) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onOpenKotensorChat,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyberNeonCyan,
                                        contentColor = Color(0xFF050814)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("kotensor_open_chat_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Chat,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Buka Kotensor Chat", fontWeight = FontWeight.Bold)
                                }

                                Button(
                                    onClick = onOpenKotensorBaseChat,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyberNeonPurple,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("kotensor_open_base_chat_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Chat,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Buka Kotensor Base Chat", fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            Button(
                                onClick = onOpenKotensorChat,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyberNeonCyan,
                                    contentColor = Color(0xFF050814)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("kotensor_open_chat_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Chat,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Buka Kotensor Chat", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // TabRow pemisah Pre-training (.txt) dan Fine-tuning (ChatML .json)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xCC0D1426),
                    border = BorderStroke(1.dp, CyberBorderCyan)
                ) {
                    TabRow(
                        selectedTabIndex = selectedTabIndex,
                        containerColor = Color.Transparent,
                        contentColor = CyberNeonCyan,
                        indicator = { tabPositions ->
                            if (selectedTabIndex < tabPositions.size) {
                                TabRowDefaults.SecondaryIndicator(
                                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                                    color = CyberNeonCyan
                                )
                            }
                        },
                        modifier = Modifier.testTag("kotensor_stage_tab_row")
                    ) {
                        Tab(
                            selected = selectedTabIndex == 0,
                            onClick = { selectedTabIndex = 0 },
                            text = {
                                Text(
                                    text = "Pre-training",
                                    fontWeight = if (selectedTabIndex == 0) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            selectedContentColor = CyberNeonCyan,
                            unselectedContentColor = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.testTag("kotensor_tab_pretrain")
                        )
                        Tab(
                            selected = selectedTabIndex == 1,
                            onClick = { selectedTabIndex = 1 },
                            text = {
                                Text(
                                    text = "Fine-tuning",
                                    fontWeight = if (selectedTabIndex == 1) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            selectedContentColor = CyberNeonMagenta,
                            unselectedContentColor = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.testTag("kotensor_tab_finetune")
                        )
                    }
                }

                if (selectedTabIndex == 0) {
                    // ==================== TAB 1: PRE-TRAINING (.txt) ====================
                    TrainerStepCard(
                        stepNumber = "Pre-training",
                        title = "Dataset Teks Mentah (.txt)",
                        description = "Tahap 1 menggunakan dokumen teks mentah (.txt). Teks dibersihkan menjadi pretrain_data.txt lalu dilatih di Foreground Service dengan WakeLock."
                    ) {
                        val pretrainStatusLabel = if (state.isPretrainDataReady) {
                            "Status: Dataset mentah siap (${state.pretrainLines} baris di pretrain_data.txt)"
                        } else {
                            "Status: Belum diproses"
                        }
                        Text(
                            text = pretrainStatusLabel,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.isPretrainDataReady) CyberNeonGreen else CyberNeonAmber,
                            modifier = Modifier.testTag("kotensor_pretrain_status_text")
                        )

                        if (state.isRawFileSelected) {
                            Text(
                                text = "File sumber: ${state.rawDatasetName ?: "raw_dataset.txt"} (${formatBytesHuman(state.rawDatasetSizeBytes)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.testTag("kotensor_raw_dataset_info_text")
                            )
                        }

                        Button(
                            onClick = {
                                rawDatasetPickerLauncher.launch(arrayOf("text/plain", "text/*"))
                            },
                            enabled = !state.isBusy && !state.isTraining,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("kotensor_pick_raw_txt_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pilih Dataset Mentah (.txt)")
                        }

                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    val ok = KotensorRepository.preprocessRawDataset(context)
                                    if (ok) {
                                        Toast.makeText(
                                            context,
                                            "Pre-training dataset tersimpan ke pretrain_data.txt",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            enabled = state.isRawFileSelected && !state.isBusy && !state.isTraining,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberNeonAmber,
                                contentColor = Color(0xFF050814)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("kotensor_process_pretrain_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Build,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Proses Pre-training", fontWeight = FontWeight.Bold)
                        }

                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )

                        KotensorHyperparametersSection(
                            architecture = state.architecture,
                            embedSize = state.embedSize,
                            numLayers = state.numLayers,
                            batchSize = state.batchSize,
                            enabled = !state.isTraining,
                            onArchitectureChange = { KotensorRepository.setArchitecture(it) },
                            onEmbedSizeChange = { KotensorRepository.setEmbedSize(it) },
                            onNumLayersChange = { KotensorRepository.setNumLayers(it) },
                            onBatchSizeChange = { KotensorRepository.setBatchSize(it) }
                        )

                        if (!state.isTokenizerReady) {
                            Text(
                                text = "Tokenizer BPE belum siap. Klik 'Latih Tokenizer BPE' di panel paling atas untuk membuka tombol training.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CyberNeonAmber,
                                modifier = Modifier.testTag("kotensor_pretrain_tokenizer_warning")
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val epochs = epochsText.toIntOrNull()?.coerceIn(1, 100) ?: 3
                                val lr = learningRateText.toFloatOrNull()?.coerceIn(1e-6f, 0.5f) ?: 0.002f
                                launchWithNotificationPermission {
                                    val started = KotensorRepository.startPretrain(
                                        context = context,
                                        epochs = epochs,
                                        learningRate = lr
                                    )
                                    if (started) {
                                        Toast.makeText(
                                            context,
                                            "Pre-training berjalan di latar belakang (Foreground Service)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            enabled = state.isTokenizerReady && state.isPretrainDataReady && !state.isTraining && !state.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("kotensor_start_pretrain_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (state.isTraining) "Training..." else "Mulai Native Pre-training")
                        }
                    }
                } else {
                    // ==================== TAB 2: FINE-TUNING (ChatML .json) ====================
                    TrainerStepCard(
                        stepNumber = "Fine-tuning 1",
                        title = "Dataset Format ChatML (.json)",
                        description = "Tahap 2 menggunakan JSON Array berisi key \"messages\" ([{\"messages\": [{\"role\": \"user\", \"content\": \"...\"}, {\"role\": \"assistant\", \"content\": \"...\"}]}]) dan menyimpannya ke finetune_data.txt."
                    ) {
                        val finetuneStatusLabel = if (state.isFinetuneDataReady) {
                            "Status: Dataset ChatML siap (${state.finetuneLines} baris di finetune_data.txt)"
                        } else {
                            "Status: Belum diproses"
                        }
                        Text(
                            text = finetuneStatusLabel,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.isFinetuneDataReady) CyberNeonGreen else CyberNeonAmber,
                            modifier = Modifier.testTag("kotensor_finetune_status_text")
                        )

                        if (state.isChatFileSelected) {
                            Text(
                                text = "File ChatML: ${state.chatDatasetName ?: "raw_chat_dataset.json"} (${formatBytesHuman(state.chatDatasetSizeBytes)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.testTag("kotensor_chat_dataset_info_text")
                            )
                        }

                        Button(
                            onClick = {
                                chatDatasetPickerLauncher.launch(
                                    arrayOf("application/json", "text/json", "text/plain", "application/octet-stream")
                                )
                            },
                            enabled = !state.isBusy && !state.isTraining,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("kotensor_pick_chat_json_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pilih Dataset Chat (.json)")
                        }

                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    val ok = KotensorRepository.preprocessChatDataset(context)
                                    if (ok) {
                                        Toast.makeText(
                                            context,
                                            "Dataset ChatML dikonversi ke finetune_data.txt",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            enabled = state.isChatFileSelected && !state.isBusy && !state.isTraining,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberNeonMagenta,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("kotensor_process_finetune_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Build,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Proses Fine-tuning Dataset", fontWeight = FontWeight.Bold)
                        }
                    }

                    TrainerStepCard(
                        stepNumber = "Fine-tuning 2",
                        title = "Parameter & Hyperparameter Model",
                        description = "Training berjalan melalui Foreground Service dengan WakeLock sehingga tetap aktif meski aplikasi diminimize atau layar mati."
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Epochs: ${epochsText.toIntOrNull() ?: epochsValue.roundToInt()}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                                OutlinedTextField(
                                    value = epochsText,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }
                                        epochsText = digits
                                        val parsed = digits.toIntOrNull()
                                        if (parsed != null) {
                                            epochsValue = parsed.coerceIn(1, 20).toFloat()
                                        }
                                    },
                                    label = { Text("Epochs") },
                                    enabled = !state.isTraining,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier
                                        .width(110.dp)
                                        .testTag("kotensor_epochs_input")
                                )
                            }
                            Slider(
                                value = epochsValue,
                                onValueChange = { newVal ->
                                    val rounded = newVal.roundToInt().coerceIn(1, 20)
                                    epochsValue = rounded.toFloat()
                                    epochsText = rounded.toString()
                                },
                                enabled = !state.isTraining,
                                valueRange = 1f..20f,
                                steps = 18,
                                colors = SliderDefaults.colors(
                                    thumbColor = CyberNeonCyan,
                                    activeTrackColor = CyberNeonCyan
                                ),
                                modifier = Modifier.testTag("kotensor_epochs_slider")
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Learning Rate",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                                OutlinedTextField(
                                    value = learningRateText,
                                    onValueChange = { raw ->
                                        learningRateText = raw
                                        val parsed = raw.toFloatOrNull()
                                        if (parsed != null && parsed > 0f) {
                                            lrValue = parsed.coerceIn(0.0005f, 0.01f)
                                        }
                                    },
                                    label = { Text("LR") },
                                    enabled = !state.isTraining,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier
                                        .width(130.dp)
                                        .testTag("kotensor_lr_input")
                                )
                            }
                            Slider(
                                value = lrValue,
                                onValueChange = { newVal ->
                                    lrValue = newVal
                                    learningRateText = String.format(Locale.US, "%.4f", newVal)
                                },
                                enabled = !state.isTraining,
                                valueRange = 0.0005f..0.01f,
                                colors = SliderDefaults.colors(
                                    thumbColor = CyberNeonCyan,
                                    activeTrackColor = CyberNeonCyan
                                ),
                                modifier = Modifier.testTag("kotensor_lr_slider")
                            )
                        }

                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )

                        KotensorHyperparametersSection(
                            architecture = state.architecture,
                            embedSize = state.embedSize,
                            numLayers = state.numLayers,
                            batchSize = state.batchSize,
                            enabled = !state.isTraining,
                            onArchitectureChange = { KotensorRepository.setArchitecture(it) },
                            onEmbedSizeChange = { KotensorRepository.setEmbedSize(it) },
                            onNumLayersChange = { KotensorRepository.setNumLayers(it) },
                            onBatchSizeChange = { KotensorRepository.setBatchSize(it) }
                        )

                        if (!state.isTokenizerReady) {
                            Text(
                                text = "Tokenizer BPE belum siap. Klik 'Latih Tokenizer BPE' di panel paling atas untuk membuka tombol training.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CyberNeonAmber,
                                modifier = Modifier.testTag("kotensor_finetune_tokenizer_warning")
                            )
                        }

                        Button(
                            onClick = {
                                val epochs = epochsText.toIntOrNull()?.coerceIn(1, 100) ?: epochsValue.roundToInt()
                                val lr = learningRateText.toFloatOrNull()?.coerceIn(1e-6f, 0.5f) ?: lrValue
                                launchWithNotificationPermission {
                                    val started = KotensorRepository.startFinetune(
                                        context = context,
                                        epochs = epochs,
                                        learningRate = lr
                                    )
                                    if (started) {
                                        Toast.makeText(
                                            context,
                                            "Fine-tuning berjalan di latar belakang (Foreground Service)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            enabled = state.isTokenizerReady && state.isFinetuneDataReady && !state.isTraining && !state.isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberNeonGreen,
                                contentColor = Color(0xFF050814)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("kotensor_start_native_finetune_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (state.isTraining) "Training..." else "Mulai Native Training (Fine-tuning)",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (state.isTraining) {
                            LinearProgressIndicator(
                                progress = { state.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("kotensor_finetune_progress_bar")
                            )
                        }

                        state.trainingProgressText?.let { progressMsg ->
                            Text(
                                text = progressMsg,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = CyberNeonCyan,
                                modifier = Modifier.testTag("kotensor_training_progress_text")
                            )
                        }

                        state.trainedModelPath?.let { path ->
                            Text(
                                text = "Model tersimpan: $path",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = CyberNeonGreen,
                                modifier = Modifier.testTag("kotensor_trained_path_text")
                            )
                        }
                    }
                }

                // Muat / Impor Model & Reset Pipeline
                TrainerStepCard(
                    stepNumber = "Model",
                    title = "Muat Model Hasil Training",
                    description = "Muat fine_tuned_model.bin (atau pretrained_model.bin) menggunakan memoryMapped = true beserta GlosganoBPETokenizer."
                ) {
                    Button(
                        onClick = {
                            coroutineScope.launch {
                                val ok = KotensorRepository.loadModel(context)
                                if (ok) {
                                    Toast.makeText(context, "Model Kotensor siap digunakan!", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !state.isBusy && !state.isTraining,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("kotensor_load_model_button")
                    ) {
                        Icon(
                            imageVector = if (state.isModelLoaded) Icons.Default.CheckCircle else Icons.Default.Memory,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Muat Model Hasil Fine-tuning")
                    }

                    OutlinedButton(
                        onClick = {
                            modelFilesPickerLauncher.launch(arrayOf("*/*"))
                        },
                        enabled = !state.isBusy && !state.isTraining,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("kotensor_import_model_files_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Impor File Model (.qkt / .safetensors / .json)")
                    }
                }

                OutlinedButton(
                    onClick = {
                        KotensorRepository.reset(context)
                        Toast.makeText(context, "Pipeline Kotensor direset", Toast.LENGTH_SHORT).show()
                    },
                    enabled = !state.isBusy && !state.isTraining,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("kotensor_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reset Pipeline Kotensor")
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun BpeTokenizerPrepCard(
    vocabSize: Int,
    trainedVocabCount: Int,
    isTokenizerReady: Boolean,
    isTrainingTokenizer: Boolean,
    hasAnyDataset: Boolean,
    enabled: Boolean,
    onVocabSizeChange: (Int) -> Unit,
    onTrainTokenizer: () -> Unit
) {
    val borderColor = if (isTokenizerReady) CyberNeonGreen.copy(alpha = 0.7f) else CyberNeonAmber.copy(alpha = 0.75f)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("kotensor_bpe_prep_card"),
        colors = CardDefaults.cardColors(containerColor = Color(0xCC0D1426)),
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Persiapan Tokenizer BPE",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CyberNeonCyan
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isTokenizerReady) CyberNeonGreen.copy(alpha = 0.16f) else CyberNeonAmber.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, borderColor)
                ) {
                    Text(
                        text = if (isTokenizerReady) "Siap ($trainedVocabCount token)" else "Belum Siap",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isTokenizerReady) CyberNeonGreen else CyberNeonAmber,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("kotensor_bpe_status_text")
                    )
                }
            }

            Text(
                text = "Bangun kosakata Byte-Pair Encoding (kata/sub-kata) ke bpe_model.json agar model menghasilkan kata utuh, bukan huruf acak.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Vocab Size: $vocabSize",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.testTag("kotensor_bpe_vocab_label")
                )
                Text(
                    text = "200 - 4000",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.55f)
                )
            }

            Slider(
                value = vocabSize.coerceIn(200, 4000).toFloat(),
                onValueChange = { newVal ->
                    val stepped = ((newVal / 50f).roundToInt() * 50).coerceIn(200, 4000)
                    onVocabSizeChange(stepped)
                },
                enabled = enabled,
                valueRange = 200f..4000f,
                colors = SliderDefaults.colors(
                    thumbColor = CyberNeonCyan,
                    activeTrackColor = CyberNeonCyan
                ),
                modifier = Modifier.testTag("kotensor_bpe_vocab_slider")
            )

            if (!hasAnyDataset) {
                Text(
                    text = "Pilih dataset (.txt / .json) pada tab di bawah terlebih dahulu sebelum melatih Tokenizer BPE.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }

            Button(
                onClick = onTrainTokenizer,
                enabled = enabled && hasAnyDataset,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberNeonCyan,
                    contentColor = Color(0xFF050814)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("kotensor_train_bpe_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Translate,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isTrainingTokenizer) "Melatih Tokenizer..." else "Latih Tokenizer BPE",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun KotensorHyperparametersSection(
    architecture: KotensorArchitecture,
    embedSize: Int,
    numLayers: Int,
    batchSize: Int,
    enabled: Boolean,
    onArchitectureChange: (KotensorArchitecture) -> Unit,
    onEmbedSizeChange: (Int) -> Unit,
    onNumLayersChange: (Int) -> Unit,
    onBatchSizeChange: (Int) -> Unit
) {
    var embedText by remember(embedSize) { mutableStateOf(embedSize.toString()) }
    var layersText by remember(numLayers) { mutableStateOf(numLayers.toString()) }
    var batchText by remember(batchSize) { mutableStateOf(batchSize.toString()) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Arsitektur & Hyperparameter",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = CyberNeonCyan
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Arsitektur Model",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KotensorArchitecture.entries.forEach { archOption ->
                    val isSelected = architecture == archOption
                    val chipTag = if (archOption == KotensorArchitecture.SUPRA_MINI_V5) {
                        "kotensor_arch_supramini_chip"
                    } else {
                        "kotensor_arch_default_chip"
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = { onArchitectureChange(archOption) },
                        enabled = enabled,
                        label = {
                            Text(
                                text = archOption.displayName,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color(0xFF0A1020),
                            labelColor = Color.White.copy(alpha = 0.8f),
                            selectedContainerColor = if (archOption == KotensorArchitecture.SUPRA_MINI_V5) {
                                CyberNeonPurple.copy(alpha = 0.35f)
                            } else {
                                CyberNeonCyan.copy(alpha = 0.25f)
                            },
                            selectedLabelColor = if (archOption == KotensorArchitecture.SUPRA_MINI_V5) {
                                Color.White
                            } else {
                                CyberNeonCyan
                            }
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = enabled,
                            selected = isSelected,
                            borderColor = Color.White.copy(alpha = 0.2f),
                            selectedBorderColor = if (archOption == KotensorArchitecture.SUPRA_MINI_V5) {
                                CyberNeonPurple
                            } else {
                                CyberNeonCyan
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag(chipTag)
                    )
                }
            }
            if (architecture == KotensorArchitecture.SUPRA_MINI_V5) {
                Text(
                    text = "Supra Mini v5: Arsitektur Mini Llama (RMSNorm, RoPE, Causal Self-Attention, SwiGLU MLP) yang dioptimalkan untuk RAM HP (Embed maks. 512).",
                    style = MaterialTheme.typography.bodySmall,
                    color = CyberNeonPurple.copy(alpha = 0.95f),
                    modifier = Modifier.testTag("kotensor_supramini_info_text")
                )
            }
        }

        // 1. Embed Size: Slider 32..512 (step 32) + TextField
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Embed Size: $embedSize",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = embedText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }
                        embedText = digits
                        val parsed = digits.toIntOrNull()
                        if (parsed != null && parsed in 32..512) {
                            onEmbedSizeChange(parsed)
                        }
                    },
                    label = { Text("32-512") },
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .width(110.dp)
                        .testTag("kotensor_embed_size_input")
                )
            }
            Slider(
                value = embedSize.coerceIn(32, 512).toFloat(),
                onValueChange = { sliderVal ->
                    val stepped = (((sliderVal - 32f) / 32f).roundToInt() * 32 + 32).coerceIn(32, 512)
                    embedText = stepped.toString()
                    onEmbedSizeChange(stepped)
                },
                enabled = enabled,
                valueRange = 32f..512f,
                steps = 14,
                colors = SliderDefaults.colors(
                    thumbColor = CyberNeonCyan,
                    activeTrackColor = CyberNeonCyan
                ),
                modifier = Modifier.testTag("kotensor_embed_size_slider")
            )
        }

        // 2. Num Layers: Slider 1..12 (step 1) + TextField
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Num Layers: $numLayers",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = layersText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }
                        layersText = digits
                        val parsed = digits.toIntOrNull()
                        if (parsed != null && parsed in 1..12) {
                            onNumLayersChange(parsed)
                        }
                    },
                    label = { Text("1-12") },
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .width(110.dp)
                        .testTag("kotensor_num_layers_input")
                )
            }
            Slider(
                value = numLayers.coerceIn(1, 12).toFloat(),
                onValueChange = { sliderVal ->
                    val stepped = sliderVal.roundToInt().coerceIn(1, 12)
                    layersText = stepped.toString()
                    onNumLayersChange(stepped)
                },
                enabled = enabled,
                valueRange = 1f..12f,
                steps = 10,
                colors = SliderDefaults.colors(
                    thumbColor = CyberNeonCyan,
                    activeTrackColor = CyberNeonCyan
                ),
                modifier = Modifier.testTag("kotensor_num_layers_slider")
            )
        }

        // 3. Batch Size: Slider 1..32 (step 1) + TextField
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Batch Size: $batchSize",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = batchText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }
                        batchText = digits
                        val parsed = digits.toIntOrNull()
                        if (parsed != null && parsed in 1..32) {
                            onBatchSizeChange(parsed)
                        }
                    },
                    label = { Text("1-32") },
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .width(110.dp)
                        .testTag("kotensor_batch_size_input")
                )
            }
            Slider(
                value = batchSize.coerceIn(1, 32).toFloat(),
                onValueChange = { sliderVal ->
                    val stepped = sliderVal.roundToInt().coerceIn(1, 32)
                    batchText = stepped.toString()
                    onBatchSizeChange(stepped)
                },
                enabled = enabled,
                valueRange = 1f..32f,
                steps = 30,
                colors = SliderDefaults.colors(
                    thumbColor = CyberNeonCyan,
                    activeTrackColor = CyberNeonCyan
                ),
                modifier = Modifier.testTag("kotensor_batch_size_slider")
            )
        }

        Text(
            text = "Semakin besar nilai, semakin pintar model, tetapi membutuhkan RAM dan waktu lebih banyak.",
            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
            color = CyberNeonAmber.copy(alpha = 0.9f),
            modifier = Modifier.testTag("kotensor_hyperparameter_hint_text")
        )
    }
}

@Composable
private fun TrainerStepCard(
    stepNumber: String,
    title: String,
    description: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xCC0D1426)),
        border = BorderStroke(1.dp, CyberBorderCyan),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "$stepNumber — $title",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = CyberNeonCyan
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.75f)
            )
            content()
        }
    }
}

private fun formatBytesHuman(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}
