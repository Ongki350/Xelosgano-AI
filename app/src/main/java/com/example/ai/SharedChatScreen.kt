package com.example.ai

import android.widget.Toast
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedChatScreen(
    llamaViewModel: LlamaViewModel,
    sharedChatViewModel: SharedChatViewModel = viewModel(),
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val messages by sharedChatViewModel.messages.collectAsStateWithLifecycle()
    val isSending by sharedChatViewModel.isSending.collectAsStateWithLifecycle()
    val errorText by sharedChatViewModel.error.collectAsStateWithLifecycle()
    val llamaState by llamaViewModel.uiState.collectAsStateWithLifecycle()

    val isWebServerRunning by WebChatServer.isRunning.collectAsStateWithLifecycle()
    val webServerUrl by WebChatServer.serverUrl.collectAsStateWithLifecycle()
    var isTogglingServer by remember { mutableStateOf(false) }

    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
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
            modifier = Modifier.testTag("shared_chat_screen_scaffold"),
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("shared_chat_back_button")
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
                                text = "Shared Room",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = Color.White
                            )
                            val modelReady = llamaState.isModelLoaded || ModelHandleHolder.handle != 0L
                            Text(
                                text = if (modelReady) "Model Siap • ${messages.size} pesan" else "Model Belum Dimuat • ${messages.size} pesan",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (modelReady) CyberNeonGreen else CyberNeonAmber
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                sharedChatViewModel.clearRoom()
                                Toast.makeText(context, "Shared Room dibersihkan", Toast.LENGTH_SHORT).show()
                            },
                            enabled = messages.isNotEmpty() && !isSending,
                            modifier = Modifier.testTag("shared_chat_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Hapus semua pesan grup",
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

                    errorText?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                                .testTag("shared_chat_error_text")
                        )
                    }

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
                            placeholder = {
                                Text(
                                    text = "Kirim pesan ke Shared Room...",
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
                                .testTag("shared_chat_input")
                        )

                        Surface(
                            onClick = {
                                val textToSend = inputText.trim()
                                if (textToSend.isNotEmpty() && !isSending) {
                                    inputText = ""
                                    sharedChatViewModel.sendMessage("Anda", textToSend, llamaViewModel)
                                }
                            },
                            enabled = inputText.isNotBlank() && !isSending,
                            shape = RoundedCornerShape(14.dp),
                            color = if (inputText.isNotBlank() && !isSending) CyberNeonCyan else Color(0xFF1E293B),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("shared_chat_send_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isSending) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = CyberNeonCyan
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Kirim pesan",
                                        tint = if (inputText.isNotBlank()) Color(0xFF050814) else Color.Gray
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Status Web Server Banner
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xCC111C38),
                    border = BorderStroke(
                        1.dp,
                        if (isWebServerRunning) CyberNeonGreen.copy(alpha = 0.6f) else CyberBorderCyan
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isWebServerRunning) "Web Server Aktif (Port 8080)" else "Web Server Nonaktif",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isWebServerRunning) CyberNeonGreen else Color.White
                            )
                            Text(
                                text = if (isWebServerRunning && webServerUrl.isNotBlank())
                                    "Teman di WiFi bisa buka: $webServerUrl"
                                else
                                    "Aktifkan agar teman di browser WiFi ikut chat di grup ini.",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = Color.White.copy(alpha = 0.75f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = isWebServerRunning,
                            enabled = !isTogglingServer,
                            onCheckedChange = { enable ->
                                isTogglingServer = true
                                coroutineScope.launch {
                                    if (enable) {
                                        val ok = withContext(Dispatchers.IO) {
                                            WebChatServer.start(context) { prompt ->
                                                llamaViewModel.generateForWeb(prompt)
                                            }
                                        }
                                        isTogglingServer = false
                                        if (ok) {
                                            Toast.makeText(
                                                context,
                                                "Web Server aktif di ${WebChatServer.serverUrl.value}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            Toast.makeText(
                                                context,
                                                WebChatServer.lastError.value ?: "Gagal memulai Web Server",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    } else {
                                        withContext(Dispatchers.IO) {
                                            WebChatServer.stop()
                                        }
                                        isTogglingServer = false
                                    }
                                }
                            },
                            modifier = Modifier.testTag("shared_room_web_server_switch")
                        )
                    }
                }

                if (messages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Groups,
                                contentDescription = null,
                                tint = CyberNeonCyan.copy(alpha = 0.6f),
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Shared Chat Room kosong.\nKirim pesan dari aplikasi ini atau dari browser teman di jaringan WiFi yang sama.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.75f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("shared_chat_empty_text")
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("shared_chat_messages_list"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(messages) { msg ->
                            SharedMessageBubble(msg = msg)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SharedMessageBubble(msg: SharedMessage) {
    val isLocalUser = !msg.isAi && msg.sender.equals("Anda", ignoreCase = true)
    val alignment = if (isLocalUser) Alignment.End else Alignment.Start
    val containerColor = when {
        msg.isAi -> Color(0xEE0E1830)
        isLocalUser -> Color(0xEE0E3A5C)
        else -> Color(0xEE241335)
    }
    val borderColor = when {
        msg.isAi -> CyberBorderCyan
        isLocalUser -> CyberNeonCyan.copy(alpha = 0.6f)
        else -> CyberBorderMagenta
    }
    val senderColor = when {
        msg.isAi -> CyberNeonCyan
        isLocalUser -> CyberNeonGreen
        else -> CyberNeonMagenta
    }
    val timeStr = remember(msg.timestamp) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp))
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .heightIn(min = 40.dp),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = containerColor),
            border = BorderStroke(1.dp, borderColor)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (msg.isAi) "🤖 ${msg.sender}" else msg.sender,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = senderColor
                    )
                    Text(
                        text = timeStr,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White.copy(alpha = 0.55f)
                    )
                }
                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )
            }
        }
    }
}
