package com.example.ai.kotensor.otaktiru

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.CyberBorderCyan
import com.example.ai.CyberCardBg
import com.example.ai.CyberDarkBase
import com.example.ai.CyberNeonAmber
import com.example.ai.CyberNeonCyan
import com.example.ai.CyberNeonGreen
import com.example.ai.CyberNeonMagenta
import com.example.ai.CyberNeonPurple
import com.example.ai.minecraft120.Minecraft120Bot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OtakTiruScreen(
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by OtakTiruStateHolder.state.collectAsStateWithLifecycle()

    var datasetDirInput by rememberSaveable { mutableStateOf(state.datasetDir) }
    var modelPathInput by rememberSaveable { mutableStateOf(state.modelPath) }
    var selectedUkuran by rememberSaveable { mutableStateOf("kecil") }
    var selectedEpochs by rememberSaveable { mutableIntStateOf(5000) }
    var selectedTujuan by rememberSaveable { mutableStateOf("tebang") }
    var pendingStartAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        pendingStartAction?.invoke()
        pendingStartAction = null
    }

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val destDir = OtakTiruTrainer.resolveWritableModelFile(context).parentFile
                destDir?.mkdirs()
                val destFile = File(destDir, "otak_tiru_imported.ktn")
                val copied = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    destFile.exists() && destFile.length() > 0L
                }.getOrDefault(false)
                if (copied) {
                    val ok = Minecraft120Bot.loadOtakTiru(destFile.absolutePath)
                    withContext(Dispatchers.Main) {
                        if (ok) {
                            modelPathInput = destFile.absolutePath
                            Toast.makeText(context, "Model .ktn berhasil dimuat", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Gagal membaca file .ktn", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val defaultFile = File(OtakTiruTrainer.DEFAULT_MODEL_PATH)
        val fallbackFile = OtakTiruTrainer.resolveWritableModelFile(context)
        val existing = when {
            defaultFile.exists() && defaultFile.length() > 0L -> defaultFile
            fallbackFile.exists() && fallbackFile.length() > 0L -> fallbackFile
            else -> null
        }
        if (existing != null && !state.modelLoaded) {
            OtakTiruStateHolder.update {
                it.copy(
                    modelPath = existing.absolutePath,
                    modelSizeBytes = existing.length()
                )
            }
            modelPathInput = existing.absolutePath
        }
    }

    fun startTrainingWithPermission() {
        val launchBlock = {
            OtakTiruTrainingService.start(
                context = context,
                datasetDir = datasetDirInput.trim().ifBlank { OtakTiruDataset.DEFAULT_DATASET_DIR },
                ukuran = selectedUkuran,
                epochs = selectedEpochs,
                batchSize = 16,
                lr = 3e-4f,
                outputPath = modelPathInput.trim().ifBlank { OtakTiruTrainer.DEFAULT_MODEL_PATH }
            )
            Toast.makeText(
                context,
                "Training Otak Tiru berjalan di Foreground Service + WakeLock",
                Toast.LENGTH_SHORT
            ).show()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingStartAction = launchBlock
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchBlock()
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF060913), Color(0xFF0D1426), Color(0xFF050811))
                )
            )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("otak_tiru_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali",
                                tint = CyberNeonCyan
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = "Otak Tiru (Kotensor)",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Transformer Encoder • 687 fitur • L=128",
                                color = CyberNeonPurple,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { OtakTiruStateHolder.clearLogs() },
                            modifier = Modifier.testTag("otak_tiru_clear_logs_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Bersihkan log",
                                tint = CyberNeonCyan
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xEE070B14))
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Card 1: Status Model
                Card(
                    colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                    border = BorderStroke(
                        1.dp,
                        if (state.modelLoaded) CyberNeonGreen.copy(alpha = 0.7f) else CyberBorderCyan.copy(alpha = 0.45f)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("otak_tiru_model_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Memory, contentDescription = null, tint = CyberNeonCyan)
                                Text(
                                    text = "Status Model (.ktn)",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                            Surface(
                                color = (if (state.modelLoaded) CyberNeonGreen else CyberNeonAmber).copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, if (state.modelLoaded) CyberNeonGreen else CyberNeonAmber)
                            ) {
                                Text(
                                    text = if (state.modelLoaded) "Dimuat" else "Belum Dimuat",
                                    color = if (state.modelLoaded) CyberNeonGreen else CyberNeonAmber,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = String.format(
                                Locale.US,
                                "Ukuran: %.2f MB • Akurasi: %.1f%% • Tipe: %s",
                                state.modelSizeBytes / (1024f * 1024f),
                                state.modelAccuracy,
                                state.modelUkuran
                            ),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )

                        OutlinedTextField(
                            value = modelPathInput,
                            onValueChange = { modelPathInput = it },
                            label = { Text("Path Model .ktn") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("otak_tiru_model_path_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch(Dispatchers.IO) {
                                        val ok = Minecraft120Bot.loadOtakTiru(modelPathInput.trim())
                                        withContext(Dispatchers.Main) {
                                            Toast.makeText(
                                                context,
                                                if (ok) "Model Otak Tiru dimuat" else "File model tidak ditemukan / rusak",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                border = BorderStroke(1.dp, CyberNeonCyan),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("otak_tiru_load_model_button")
                            ) {
                                Text("Load Path", color = CyberNeonCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = { modelPickerLauncher.launch(arrayOf("*/*")) },
                                colors = ButtonDefaults.buttonColors(containerColor = CyberNeonCyan, contentColor = CyberDarkBase),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("otak_tiru_pick_model_button")
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pilih .ktn", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Card 2: Dataset Rekaman .jsonl
                Card(
                    colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                    border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("otak_tiru_dataset_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = CyberNeonAmber)
                            Text(
                                text = "Dataset Rekaman (.jsonl)",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }

                        OutlinedTextField(
                            value = datasetDirInput,
                            onValueChange = { datasetDirInput = it },
                            label = { Text("Folder Rekaman") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("otak_tiru_dataset_dir_input")
                        )

                        Button(
                            onClick = {
                                val folder = datasetDirInput.trim().ifBlank { OtakTiruDataset.DEFAULT_DATASET_DIR }
                                scope.launch(Dispatchers.IO) {
                                    OtakTiruStateHolder.update { it.copy(isScanning = true, datasetDir = folder, statusMessage = "Memindai dataset...") }
                                    val info = OtakTiruDataset.bacaFolder(folder)
                                    OtakTiruStateHolder.cachedDataset = info
                                    OtakTiruStateHolder.update {
                                        it.copy(
                                            isScanning = false,
                                            datasetFiles = info.files,
                                            datasetCuplikan = info.cuplikan,
                                            datasetJamMain = info.jamMain,
                                            statusMessage = if (info.cuplikan > 0) "Dataset siap" else "Dataset kosong"
                                        )
                                    }
                                    OtakTiruStateHolder.addLog(
                                        String.format(
                                            Locale.US,
                                            "OtakTiru: dataset %d file, %d cuplikan, ~%.1f jam main",
                                            info.files, info.cuplikan, info.jamMain
                                        )
                                    )
                                }
                            },
                            enabled = !state.isScanning && !state.isTraining,
                            colors = ButtonDefaults.buttonColors(containerColor = CyberNeonAmber, contentColor = CyberDarkBase),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("otak_tiru_scan_dataset_button")
                        ) {
                            if (state.isScanning) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = CyberDarkBase)
                                Spacer(Modifier.width(8.dp))
                                Text("Memindai...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scan Dataset", fontWeight = FontWeight.Bold)
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TiruBadge("File: ${state.datasetFiles}", CyberNeonCyan)
                            TiruBadge("Cuplikan: ${state.datasetCuplikan}", CyberNeonGreen)
                            TiruBadge(String.format(Locale.US, "~%.2f jam main", state.datasetJamMain), CyberNeonPurple)
                        }
                    }
                }

                // Card 3: Training On-Device
                Card(
                    colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                    border = BorderStroke(1.dp, if (state.isTraining) CyberNeonPurple else CyberBorderCyan.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("otak_tiru_training_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Psychology, contentDescription = null, tint = CyberNeonPurple)
                            Text(
                                text = "Training Transformer Encoder",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }

                        Text(
                            text = "Ukuran Model (AdamW lr=3e-4 • wd=0.1 • batch=16 • sabar=8)",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 11.sp
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("kecil" to "Kecil (D=64, 2L)", "besar" to "Besar (D=160, 4L)").forEach { (id, label) ->
                                FilterChip(
                                    selected = selectedUkuran == id,
                                    onClick = { if (!state.isTraining) selectedUkuran = id },
                                    label = { Text(label, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyberNeonPurple.copy(alpha = 0.25f),
                                        selectedLabelColor = CyberNeonPurple,
                                        labelColor = Color.White.copy(alpha = 0.7f)
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("otak_tiru_size_$id")
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1000, 5000, 20000).forEach { ep ->
                                FilterChip(
                                    selected = selectedEpochs == ep,
                                    onClick = { if (!state.isTraining) selectedEpochs = ep },
                                    label = { Text("$ep ep", fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyberNeonCyan.copy(alpha = 0.25f),
                                        selectedLabelColor = CyberNeonCyan,
                                        labelColor = Color.White.copy(alpha = 0.7f)
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("otak_tiru_epochs_$ep")
                                )
                            }
                        }

                        AnimatedVisibility(visible = state.isTraining || state.currentStep > 0) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val frac = if (state.totalSteps > 0) {
                                    (state.currentStep.toFloat() / state.totalSteps).coerceIn(0f, 1f)
                                } else 0f
                                LinearProgressIndicator(
                                    progress = { frac },
                                    color = CyberNeonGreen,
                                    trackColor = CyberBorderCyan.copy(alpha = 0.2f),
                                    modifier = Modifier.fillMaxWidth().testTag("otak_tiru_progress_bar")
                                )
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "Putaran %d/%d • Benar %.1f%% • Rugi %.3f • %d dtk",
                                        state.currentStep, state.totalSteps, state.currentAcc, state.currentLoss, state.elapsedSec
                                    ),
                                    color = CyberNeonCyan,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { startTrainingWithPermission() },
                                enabled = !state.isTraining && !state.isScanning,
                                colors = ButtonDefaults.buttonColors(containerColor = CyberNeonGreen, contentColor = CyberDarkBase),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("otak_tiru_start_train_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Mulai Latih", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { OtakTiruTrainingService.stop(context) },
                                enabled = state.isTraining,
                                border = BorderStroke(1.dp, if (state.isTraining) CyberNeonMagenta else Color.White.copy(alpha = 0.2f)),
                                modifier = Modifier.weight(0.7f).heightIn(min = 48.dp).testTag("otak_tiru_stop_train_button")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, tint = if (state.isTraining) CyberNeonMagenta else Color.White.copy(alpha = 0.35f), modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop", color = if (state.isTraining) CyberNeonMagenta else Color.White.copy(alpha = 0.35f), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Card 4: Inference Test
                Card(
                    colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                    border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("otak_tiru_inference_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Science, contentDescription = null, tint = CyberNeonCyan)
                            Text(
                                text = "Test Prediksi (State MCPE 1.2.0)",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OtakTiruFitur.TUJUAN.forEach { t ->
                                FilterChip(
                                    selected = selectedTujuan == t,
                                    onClick = {
                                        selectedTujuan = t
                                        Minecraft120Bot.setTujuanTiru(t)
                                    },
                                    label = { Text(t, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyberNeonGreen.copy(alpha = 0.22f),
                                        selectedLabelColor = CyberNeonGreen,
                                        labelColor = Color.White.copy(alpha = 0.7f)
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                Minecraft120Bot.setTujuanTiru(selectedTujuan)
                                val pred = Minecraft120Bot.testPrediksiTiru()
                                if (pred != null) {
                                    OtakTiruStateHolder.update { it.copy(lastPrediction = pred) }
                                    OtakTiruStateHolder.addLog("OtakTiru test ($selectedTujuan): ${pred.ringkas()}")
                                } else {
                                    Toast.makeText(context, "Load model .ktn terlebih dahulu!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = state.modelLoaded,
                            colors = ButtonDefaults.buttonColors(containerColor = CyberNeonPurple, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("otak_tiru_test_predict_button")
                        ) {
                            Text("Test Prediksi", fontWeight = FontWeight.Bold)
                        }

                        state.lastPrediction?.let { p ->
                            HorizontalDivider(color = CyberBorderCyan.copy(alpha = 0.25f))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                TiruBadge("Aksi: ${p.aksiNama()}", CyberNeonGreen)
                                TiruBadge("Belok: ${p.belokNama()}", CyberNeonCyan)
                                TiruBadge("Tinggi: ${p.tinggiNama()}", CyberNeonAmber)
                                TiruBadge("Bahan ID: ${p.bahanItemId()}", CyberNeonPurple)
                                TiruBadge(String.format(Locale.US, "Conf: %.0f%%", p.confidence * 100f), CyberNeonCyan)
                            }
                        }
                    }
                }

                // Card 5: Log Aktivitas
                Card(
                    colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                    border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("otak_tiru_log_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Log Aktivitas (${state.logs.size})",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        if (state.logs.isEmpty()) {
                            Text(
                                text = "Belum ada log. Scan dataset .jsonl atau muat model .ktn.",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 12.sp
                            )
                        } else {
                            state.logs.takeLast(40).reversed().forEach { entry ->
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
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun TiruBadge(text: String, accent: Color) {
    Surface(
        color = accent.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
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
