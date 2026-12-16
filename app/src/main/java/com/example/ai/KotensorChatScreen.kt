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
import androidx.compose.foundation.layout.width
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

private data class KotensorChatMsg(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val stats: String? = null
)

private val CHATML_TAG_FILTER_REGEX = Regex(
    """<\|im_start\|>\s*(?:assistant|user|system)?\s*|<\|im_end\|>|<\|user\|>|<\|assistant\|>|<\|system\|>|<unk>"""
)

private fun buildChatMlPrompt(userMessage: String): String {
    return buildString {
        append(GlosganoBPETokenizer.IM_START_TOKEN)
        append("user\n")
        append(userMessage)
        append(GlosganoBPETokenizer.IM_END_TOKEN)
        append('\n')
        append(GlosganoBPETokenizer.IM_START_TOKEN)
        append("assistant\n")
    }
}

private fun sanitizeChatMlOutput(raw: String): String {
    if (raw.isEmpty()) return ""
    val endIdx = raw.indexOf(GlosganoBPETokenizer.IM_END_TOKEN)
    val relevant = if (endIdx >= 0) {
        val beforeEnd = raw.substring(0, endIdx)
        val cleanedPrefix = CHATML_TAG_FILTER_REGEX.replace(beforeEnd, "").trim()
        if (cleanedPrefix.isNotEmpty()) return cleanedPrefix
        raw
    } else {
        raw
    }
    return CHATML_TAG_FILTER_REGEX.replace(relevant, "").trim()
}

private fun shouldStopOnImEnd(raw: String): Boolean {
    val endIdx = raw.indexOf(GlosganoBPETokenizer.IM_END_TOKEN)
    if (endIdx < 0) return false
    val beforeEnd = raw.substring(0, endIdx)
    return CHATML_TAG_FILTER_REGEX.replace(beforeEnd, "").trim().isNotEmpty()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KotensorChatScreen(
    onBack: () -> Unit,
    onOpenTrainer: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val repoState by KotensorRepository.state.collectAsStateWithLifecycle()
    val modelReady = repoState.isModelLoaded &&
        (KotensorRepository.loadedModel != null || KotensorRepository.loadedSupraModel != null) &&
        KotensorRepository.loadedTokenizer != null

    LaunchedEffect(Unit) {
        if (!KotensorRepository.isModelLoaded && !KotensorRepository.isTraining) {
            val finetunedFile = KotensorHelper.getFineTunedModelFile(context)
            val pretrainedFile = KotensorHelper.getPretrainedModelFile(context)
            if ((finetunedFile.exists() && finetunedFile.length() > 0L) ||
                (pretrainedFile.exists() && pretrainedFile.length() > 0L)
            ) {
                KotensorRepository.loadModel(context)
            }
        }
    }

    val coroutineScope = rememberCoroutineScope()
    val messages = remember { mutableStateListOf<KotensorChatMsg>() }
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

    fun sendKotensorPrompt(prompt: String) {
        val model = KotensorRepository.loadedModel
        val supraModel = KotensorRepository.loadedSupraModel
        val tokenizer = KotensorRepository.loadedTokenizer ?: return
        if (model == null && supraModel == null) return
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() || isGenerating) return

        val now = System.currentTimeMillis()
        messages.add(KotensorChatMsg(id = now, isUser = true, text = trimmed))
        val aiId = now + 1L
        messages.add(KotensorChatMsg(id = aiId, isUser = false, text = "..."))
        isGenerating = true

        val chatMlPrompt = buildChatMlPrompt(trimmed)

        coroutineScope.launch {
            try {
                if (supraModel != null) {
                    val session = SupraStreamingSession(supraModel, tokenizer)
                    activeSupraSession = session
                    val finalState = withContext(Dispatchers.IO) {
                        session.stream(chatMlPrompt, maxTokens = 160) { genState ->
                            val raw = genState.generatedText
                            if (shouldStopOnImEnd(raw)) {
                                session.cancel()
                            }
                            val updatedText = sanitizeChatMlOutput(raw).ifEmpty { "..." }
                            val statsLabel = if (genState.tokensGenerated > 0) {
                                "${genState.tokensGenerated} tok • %.1f tok/s".format(genState.tokensPerSecond)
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
                        val cleanedFinal = sanitizeChatMlOutput(finalState.generatedText)
                        messages[idx] = messages[idx].copy(
                            text = cleanedFinal.ifBlank { "(Model tidak menghasilkan teks)" },
                            stats = "${finalState.tokensGenerated} tok • %.1f tok/s".format(finalState.tokensPerSecond)
                        )
                    }
                } else if (model != null) {
                    val session = StreamingSession(model, tokenizer)
                    activeSession = session
                    val finalState = withContext(Dispatchers.IO) {
                        session.stream(chatMlPrompt, maxTokens = 256) { genState: GenerationState ->
                            val raw = genState.generatedText
                            if (shouldStopOnImEnd(raw)) {
                                session.cancel()
                            }
                            val updatedText = sanitizeChatMlOutput(raw).ifEmpty { "..." }
                            val statsLabel = if (genState.tokensGenerated > 0) {
                                "${genState.tokensGenerated} tok • %.1f tok/s".format(genState.tokensPerSecond)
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
                        val cleanedFinal = sanitizeChatMlOutput(finalState.generatedText)
                        messages[idx] = messages[idx].copy(
                            text = cleanedFinal.ifBlank { "(Model tidak menghasilkan teks)" },
                            stats = "${finalState.tokensGenerated} tok • %.1f tok/s".format(finalState.tokensPerSecond)
                        )
                    }
                }
            } catch (t: Throwable) {
                val idx = messages.indexOfFirst { it.id == aiId }
                if (idx >= 0) {
                    messages[idx] = messages[idx].copy(
                        text = "Error Kotensor: ${t.message}"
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
            modifier = Modifier.testTag("kotensor_chat_scaffold"),
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("kotensor_chat_back_button")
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
                                text = "Kotensor Chat",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = Color.White
                            )
                            Text(
                                text = if (modelReady) "Model Kotensor Siap" else "Model Belum Dimuat",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (modelReady) CyberNeonGreen else CyberNeonAmber,
                                modifier = Modifier.testTag("kotensor_chat_model_status")
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { messages.clear() },
                            enabled = messages.isNotEmpty() && !isGenerating,
                            modifier = Modifier.testTag("kotensor_chat_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Hapus riwayat Kotensor Chat",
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
                    HorizontalDivider(color = Color(0x3300F0FF), thickness = 1.dp)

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
                                    text = if (modelReady) "Tanya model fine-tuned Kotensor..." else "Model belum dimuat",
                                    color = Color.White.copy(alpha = 0.5f)
                                )
                            },
                            maxLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = CyberNeonCyan,
                                unfocusedBorderColor = CyberBorderCyan,
                                cursorColor = CyberNeonCyan
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("kotensor_chat_input")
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
                                    .testTag("kotensor_chat_stop_button")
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
                                        sendKotensorPrompt(prompt)
                                    }
                                },
                                enabled = modelReady && inputText.isNotBlank(),
                                shape = RoundedCornerShape(14.dp),
                                color = if (modelReady && inputText.isNotBlank()) CyberNeonCyan else Color(0xFF1E293B),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("kotensor_chat_send_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Kirim pesan",
                                        tint = if (modelReady && inputText.isNotBlank()) Color(0xFF050814) else Color.Gray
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
                            .testTag("kotensor_chat_not_loaded_card"),
                        colors = CardDefaults.cardColors(containerColor = Color(0xCC0D1426)),
                        border = BorderStroke(1.dp, CyberBorderMagenta),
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
                                tint = CyberNeonMagenta,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "Muat model fine-tuning terlebih dahulu di Kotensor Trainer",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("kotensor_chat_not_loaded_text")
                            )
                            Button(
                                onClick = onOpenTrainer,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyberNeonCyan,
                                    contentColor = Color(0xFF050814)
                                ),
                                modifier = Modifier.testTag("kotensor_go_to_trainer_button")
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
                            text = "Kotensor StreamingSession Siap",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = CyberNeonCyan
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Mulai chat menggunakan model pure-Kotlin Kotensor (${repoState.loadedModelLabel ?: "Loaded"}).",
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
                            .testTag("kotensor_chat_messages_list"),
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
                                        containerColor = if (msg.isUser) Color(0xEE0E3A5C) else Color(0xEE0E1830)
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (msg.isUser) CyberNeonCyan.copy(alpha = 0.6f) else CyberBorderCyan
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = if (msg.isUser) "Anda" else "Kotensor AI",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (msg.isUser) CyberNeonGreen else CyberNeonCyan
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
