package com.example.ai

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.supramini.SupraStreamingSession
import io.kotensor.core.GenerationState
import io.kotensor.core.StreamingSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private data class KotensorBaseChatMsg(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val stats: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KotensorBaseChatScreen(
    onBack: () -> Unit,
    onOpenTrainer: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val repoState by KotensorRepository.state.collectAsStateWithLifecycle()
    val modelReady = repoState.isBaseModelLoaded &&
        (KotensorRepository.loadedBaseModel != null || KotensorRepository.loadedBaseSupraModel != null) &&
        KotensorRepository.loadedBaseTokenizer != null

    LaunchedEffect(Unit) {
        if (!KotensorRepository.isBaseModelLoaded && !KotensorRepository.isTraining) {
            val pretrainedFile = KotensorHelper.getPretrainedModelFile(context)
            if (pretrainedFile.exists() && pretrainedFile.length() > 0L) {
                KotensorRepository.loadBaseModel(context)
            }
        }
    }

    val coroutineScope = rememberCoroutineScope()
    val messages = remember { mutableStateListOf<KotensorBaseChatMsg>() }
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var isGenerating by remember { mutableStateOf(false) }
    var activeSession by remember { mutableStateOf<StreamingSession?>(null) }
    var activeSupraSession by remember { mutableStateOf<SupraStreamingSession?>(null) }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    fun sendBasePrompt(prompt: String) {
        val model = KotensorRepository.loadedBaseModel
        val supraModel = KotensorRepository.loadedBaseSupraModel
        val tokenizer = KotensorRepository.loadedBaseTokenizer ?: return
        if (model == null && supraModel == null) return
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() || isGenerating) return

        val now = System.currentTimeMillis()
        messages.add(KotensorBaseChatMsg(id = now, isUser = true, text = trimmed))
        val aiId = now + 1L
        messages.add(KotensorBaseChatMsg(id = aiId, isUser = false, text = "..."))
        isGenerating = true

        coroutineScope.launch {
            try {
                if (supraModel != null) {
                    val session = SupraStreamingSession(supraModel, tokenizer)
                    activeSupraSession = session
                    val finalState = withContext(Dispatchers.IO) {
                        session.stream(trimmed, maxTokens = 160) { genState ->
                            val updatedText = genState.generatedText.ifEmpty { "..." }
                            val statsLabel = if (genState.tokensGenerated > 0) {
                                "${genState.tokensGenerated} tok • %.1f tok/s".format(Locale.US, genState.tokensPerSecond)
                            } else null

                            coroutineScope.launch(Dispatchers.Main) {
                                val idx = messages.indexOfFirst { it.id == aiId }
                                if (idx >= 0) {
                                    messages[idx] = messages[idx].copy(
                                        text = updatedText,
                                        stats = statsLabel
                                    )
                                }
                            }
                        }
                    }
                    val idx = messages.indexOfFirst { it.id == aiId }
                    if (idx >= 0) {
                        messages[idx] = messages[idx].copy(
                            text = finalState.generatedText.ifBlank { "(Base Model tidak menghasilkan teks)" },
                            stats = "${finalState.tokensGenerated} tok • %.1f tok/s".format(Locale.US, finalState.tokensPerSecond)
                        )
                    }
                } else if (model != null) {
                    val session = StreamingSession(model, tokenizer)
                    activeSession = session
                    val finalState = withContext(Dispatchers.IO) {
                        session.stream(trimmed, maxTokens = 256) { genState: GenerationState ->
                            val updatedText = genState.generatedText.ifEmpty { "..." }
                            val statsLabel = if (genState.tokensGenerated > 0) {
                                "${genState.tokensGenerated} tok • %.1f tok/s".format(Locale.US, genState.tokensPerSecond)
                            } else null

                            coroutineScope.launch(Dispatchers.Main) {
                                val idx = messages.indexOfFirst { it.id == aiId }
                                if (idx >= 0) {
                                    messages[idx] = messages[idx].copy(
                                        text = updatedText,
                                        stats = statsLabel
                                    )
                                }
                            }
                        }
                    }
                    val idx = messages.indexOfFirst { it.id == aiId }
                    if (idx >= 0) {
                        messages[idx] = messages[idx].copy(
                            text = finalState.generatedText.ifBlank { "(Base Model tidak menghasilkan teks)" },
                            stats = "${finalState.tokensGenerated} tok • %.1f tok/s".format(Locale.US, finalState.tokensPerSecond)
                        )
                    }
                }
            } catch (t: Throwable) {
                val idx = messages.indexOfFirst { it.id == aiId }
                if (idx >= 0) {
                    messages[idx] = messages[idx].copy(
                        text = "Error Kotensor Base: ${t.message}"
                    )
                }
            } finally {
                activeSession = null
                activeSupraSession = null
                isGenerating = false
            }
        }
    }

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
            modifier = Modifier.testTag("kotensor_base_chat_scaffold"),
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("kotensor_base_chat_back_button")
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
                                text = "Kotensor Base Chat",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = Color.White
                            )
                            Text(
                                text = if (modelReady) "Base Model Loaded" else "Base Model Belum Dimuat",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (modelReady) CyberNeonGreen else CyberNeonAmber,
                                modifier = Modifier.testTag("kotensor_base_chat_model_status")
                            )
                        }
                    },
                    actions = {
                        if (modelReady && !isGenerating) {
                            IconButton(
                                onClick = { KotensorRepository.freeBaseModel() },
                                modifier = Modifier.testTag("kotensor_base_chat_unload_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PowerSettingsNew,
                                    contentDescription = "Lepas Base Model",
                                    tint = CyberNeonAmber
                                )
                            }
                        }
                        IconButton(
                            onClick = { messages.clear() },
                            enabled = messages.isNotEmpty() && !isGenerating,
                            modifier = Modifier.testTag("kotensor_base_chat_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Hapus riwayat Kotensor Base Chat",
                                tint = if (messages.isNotEmpty()) CyberNeonMagenta else Color.Gray
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xEE070B14),
                        titleContentColor = Color.White
                    )
                )
            },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xEE070B14))
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    HorizontalDivider(color = Color(0x339D00FF), thickness = 1.dp)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            enabled = modelReady,
                            placeholder = {
                                Text(
                                    text = if (modelReady) "Lanjutkan teks dengan Base Model..." else "Base Model belum dimuat",
                                    color = Color.White.copy(alpha = 0.5f)
                                )
                            },
                            maxLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = CyberNeonPurple,
                                unfocusedBorderColor = CyberNeonPurple.copy(alpha = 0.45f),
                                cursorColor = CyberNeonPurple
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("kotensor_base_chat_input")
                        )

                        if (isGenerating) {
                            Surface(
                                onClick = {
                                    activeSession?.cancel()
                                    activeSupraSession?.cancel()
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = CyberNeonMagenta,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("kotensor_base_chat_stop_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Stop,
                                        contentDescription = "Hentikan generasi",
                                        tint = Color.White
                                    )
                                }
                            }
                        } else {
                            Surface(
                                onClick = {
                                    val prompt = inputText.trim()
                                    if (prompt.isNotEmpty() && modelReady) {
                                        inputText = ""
                                        sendBasePrompt(prompt)
                                    }
                                },
                                enabled = modelReady && inputText.isNotBlank(),
                                shape = RoundedCornerShape(14.dp),
                                color = if (modelReady && inputText.isNotBlank()) CyberNeonPurple else Color(0xFF1E293B),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("kotensor_base_chat_send_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Kirim pesan",
                                        tint = if (modelReady && inputText.isNotBlank()) Color.White else Color.Gray
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (!modelReady) {
                    Card(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth()
                            .padding(24.dp)
                            .testTag("kotensor_base_chat_not_loaded_card"),
                        colors = CardDefaults.cardColors(containerColor = Color(0xCC0D1426)),
                        border = BorderStroke(1.dp, CyberNeonPurple.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Memory,
                                contentDescription = null,
                                tint = CyberNeonPurple,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "Base Model (pretrained_model.bin) belum dimuat",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("kotensor_base_chat_not_loaded_text")
                            )
                            val pretrainedExists = KotensorHelper.getPretrainedModelFile(context).let {
                                it.exists() && it.length() > 0L
                            }
                            if (pretrainedExists) {
                                Button(
                                    onClick = {
                                        coroutineScope.launch {
                                            KotensorRepository.loadBaseModel(context)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyberNeonPurple,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("kotensor_base_load_button")
                                ) {
                                    Text("Muat Base Model", fontWeight = FontWeight.Bold)
                                }
                            }
                            Button(
                                onClick = onOpenTrainer,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyberNeonCyan,
                                    contentColor = Color(0xFF050814)
                                ),
                                modifier = Modifier.testTag("kotensor_base_go_to_trainer_button")
                            ) {
                                Text("Buka Kotensor Trainer", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else if (messages.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Kotensor Base Model Siap",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = CyberNeonPurple
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Menggunakan model Pre-training (${repoState.loadedBaseModelLabel ?: "pretrained_model.bin"}) dengan BPE Tokenizer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("kotensor_base_chat_messages_list"),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
                            ) {
                                Card(
                                    modifier = Modifier.widthIn(max = 320.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (msg.isUser) Color(0xEE2B1654) else Color(0xEE0E1830)
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (msg.isUser) CyberNeonPurple.copy(alpha = 0.7f) else CyberBorderCyan
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = if (msg.isUser) "Anda" else "Kotensor Base AI",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (msg.isUser) CyberNeonAmber else CyberNeonPurple
                                        )
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White
                                        )
                                        msg.stats?.let { st ->
                                            Text(
                                                text = st,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = Color.White.copy(alpha = 0.55f)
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
