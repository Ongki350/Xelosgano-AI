package com.example.ai

import com.example.R
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.activity.compose.BackHandler
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.foundation.isSystemInDarkTheme
import com.example.ai.ui.theme.AgentCommandArgsText
import com.example.ai.ui.theme.AgentCommandBorder
import com.example.ai.ui.theme.AgentCommandContainer
import com.example.ai.ui.theme.AgentCommandHeader
import com.example.ai.ui.theme.AgentCommandOutputContainer
import com.example.ai.ui.theme.AgentCommandOutputText
import com.example.ai.ui.theme.AgentThinkingBorder
import com.example.ai.ui.theme.AgentThinkingContainer
import com.example.ai.ui.theme.AgentThinkingHeader
import com.example.ai.ui.theme.AgentThinkingText
import com.example.ai.ui.theme.AppTheme
import com.example.ai.ui.theme.DarkColorScheme
import com.example.ai.games.GodotBridgeScreen
import com.example.ai.minecraft.MinecraftBridgeScreen
import com.example.ai.minecraft090.Minecraft090Screen
import com.example.ai.minecraft120.Minecraft120Screen
import com.example.ai.kotensor.otaktiru.OtakTiruScreen
import com.example.ai.linux.LinuxTerminalScreen
import com.example.ai.ui.ZipFolderScreen
import com.example.ai.ui.theme.LightColorScheme

internal val OfflineAiColorScheme = DarkColorScheme

class MainActivity : ComponentActivity() {

    private var initialRouteState by mutableStateOf("chat_list")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        BackgroundManager.ensureInitialized(this)
        OfflineWebRepository.init(this)

        val newChat = intent?.getBooleanExtra("new_chat", false) ?: false
        val openChat = intent?.getBooleanExtra("open_chat", false) ?: false
        val targetSessionId = intent?.getStringExtra("session_id")

        initialRouteState = when {
            newChat -> "chat_detail/new"
            openChat && !targetSessionId.isNullOrBlank() -> "chat_detail/$targetSessionId"
            else -> "chat_list"
        }

        setContent {
            val context = LocalContext.current
            var currentAppTheme by remember { mutableStateOf(SettingsRepository.getAppTheme(context)) }
            val isSystemDark = isSystemInDarkTheme()
            val useDarkTheme = when (currentAppTheme) {
                1 -> false
                2 -> true
                else -> isSystemDark
            }

            AppTheme(darkTheme = useDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    OfflineAiApp(
                        initialRoute = initialRouteState,
                        onThemeChanged = { newTheme ->
                            currentAppTheme = newTheme
                        }
                    )
                }
            }
        }
        setTheme(R.style.Theme_Glosgano)

        // Start Ktor Remote Control Server (hosting viewer.html and /tap endpoint)
        try {
            RemoteControlServer.getInstance(this).start()
        } catch (e: Exception) {
            android.util.Log.e("MainActivity", "Failed to start RemoteControlServer", e)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newChat = intent.getBooleanExtra("new_chat", false)
        val openChat = intent.getBooleanExtra("open_chat", false)
        val targetSessionId = intent.getStringExtra("session_id")
        initialRouteState = when {
            newChat -> "chat_detail/new"
            openChat && !targetSessionId.isNullOrBlank() -> "chat_detail/$targetSessionId"
            else -> "chat_list"
        }
    }
}

@Composable
fun OfflineAiApp(
    initialRoute: String = "chat_list",
    onThemeChanged: (Int) -> Unit = {},
    llamaViewModel: LlamaViewModel = viewModel(),
    chatViewModel: ChatViewModel = viewModel()
) {
    val navController = rememberNavController()
    val llamaState by llamaViewModel.uiState.collectAsStateWithLifecycle()
    val listState by chatViewModel.listState.collectAsStateWithLifecycle()
    val detailState by chatViewModel.detailState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showModelDialog by rememberSaveable { mutableStateOf(false) }
    var showAdvancedSettingsDialog by rememberSaveable { mutableStateOf(false) }
    var currentSettings by remember { mutableStateOf(SettingsRepository.load(context)) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            llamaViewModel.importModel(uri)
        }
    }

    val modelBPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            llamaViewModel.importModelB(uri)
        }
    }

    val ruleBasedPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            llamaViewModel.loadRuleBased(uri)
        }
    }

    val mmprojPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            llamaViewModel.importMmproj(uri)
        }
    }

    LaunchedEffect(detailState.isDebating) {
        if (!detailState.isDebating) {
            llamaViewModel.syncHandlesFromHolder()
        }
    }

    NavHost(
        navController = navController,
        startDestination = initialRoute
    ) {
        composable("chat_list") {
            BackHandler {
                if (!navController.popBackStack()) {
                    val activity = context as? ComponentActivity
                    activity?.moveTaskToBack(true)
                }
            }

            LaunchedEffect(Unit) {
                chatViewModel.loadSessions()
            }

            ChatListScreen(
                listState = listState,
                llamaState = llamaState,
                onOpenModelDialog = { showModelDialog = true },
                onOpenAdvancedSettings = {
                    currentSettings = SettingsRepository.load(context)
                    showAdvancedSettingsDialog = true
                },
                onOpenSharedRoom = {
                    navController.navigate("shared_chat_room")
                },
                onOpenAbout = {
                    navController.navigate("about")
                },
                onOpenGameStudio = {
                    navController.navigate("game_studio")
                },
                onOpenBlockWorld = {
                    navController.navigate("block_world")
                },
                onOpenGodotBridge = {
                    navController.navigate("godot_bridge")
                },
                onOpenMinecraftBridge = {
                    navController.navigate("minecraft_bridge")
                },
                onOpenMinecraft090Bridge = {
                    navController.navigate("minecraft_090_bridge")
                },
                onOpenMinecraft120Bridge = {
                    navController.navigate("minecraft_120_bridge")
                },
                onOpenLinuxTerminal = {
                    navController.navigate("linux_terminal")
                },
                onOpenOtakTiru = {
                    navController.navigate("otak_tiru")
                },
                onOpenOfflineWeb = {
                    navController.navigate("offline_web")
                },
                onOpenZipFolderTools = {
                    navController.navigate("zip_folder_tools")
                },
                onOpenAgentMemory = {
                    navController.navigate("agent_memory")
                },
                onSetExecutionMode = { mode ->
                    chatViewModel.setExecutionMode(mode)
                },
                onSetProfile = { profile ->
                    chatViewModel.setProfile(profile)
                },
                onCreateNewSession = {
                    val newId = chatViewModel.createNewSession()
                    chatViewModel.openSession(newId)
                    navController.navigate("chat_detail/$newId")
                },
                onOpenSession = { sessionId ->
                    chatViewModel.openSession(sessionId)
                    navController.navigate("chat_detail/$sessionId")
                },
                onRenameSession = { sessionId, newTitle ->
                    chatViewModel.renameSession(sessionId, newTitle)
                },
                onDeleteSession = { sessionId ->
                    chatViewModel.deleteSession(sessionId)
                },
                onSessionsChanged = {
                    chatViewModel.loadSessions()
                }
            )
        }

        composable("chat_detail/new") {
            LaunchedEffect(Unit) {
                val newId = chatViewModel.createNewSession()
                chatViewModel.openSession(newId)
                navController.navigate("chat_detail/$newId") {
                    popUpTo("chat_detail/new") { inclusive = true }
                }
            }
        }

        composable(
            route = "chat_detail/{sessionId}",
            arguments = listOf(navArgument("sessionId") { type = NavType.StringType })
        ) { backStackEntry ->
            val sessionId = backStackEntry.arguments?.getString("sessionId") ?: return@composable

            // Ketika di ChatDetailScreen, tekan back kembali ke ChatListScreen
            BackHandler {
                navController.popBackStack()
            }

            LaunchedEffect(sessionId) {
                chatViewModel.openSession(sessionId)
            }

            ChatDetailScreen(
                sessionId = sessionId,
                viewModel = chatViewModel,
                llamaViewModel = llamaViewModel,
                detailState = detailState,
                llamaState = llamaState,
                onBack = { navController.popBackStack() },
                onOpenModelDialog = { showModelDialog = true },
                onOpenAdvancedSettings = {
                    currentSettings = SettingsRepository.load(context)
                    showAdvancedSettingsDialog = true
                },
                onThemeChanged = onThemeChanged,
                onSendMessage = { text ->
                    chatViewModel.sendMessage(sessionId, text)
                },
                onDismissError = {
                    chatViewModel.clearDetailError()
                },
                onOpenBlockWorld = {
                    navController.navigate("block_world")
                },
                onOpenGodotBridge = {
                    navController.navigate("godot_bridge")
                },
                onOpenMinecraftBridge = {
                    navController.navigate("minecraft_bridge")
                },
                onOpenMinecraft090Bridge = {
                    navController.navigate("minecraft_090_bridge")
                },
                onOpenMinecraft120Bridge = {
                    navController.navigate("minecraft_120_bridge")
                },
                onOpenLinuxTerminal = {
                    navController.navigate("linux_terminal")
                },
                onOpenOtakTiru = {
                    navController.navigate("otak_tiru")
                },
                onOpenOfflineWeb = {
                    navController.navigate("offline_web")
                },
                onOpenZipFolderTools = {
                    navController.navigate("zip_folder_tools")
                }
            )
        }

        composable("shared_chat_room") {
            SharedChatScreen(
                llamaViewModel = llamaViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable("about") {
            AboutScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable("kotensor_trainer") {
            KotensorTrainerScreen(
                onBack = { navController.popBackStack() },
                onOpenKotensorChat = { navController.navigate("kotensor_chat") },
                onOpenKotensorBaseChat = { navController.navigate("kotensor_base_chat") }
            )
        }

        composable("kotensor_chat") {
            KotensorChatScreen(
                onBack = { navController.popBackStack() },
                onOpenTrainer = { navController.navigate("kotensor_trainer") }
            )
        }

        composable("kotensor_base_chat") {
            KotensorBaseChatScreen(
                onBack = { navController.popBackStack() },
                onOpenTrainer = { navController.navigate("kotensor_trainer") }
            )
        }

        composable("game_studio") {
            GameStudioScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable("agent_memory") {
            AgentMemoryScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable("block_world") {
            BlockWorldScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable("godot_bridge") {
            GodotBridgeScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable("minecraft_bridge") {
            MinecraftBridgeScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable("minecraft_090_bridge") {
            Minecraft090Screen(
                onBack = { navController.popBackStack() }
            )
        }

        composable("minecraft_120_bridge") {
            Minecraft120Screen(
                onBack = { navController.popBackStack() },
                onOpenOtakTiru = { navController.navigate("otak_tiru") }
            )
        }

        composable("otak_tiru") {
            OtakTiruScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable("linux_terminal") {
            LinuxTerminalScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable("offline_web") {
            OfflineWebScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable("zip_folder_tools") {
            ZipFolderScreen(
                onBack = { navController.popBackStack() }
            )
        }
    }

    if (showModelDialog) {
        ModelSettingsDialog(
            llamaState = llamaState,
            isDebating = detailState.isDebating,
            debateRounds = detailState.debateRounds,
            debateProgress = detailState.debateProgress,
            debateSystemPromptA = detailState.debateSystemPromptA,
            debateSystemPromptB = detailState.debateSystemPromptB,
            onDebateRoundsChange = { rounds -> chatViewModel.setDebateRounds(rounds) },
            onDebateSystemPromptAChange = { prompt -> chatViewModel.setDebateSystemPromptA(prompt) },
            onDebateSystemPromptBChange = { prompt -> chatViewModel.setDebateSystemPromptB(prompt) },
            onDismiss = { showModelDialog = false },
            onPickFile = {
                filePickerLauncher.launch(
                    arrayOf(
                        "application/octet-stream",
                        "application/x-gguf",
                        "*/*"
                    )
                )
            },
            onPickModelB = {
                modelBPickerLauncher.launch(
                    arrayOf(
                        "application/octet-stream",
                        "application/x-gguf",
                        "*/*"
                    )
                )
            },
            onPickRuleBased = {
                ruleBasedPickerLauncher.launch(
                    arrayOf(
                        "application/octet-stream",
                        "application/x-gguf",
                        "text/plain",
                        "*/*"
                    )
                )
            },
            onPickMmproj = {
                mmprojPickerLauncher.launch("*/*")
            },
            onLoadModel = { llamaViewModel.loadModel() },
            onLoadModelB = { modelBPath ->
                llamaViewModel.loadModelB(modelBPath)
            },
            onLoadRuleBased = { llamaViewModel.loadRuleBasedFromInternal() },
            onLoadVisionModel = { modelPath, mmprojPath ->
                llamaViewModel.loadVisionModel(modelPath, mmprojPath)
            },
            onFreeModel = { llamaViewModel.freeModel() },
            onFreeModelB = { llamaViewModel.freeModelB() },
            onFreeRuleBased = { llamaViewModel.freeRuleBased() },
            onFreeVisionModel = { llamaViewModel.freeVisionModel() },
            onClearModel = { llamaViewModel.clearModel() },
            onStartDebate = { topic ->
                val trimmedTopic = topic.trim()
                val hasModelA = ModelRepository.getModelFile(context) != null
                val hasModelB = ModelRepository.getModelBFile(context) != null
                when {
                    !hasModelA -> {
                        Toast.makeText(context, "Pilih Model A (.gguf) terlebih dahulu.", Toast.LENGTH_SHORT).show()
                    }
                    !hasModelB -> {
                        Toast.makeText(context, "Pilih Model B (.gguf) terlebih dahulu.", Toast.LENGTH_SHORT).show()
                    }
                    trimmedTopic.isEmpty() -> {
                        Toast.makeText(context, "Masukkan topik debat terlebih dahulu.", Toast.LENGTH_SHORT).show()
                    }
                    detailState.debateSystemPromptA.isBlank() || detailState.debateSystemPromptB.isBlank() -> {
                        Toast.makeText(context, "Isi Persona AI A dan AI B terlebih dahulu.", Toast.LENGTH_SHORT).show()
                    }
                    else -> {
                        val currentRoute = navController.currentBackStackEntry?.destination?.route
                        if (currentRoute == "chat_detail/{sessionId}") {
                            showModelDialog = false
                            chatViewModel.startDebate(trimmedTopic)
                        } else {
                            val newSessionId = chatViewModel.createNewSession()
                            showModelDialog = false
                            chatViewModel.startDebate(trimmedTopic)
                            navController.navigate("chat_detail/$newSessionId")
                        }
                    }
                }
            },
            onOpenAdvancedSettings = {
                showModelDialog = false
                currentSettings = SettingsRepository.load(context)
                showAdvancedSettingsDialog = true
            }
        )
    }

    if (showAdvancedSettingsDialog) {
        AdvancedSettingsDialog(
            settings = currentSettings,
            llamaViewModel = llamaViewModel,
            onSettingsChange = { updated ->
                currentSettings = updated
                SettingsRepository.save(context, updated)
                SettingsRepository.saveAgentPrompt(context, updated.agentSystemPrompt)
                SettingsRepository.saveToolCallFormat(context, updated.toolCallFormat)
                onThemeChanged(updated.appTheme)
                showAdvancedSettingsDialog = false
                Toast.makeText(context, "Pengaturan lanjutan disimpan", Toast.LENGTH_SHORT).show()
            },
            onThemePreviewChange = { previewTheme ->
                onThemeChanged(previewTheme)
            },
            onDismiss = {
                onThemeChanged(currentSettings.appTheme)
                chatViewModel.refreshAvailableKitabs()
                showAdvancedSettingsDialog = false
            },
            onReset = {
                val defaults = SettingsRepository.reset(context)
                currentSettings = defaults
                onThemeChanged(defaults.appTheme)
                Toast.makeText(context, "Pengaturan dikembalikan ke default", Toast.LENGTH_SHORT)
                    .show()
            },
            onOpenKotensorTrainer = {
                showAdvancedSettingsDialog = false
                navController.navigate("kotensor_trainer")
            },
            onOpenKotensorChat = {
                showAdvancedSettingsDialog = false
                navController.navigate("kotensor_chat")
            },
            onOpenGameStudio = {
                showAdvancedSettingsDialog = false
                navController.navigate("game_studio")
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatListScreen(
    listState: ChatListState,
    llamaState: UiState,
    onOpenModelDialog: () -> Unit,
    onOpenAdvancedSettings: () -> Unit,
    onOpenSharedRoom: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenGameStudio: () -> Unit = {},
    onOpenBlockWorld: () -> Unit = {},
    onOpenGodotBridge: () -> Unit = {},
    onOpenMinecraftBridge: () -> Unit = {},
    onOpenMinecraft090Bridge: () -> Unit = {},
    onOpenMinecraft120Bridge: () -> Unit = {},
    onOpenLinuxTerminal: () -> Unit = {},
    onOpenOtakTiru: () -> Unit = {},
    onOpenOfflineWeb: () -> Unit = {},
    onOpenZipFolderTools: () -> Unit = {},
    onOpenAgentMemory: () -> Unit = {},
    onSetExecutionMode: (String) -> Unit = {},
    onSetProfile: (String) -> Unit = {},
    onCreateNewSession: () -> Unit,
    onOpenSession: (String) -> Unit,
    onRenameSession: (String, String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onSessionsChanged: suspend () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedSessionForOptions by remember { mutableStateOf<ChatSession?>(null) }
    var sessionToRename by remember { mutableStateOf<ChatSession?>(null) }
    var sessionToDelete by remember { mutableStateOf<ChatSession?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }

    val bgDrawableId = remember {
        val resId = context.resources.getIdentifier("img_cyber_space_bg", "drawable", context.packageName)
        if (resId != 0) resId else null
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        if (bgDrawableId != null) {
            Image(
                painter = painterResource(id = bgDrawableId),
                contentDescription = "Cosmic Space Background",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        // Overlay gelap transparan (hitam dengan alpha 0.5)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
        )

        Scaffold(
            modifier = Modifier.testTag("chat_list_scaffold"),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState)
            },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CyberCardBg,
                    border = BorderStroke(1.dp, CyberBorderCyan),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .widthIn(max = 330.dp)
                        .testTag("execution_mode_selector_card")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Code,
                                contentDescription = null,
                                tint = CyberNeonCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = LanguageManager.getString(context, "shell_exec_mode"),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                ),
                                color = CyberNeonCyan
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = listState.selectedExecutionMode == "CUSTOM",
                                onClick = { onSetExecutionMode("CUSTOM") },
                                label = {
                                    Text(
                                        text = LanguageManager.getString(context, "shell_custom"),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyberNeonCyan.copy(alpha = 0.25f),
                                    selectedLabelColor = CyberNeonCyan,
                                    containerColor = Color(0x33070B14),
                                    labelColor = Color.White.copy(alpha = 0.75f)
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = listState.selectedExecutionMode == "CUSTOM",
                                    borderColor = if (listState.selectedExecutionMode == "CUSTOM") CyberNeonCyan else Color(0x3300F0FF)
                                ),
                                modifier = Modifier.testTag("mode_chip_custom")
                            )
                            FilterChip(
                                selected = listState.selectedExecutionMode == "NATIVE",
                                onClick = { onSetExecutionMode("NATIVE") },
                                label = {
                                    Text(
                                        text = LanguageManager.getString(context, "shell_android"),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyberNeonMagenta.copy(alpha = 0.25f),
                                    selectedLabelColor = CyberNeonMagenta,
                                    containerColor = Color(0x33070B14),
                                    labelColor = Color.White.copy(alpha = 0.75f)
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = listState.selectedExecutionMode == "NATIVE",
                                    borderColor = if (listState.selectedExecutionMode == "NATIVE") CyberNeonMagenta else Color(0x33FF007F)
                                ),
                                modifier = Modifier.testTag("mode_chip_native")
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (listState.selectedExecutionMode == "CUSTOM") {
                                LanguageManager.getString(context, "shell_custom_desc")
                            } else {
                                LanguageManager.getString(context, "shell_native_desc")
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = Color.White.copy(alpha = 0.75f)
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = Color(0x3300F0FF)
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = LanguageManager.getString(context, "profile_command"),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                ),
                                color = CyberNeonMagenta
                            )
                            Text(
                                text = "${listState.activeProfileTemplateCount} template",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = CyberNeonAmber
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.testTag("profile_selector_row")
                        ) {
                            items(listState.availableProfiles) { profile ->
                                val isSelected = listState.selectedProfile.equals(profile, ignoreCase = true)
                                val icon = when (profile.lowercase()) {
                                    "whatsapp" -> "💬"
                                    "facebook" -> "👥"
                                    else -> "📁"
                                }
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { onSetProfile(profile) },
                                    label = {
                                        Text(
                                            text = "$icon ${profile.replaceFirstChar { it.uppercase() }}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyberNeonMagenta.copy(alpha = 0.25f),
                                        selectedLabelColor = CyberNeonMagenta,
                                        containerColor = Color(0x33070B14),
                                        labelColor = Color.White.copy(alpha = 0.7f)
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = if (isSelected) CyberNeonMagenta else Color(0x33FF007F)
                                    ),
                                    modifier = Modifier.testTag("profile_chip_$profile")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Dictionary: ${listState.activeProfileTemplateCount} template dari profile ${listState.selectedProfile}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.testTag("profile_template_count_info")
                        )
                    }
                }

                // Tombol "+ Chat Baru" dengan Gradient Cyberpunk Cyan-Magenta dan efek Glow
                Surface(
                    onClick = onCreateNewSession,
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.5.dp, CyberNeonCyan),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.horizontalGradient(listOf(CyberNeonCyan, CyberNeonMagenta))
                        )
                        .testTag("fab_new_chat")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = LanguageManager.getString(context, "chat_new"),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.5.sp
                            ),
                            color = Color.White
                        )
                    }
                }
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .testTag("app_title_row")
                    ) {
                        Text(
                            text = LanguageManager.getString(context, "app_name"),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.5.sp
                            ),
                            color = Color.White
                        )
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (llamaState.isModelLoaded) CyberNeonGreen
                                    else Color(0xFF64748B)
                                )
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("top_bar_more_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Menu lainnya",
                                tint = CyberNeonCyan
                            )
                        }

                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            modifier = Modifier.testTag("top_bar_dropdown_menu")
                        ) {
                            DropdownMenuItem(
                                text = { Text("Pengaturan Model") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenModelDialog()
                                },
                                modifier = Modifier.testTag("menu_item_model_settings")
                            )
                            DropdownMenuItem(
                                text = { Text("Pengaturan Lanjutan") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Description,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenAdvancedSettings()
                                },
                                modifier = Modifier.testTag("menu_item_advanced_settings")
                            )
                            DropdownMenuItem(
                                text = { Text("Shared Room") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Groups,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenSharedRoom()
                                },
                                modifier = Modifier.testTag("menu_item_shared_room")
                            )
                            DropdownMenuItem(
                                text = { Text("Game Studio") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.SportsEsports,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenGameStudio()
                                },
                                modifier = Modifier.testTag("menu_item_game_studio")
                            )
                            DropdownMenuItem(
                                text = { Text("Block World (Steve)") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.SportsEsports,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenBlockWorld()
                                },
                                modifier = Modifier.testTag("menu_item_block_world")
                            )
                            DropdownMenuItem(
                                text = { Text("Xelosgano Craft (Godot Bridge)") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Cable,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenGodotBridge()
                                },
                                modifier = Modifier.testTag("menu_item_godot_bridge")
                            )
                            DropdownMenuItem(
                                text = { Text("Minecraft PE 0.6.1 Bridge") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.SportsEsports,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenMinecraftBridge()
                                },
                                modifier = Modifier.testTag("menu_item_minecraft_bridge")
                            )
                            DropdownMenuItem(
                                text = { Text("Minecraft PE 0.9.0 Bridge") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.SportsEsports,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenMinecraft090Bridge()
                                },
                                modifier = Modifier.testTag("menu_item_minecraft_090_bridge")
                            )
                            DropdownMenuItem(
                                text = { Text("Minecraft PE 1.2.0 Bridge") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.SportsEsports,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenMinecraft120Bridge()
                                },
                                modifier = Modifier.testTag("menu_item_minecraft_120_bridge")
                            )
                            DropdownMenuItem(
                                text = { Text("Linux Sandbox (Root / PRoot)") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Terminal,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenLinuxTerminal()
                                },
                                modifier = Modifier.testTag("menu_item_linux_terminal")
                            )
                            DropdownMenuItem(
                                text = { Text("🧠 Otak Tiru (Kotensor Transformer)") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Psychology,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenOtakTiru()
                                },
                                modifier = Modifier.testTag("menu_item_otak_tiru")
                            )
                            DropdownMenuItem(
                                text = { Text("Web Offline (Wiki Lokal)") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.MenuBook,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenOfflineWeb()
                                },
                                modifier = Modifier.testTag("menu_item_offline_web")
                            )
                            DropdownMenuItem(
                                text = { Text("ZIP & Folder Tools") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Archive,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenZipFolderTools()
                                },
                                modifier = Modifier.testTag("menu_item_zip_folder_tools")
                            )
                            DropdownMenuItem(
                                text = { Text("🧠 Memori Agent") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Memory,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenAgentMemory()
                                },
                                modifier = Modifier.testTag("menu_item_agent_memory")
                            )
                            DropdownMenuItem(
                                text = { Text("About / Panduan") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenAbout()
                                },
                                modifier = Modifier.testTag("menu_item_about")
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xEE070B14),
                    titleContentColor = Color.White
                )
            )
        },
        containerColor = Color.Transparent
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (listState.sessions.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.ChatBubbleOutline,
                        contentDescription = null,
                        tint = CyberNeonCyan.copy(alpha = 0.5f),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = LanguageManager.getString(context, "empty_sessions"),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("empty_sessions_text")
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("sessions_lazy_column")
                ) {
                    items(
                        items = listState.sessions,
                        key = { it.id }
                    ) { session ->
                        val lastMessage = session.messages.lastOrNull()
                        val previewText = when {
                            lastMessage == null -> "Belum ada pesan"
                            lastMessage.role == "user" -> "Anda: ${lastMessage.content.replace('\n', ' ')}"
                            else -> lastMessage.content.replace('\n', ' ')
                        }
                        val avatarChar = session.title.trim().firstOrNull()?.uppercaseChar()

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onOpenSession(session.id) },
                                    onLongClick = { selectedSessionForOptions = session }
                                )
                                .testTag("session_item_${session.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0x3300F0FF))
                                        .border(1.dp, CyberBorderCyan, RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (avatarChar != null && session.title != "Percakapan Baru") {
                                        Text(
                                            text = avatarChar.toString(),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = CyberNeonCyan
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.SmartToy,
                                            contentDescription = "Avatar AI",
                                            tint = CyberNeonCyan,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(14.dp))

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = session.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = formatSessionTimestamp(session.updatedAt),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace
                                            ),
                                            color = CyberNeonCyan.copy(alpha = 0.8f)
                                        )
                                    }

                                    Text(
                                        text = previewText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.65f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(start = 78.dp),
                                color = Color(0x1F00F0FF)
                            )
                        }
                    }
                }
            }
        }
    }
}

    selectedSessionForOptions?.let { session ->
        AlertDialog(
            onDismissRequest = { selectedSessionForOptions = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = session.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Dibuat: ${formatTanggal(session.createdAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("option_dialog_created_at")
                    )
                    Text(
                        text = "${session.messages.size} pesan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("option_dialog_message_count")
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            renameText = session.title
                            sessionToRename = session
                            selectedSessionForOptions = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("option_rename_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Rename",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("✏️ Rename")
                    }

                    OutlinedButton(
                        onClick = {
                            sessionToDelete = session
                            selectedSessionForOptions = null
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("option_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Hapus",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("🗑️ Hapus")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { selectedSessionForOptions = null },
                    modifier = Modifier.testTag("option_cancel_button")
                ) {
                    Text("Batal")
                }
            }
        )
    }

    sessionToDelete?.let { session ->
        AlertDialog(
            onDismissRequest = { sessionToDelete = null },
            title = {
                Text(
                    text = "Hapus Percakapan?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Semua pesan di percakapan \"${session.title}\" akan hilang permanen. Tindakan ini tidak dapat dibatalkan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { sessionToDelete = null },
                    modifier = Modifier.testTag("confirm_delete_cancel_button")
                ) {
                    Text("Batal")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val deletedBackup = session
                        sessionToDelete = null
                        onDeleteSession(deletedBackup.id)
                        coroutineScope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message = "Percakapan dihapus",
                                actionLabel = "Undo",
                                duration = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                val currentList = ChatStorage.loadSessions(context)
                                val restoredList = (listOf(deletedBackup) + currentList)
                                    .distinctBy { it.id }
                                    .sortedByDescending { it.updatedAt }
                                ChatStorage.saveSessions(context, restoredList)
                                onSessionsChanged()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_delete_button")
                ) {
                    Text("Hapus", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    sessionToRename?.let { session ->
        AlertDialog(
            onDismissRequest = { sessionToRename = null },
            title = { Text("Ubah Judul Percakapan") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Judul baru") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_input_field")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameText.isNotBlank()) {
                            onRenameSession(session.id, renameText)
                        }
                        sessionToRename = null
                    },
                    modifier = Modifier.testTag("confirm_rename_button")
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { sessionToRename = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    sessionId: String,
    viewModel: ChatViewModel,
    llamaViewModel: LlamaViewModel = viewModel(),
    detailState: ChatDetailState,
    llamaState: UiState,
    onBack: () -> Unit,
    onOpenModelDialog: () -> Unit,
    onOpenAdvancedSettings: () -> Unit = {},
    onThemeChanged: (Int) -> Unit = {},
    onSendMessage: (String) -> Unit,
    onDismissError: () -> Unit,
    onOpenBlockWorld: () -> Unit = {},
    onOpenGodotBridge: () -> Unit = {},
    onOpenMinecraftBridge: () -> Unit = {},
    onOpenMinecraft090Bridge: () -> Unit = {},
    onOpenMinecraft120Bridge: () -> Unit = {},
    onOpenLinuxTerminal: () -> Unit = {},
    onOpenOtakTiru: () -> Unit = {},
    onOpenOfflineWeb: () -> Unit = {},
    onOpenZipFolderTools: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    LaunchedEffect(detailState.isWebSearchEnabled) {
        OfflineWebRepository.chatWebSearchActive = detailState.isWebSearchEnabled
    }
    val feedbackPrefs = remember(context) {
        context.applicationContext.getSharedPreferences("chat_message_feedback_prefs", Context.MODE_PRIVATE)
    }
    var likedMessages by remember {
        mutableStateOf(
            feedbackPrefs.getStringSet("liked_message_ids", emptySet())
                ?.mapNotNull { it.toLongOrNull() }
                ?.toSet()
                ?: emptySet()
        )
    }
    var dislikedMessages by remember {
        mutableStateOf(
            feedbackPrefs.getStringSet("disliked_message_ids", emptySet())
                ?.mapNotNull { it.toLongOrNull() }
                ?.toSet()
                ?: emptySet()
        )
    }
    fun persistFeedback(liked: Set<Long>, disliked: Set<Long>) {
        feedbackPrefs.edit()
            .putStringSet("liked_message_ids", liked.map { it.toString() }.toSet())
            .putStringSet("disliked_message_ids", disliked.map { it.toString() }.toSet())
            .apply()
    }
    var inputText by rememberSaveable(sessionId) { mutableStateOf("") }
    var currentSettings by remember {
        mutableStateOf(SettingsRepository.load(context))
    }
    var showLocalAdvancedDialog by rememberSaveable { mutableStateOf(false) }
    var showTaskQueueSheet by rememberSaveable { mutableStateOf(false) }
    var showToolsSheet by rememberSaveable { mutableStateOf(false) }
    var localTaskInput by rememberSaveable { mutableStateOf("") }

    val messages = detailState.session?.messages ?: emptyList()
    val lazyListState = rememberLazyListState()
    val configuration = LocalConfiguration.current
    val maxBubbleWidth = (configuration.screenWidthDp * 0.8f).dp

    val isModelLoaded = llamaState.isModelLoaded || ModelHandleHolder.handle != 0L
    val isEmbeddingLoaded = llamaState.isEmbeddingLoaded || ModelHandleHolder.embeddingHandle != 0L
    val isRuleBasedLoaded = llamaState.isRuleBasedLoaded || RuleBasedRepository.isRuleBasedLoaded
    val isRetrievalOnly = detailState.isRetrievalOnlyMode || (!isModelLoaded && isEmbeddingLoaded)

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            viewModel.attachBitmap(context, bitmap)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.attachImage(context, uri)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.attachFile(context, uri)
        }
    }

    val attachedBitmap = remember(detailState.attachedImageUri) {
        detailState.attachedImageUri?.let { uri ->
            try {
                if (uri.scheme == "file") {
                    BitmapFactory.decodeFile(uri.path)?.asImageBitmap()
                } else {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)?.asImageBitmap()
                    }
                }
            } catch (_: Throwable) {
                null
            }
        }
    }

    LaunchedEffect(messages.size) {
        val hasExtraBubble = detailState.isGenerating || detailState.streamingText != null
        val totalItems = messages.size + if (hasExtraBubble) 1 else 0
        if (totalItems > 0) {
            lazyListState.animateScrollToItem(totalItems - 1)
        }
    }

    LaunchedEffect(detailState.isGenerating, (detailState.streamingText?.length ?: 0) / 48) {
        val hasExtraBubble = detailState.isGenerating || detailState.streamingText != null
        val totalItems = messages.size + if (hasExtraBubble) 1 else 0
        if (hasExtraBubble && totalItems > 0) {
            lazyListState.scrollToItem(totalItems - 1)
        }
    }

    val bgDrawableId = remember {
        val resId = context.resources.getIdentifier("img_cyber_space_bg", "drawable", context.packageName)
        if (resId != 0) resId else null
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        if (bgDrawableId != null) {
            Image(
                painter = painterResource(id = bgDrawableId),
                contentDescription = "Cosmic Space Background",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        // Overlay gelap transparan (hitam dengan alpha 0.5)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
        )

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            modifier = Modifier.testTag("chat_detail_scaffold"),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = LanguageManager.getString(context, "back"),
                            tint = CyberNeonCyan
                        )
                    }
                },
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = detailState.session?.title ?: LanguageManager.getString(context, "new_conversation"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            val mode = detailState.session?.executionMode ?: "CUSTOM"
                            val profile = detailState.session?.profileName ?: "general"
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (mode == "CUSTOM") Color(0x3300F0FF) else Color(0x33FF007F),
                                border = BorderStroke(1.dp, if (mode == "CUSTOM") CyberBorderCyan else CyberBorderMagenta),
                                modifier = Modifier.testTag("detail_execution_mode_badge")
                            ) {
                                Text(
                                    text = if (mode == "CUSTOM") {
                                        "🔧 Custom · 📁 ${profile.replaceFirstChar { it.uppercase() }}"
                                    } else {
                                        "⚡ Native · 📁 ${profile.replaceFirstChar { it.uppercase() }}"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = if (mode == "CUSTOM") CyberNeonCyan else CyberNeonMagenta,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Xelosgano AI • Offline First",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            ),
                            color = CyberNeonCyan.copy(alpha = 0.8f)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showTaskQueueSheet = true },
                        modifier = Modifier.testTag("task_queue_button")
                    ) {
                        val session = detailState.session
                        val taskCount = session?.taskQueue?.size ?: 0
                        val completedCount = session?.taskQueue?.count { it.isCompleted } ?: 0
                        Box(contentAlignment = Alignment.Center) {
                            Text("📋", fontSize = 20.sp)
                            if (taskCount > 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (detailState.isTaskRunning) CyberNeonMagenta else CyberNeonCyan,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(16.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "$completedCount/$taskCount",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = onOpenModelDialog,
                        modifier = Modifier.testTag("detail_model_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Memory,
                            contentDescription = LanguageManager.getString(context, "model"),
                            tint = CyberNeonCyan
                        )
                    }

                    IconButton(
                        onClick = {
                            currentSettings = SettingsRepository.load(context)
                            showLocalAdvancedDialog = true
                        },
                        modifier = Modifier.testTag("top_bar_advanced_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = LanguageManager.getString(context, "settings"),
                            tint = CyberNeonCyan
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

                val showLocalModelBanner = ModelHandleHolder.handle == 0L &&
                    !isModelLoaded &&
                    !detailState.isCloudAiEnabled &&
                    !RuleBasedRepository.isRuleBasedLoaded &&
                    !isRuleBasedLoaded &&
                    !detailState.isRetrievalOnlyMode &&
                    !isEmbeddingLoaded
                val showRetrievalOnlyBanner = !isModelLoaded &&
                    !detailState.isCloudAiEnabled &&
                    isEmbeddingLoaded

                if (showLocalModelBanner) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("model_not_loaded_banner"),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0x33FF0055)
                        ),
                        border = BorderStroke(1.dp, Color(0x88FF0055)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = LanguageManager.getString(context, "model_not_loaded_banner"),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onOpenModelDialog) {
                                Text(
                                    text = LanguageManager.getString(context, "model"),
                                    color = CyberNeonMagenta,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else if (showRetrievalOnlyBanner) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("retrieval_only_banner"),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0x3300F0FF)
                        ),
                        border = BorderStroke(1.dp, CyberBorderCyan),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = LanguageManager.getString(context, "retrieval_only_banner"),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onOpenModelDialog) {
                                Text(
                                    text = LanguageManager.getString(context, "model"),
                                    color = CyberNeonCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = !detailState.error.isNullOrBlank()) {
                    detailState.error?.let { err ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("chat_error_card"),
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0x44FF0055)
                            ),
                            border = BorderStroke(1.dp, Color(0xFFFF0055)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = "Error",
                                    tint = Color(0xFFFF5252),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onDismissError,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Tutup Error",
                                        tint = Color.White.copy(alpha = 0.8f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                detailState.attachedFileName?.let { fileName ->
                    val sizeBytes = detailState.attachedFileSizeBytes
                    val sizeLabel = sizeBytes?.let { bytes ->
                        when {
                            bytes < 1024L -> "$bytes B"
                            bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
                            else -> String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
                        }
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .testTag("attached_file_card"),
                        colors = CardDefaults.cardColors(
                            containerColor = CyberCardBg
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (detailState.isZipAttachment) CyberNeonMagenta.copy(alpha = 0.65f) else CyberBorderCyan
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (detailState.isZipAttachment) Icons.Default.Archive else Icons.Default.Description,
                                contentDescription = "File Lampiran",
                                tint = if (detailState.isZipAttachment) CyberNeonMagenta else CyberNeonCyan
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = fileName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (sizeLabel != null || detailState.isZipAttachment) {
                                    val subText = listOfNotNull(
                                        sizeLabel,
                                        if (detailState.isZipAttachment) "Arsip ZIP" else null
                                    ).joinToString(" • ")
                                    Text(
                                        text = subText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = CyberNeonCyan.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (detailState.isZipAttachment) {
                                Spacer(modifier = Modifier.width(6.dp))
                                OutlinedButton(
                                    onClick = { viewModel.extractAttachedZip(sessionId) },
                                    enabled = !detailState.isGenerating,
                                    border = BorderStroke(1.dp, CyberNeonCyan),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyberNeonCyan),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("quick_extract_zip_button")
                                ) {
                                    Text(
                                        text = "Ekstrak ZIP",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.clearAttachment() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("clear_attachment_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Hapus Lampiran",
                                    tint = Color.White.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }

                if (detailState.attachedImageBytes != null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .testTag("attached_image_card"),
                        colors = CardDefaults.cardColors(
                            containerColor = CyberCardBg
                        ),
                        border = BorderStroke(1.dp, CyberBorderCyan),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (attachedBitmap != null) {
                                Image(
                                    bitmap = attachedBitmap,
                                    contentDescription = "Thumbnail Gambar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .testTag("attached_image_thumbnail")
                                )
                            } else {
                                Text("📷", fontSize = 24.sp)
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Gambar Terlampir",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                Text(
                                    text = "${detailState.attachedImageWidth} x ${detailState.attachedImageHeight} px · RGB888",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberNeonCyan
                                )
                            }
                            IconButton(
                                onClick = { viewModel.clearAttachedImage() },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("clear_image_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Hapus Gambar",
                                    tint = Color.White.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }

                // Dynamic ReAct Planning Indicator, Progress, Extend Notice & Tombol Lanjutkan
                val hasDynamicPlanUi = detailState.agentPlanEstimatedIterations != null ||
                    detailState.agentCurrentIteration > 0 ||
                    detailState.agentExtendNotice != null ||
                    detailState.canContinueAgent
                if (hasDynamicPlanUi) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                            .testTag("dynamic_react_plan_card"),
                        colors = CardDefaults.cardColors(containerColor = Color(0xCC0D1426)),
                        border = BorderStroke(1.dp, CyberBorderCyan),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            detailState.agentPlanEstimatedIterations?.let { planned ->
                                Text(
                                    text = "🧠 AI merencanakan $planned iterasi",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = CyberNeonCyan,
                                    modifier = Modifier.testTag("dynamic_plan_estimate_text")
                                )
                            }

                            if (detailState.agentCurrentIteration > 0 && detailState.agentCurrentMaxIterations > 0) {
                                val progressFraction = (detailState.agentCurrentIteration.toFloat() /
                                    detailState.agentCurrentMaxIterations.toFloat()).coerceIn(0f, 1f)
                                val estimateSuffix = if (detailState.agentIsAiEstimate) " (estimasi AI)" else ""
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Iterasi ${detailState.agentCurrentIteration}/${detailState.agentCurrentMaxIterations}$estimateSuffix",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.9f),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.testTag("dynamic_plan_progress_text")
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { progressFraction },
                                    color = CyberNeonCyan,
                                    trackColor = Color(0x3300F0FF),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                )
                            }

                            detailState.agentExtendNotice?.let { extendMsg ->
                                Text(
                                    text = extendMsg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberNeonAmber,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.testTag("dynamic_plan_extend_text")
                                )
                            }

                            if (detailState.canContinueAgent && !detailState.isGenerating) {
                                Button(
                                    onClick = { viewModel.continueAgentTask() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyberNeonCyan,
                                        contentColor = Color(0xFF070B14)
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .padding(top = 2.dp)
                                        .testTag("agent_continue_button")
                                ) {
                                    Text(
                                        text = "Lanjutkan",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Indikator status ringkas (hanya tampil bila ada mode aktif agar area chat tetap bersih)
                val hasActiveStatusBar = detailState.rootAgentEnabled ||
                    detailState.isTaskRunning ||
                    detailState.isCloudAiEnabled ||
                    detailState.isWebSearchEnabled ||
                    detailState.isTurboModeEnabled ||
                    detailState.isTtsEnabled ||
                    detailState.isTranslatorEnabled ||
                    detailState.isRetrievalOnlyMode ||
                    detailState.selectedKitab != null ||
                    detailState.isSearchingWeb

                AnimatedVisibility(visible = hasActiveStatusBar) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .testTag("active_tools_status_strip"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (detailState.rootAgentEnabled || detailState.isTaskRunning) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0x33FF0055),
                                border = BorderStroke(1.dp, Color(0xFFFF0055)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        viewModel.stopTaskQueue()
                                        viewModel.stopRootAgent()
                                    }
                                    .testTag("quick_stop_root_badge")
                            ) {
                                Text(
                                    text = "■ STOP Agent",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (detailState.isCloudAiEnabled) {
                            ActiveModeBadge("☁️ Cloud", CyberNeonMagenta) { showToolsSheet = true }
                        }
                        if (detailState.isWebSearchEnabled) {
                            ActiveModeBadge("🌐 Cari", CyberNeonCyan) { showToolsSheet = true }
                        }
                        if (detailState.isTurboModeEnabled) {
                            ActiveModeBadge("⚡ Turbo", CyberNeonAmber) { showToolsSheet = true }
                        }
                        if (detailState.isTtsEnabled) {
                            ActiveModeBadge("🔊 Suara", CyberNeonGreen) { showToolsSheet = true }
                        }
                        if (detailState.isTranslatorEnabled) {
                            ActiveModeBadge("🈯 Terjemah", CyberNeonCyan) { showToolsSheet = true }
                        }
                        if (detailState.isRetrievalOnlyMode || detailState.selectedKitab != null) {
                            val kitabLabel = detailState.selectedKitab?.let { "🔍 $it" } ?: "🔍 Cari Kitab"
                            ActiveModeBadge(kitabLabel, CyberNeonCyan) { showToolsSheet = true }
                        }
                        if (detailState.isSearchingWeb) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.5.dp,
                                    color = CyberNeonCyan
                                )
                                Text(
                                    text = LanguageManager.getString(context, "searching_web"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberNeonCyan
                                )
                            }
                        }
                    }
                }

                val hasAnyToolActive = hasActiveStatusBar ||
                    (detailState.session?.taskQueue?.isNotEmpty() == true)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = { showToolsSheet = true },
                        shape = RoundedCornerShape(22.dp),
                        color = if (hasAnyToolActive) Color(0x3300F0FF) else CyberCardBg,
                        border = BorderStroke(
                            1.dp,
                            if (hasAnyToolActive) CyberNeonCyan else CyberBorderCyan.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("unified_tools_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Menu Tools & Lampiran",
                                tint = CyberNeonCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Tools",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            if (hasAnyToolActive) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(CyberNeonCyan)
                                )
                            }
                        }
                    }

                    var isChatInputFocused by remember { mutableStateOf(false) }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { isChatInputFocused = it.isFocused }
                            .rotatingNeonBorder(
                                cornerRadius = 24.dp,
                                borderWidth = if (isChatInputFocused) 2.2.dp else 1.8.dp,
                                glowWidth = if (isChatInputFocused) 8.dp else 6.dp,
                                isFocused = isChatInputFocused
                            )
                            .testTag("chat_message_input"),
                        placeholder = {
                            Text(
                                text = if (isRetrievalOnly) {
                                    LanguageManager.getString(context, "hint_search_kitab")
                                } else {
                                    LanguageManager.getString(context, "hint_type_message")
                                },
                                color = Color.White.copy(alpha = 0.45f)
                            )
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = Color(0xCC0D1426),
                            unfocusedContainerColor = Color(0xB3070B14),
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            cursorColor = CyberNeonCyan
                        )
                    )

                    val canSend =
                        (inputText.isNotBlank() || detailState.attachedImageBytes != null) &&
                                !detailState.isGenerating &&
                                (detailState.isCloudAiEnabled || isModelLoaded || isEmbeddingLoaded || isRuleBasedLoaded || (detailState.attachedImageBytes != null && ModelHandleHolder.visionHandle != 0L))

                    IconButton(
                        onClick = {
                            val textToSend = inputText.ifBlank {
                                if (detailState.attachedImageBytes != null) "Tolong jelaskan dan analisa gambar ini." else ""
                            }
                            inputText = ""
                            onSendMessage(textToSend)
                        },
                        enabled = canSend,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (canSend) Brush.horizontalGradient(listOf(CyberNeonCyan, Color(0xFF0072FF)))
                                else Brush.horizontalGradient(listOf(Color(0x330D1426), Color(0x330D1426)))
                            )
                            .testTag("send_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = LanguageManager.getString(context, "send_message"),
                            tint = if (canSend) Color.White
                            else Color.White.copy(alpha = 0.3f)
                        )
                    }
                }
            }
        },
        containerColor = Color.Transparent
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("messages_lazy_column"),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = messages,
                    key = { it.id }
                ) { message ->
                    val isUser = message.role == "user"
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        if (isUser) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = maxBubbleWidth)
                                    .clip(
                                        RoundedCornerShape(
                                            topStart = 18.dp,
                                            topEnd = 4.dp,
                                            bottomStart = 18.dp,
                                            bottomEnd = 18.dp
                                        )
                                    )
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color(0xFF0052D4),
                                                Color(0xFF0072FF),
                                                Color(0xFF00C6FF)
                                            )
                                        )
                                    )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    if (!message.attachmentName.isNullOrBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0x33FFFFFF))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                                .testTag("message_attachment_badge_${message.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Description,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                                tint = Color.White
                                            )
                                            Text(
                                                text = message.attachmentName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }

                                    SelectionContainer {
                                        Text(
                                            text = message.content,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = formatBubbleTime(message.timestamp),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = Color.White.copy(alpha = 0.8f),
                                        modifier = Modifier.align(Alignment.End)
                                    )
                                }
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.Start,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (!message.thinkingText.isNullOrBlank()) {
                                    var isThinkingExpanded by rememberSaveable(message.id) { mutableStateOf(false) }
                                    Surface(
                                        modifier = Modifier
                                            .widthIn(max = maxBubbleWidth)
                                            .testTag("message_thinking_block_${message.id}"),
                                        shape = RoundedCornerShape(12.dp),
                                        color = AgentThinkingContainer,
                                        border = BorderStroke(1.dp, AgentThinkingBorder),
                                        tonalElevation = 2.dp
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .clickable { isThinkingExpanded = !isThinkingExpanded }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                                    .testTag("message_thinking_toggle_${message.id}"),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = if (isThinkingExpanded) "🧠 Thinking ▾" else "🧠 Thinking ▸",
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    color = AgentThinkingHeader
                                                )
                                                Text(
                                                    text = if (isThinkingExpanded) "Tutup" else "Lihat proses",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = AgentThinkingBorder
                                                )
                                            }
                                            AnimatedVisibility(visible = isThinkingExpanded) {
                                                Column(modifier = Modifier.fillMaxWidth()) {
                                                    HorizontalDivider(color = AgentThinkingBorder.copy(alpha = 0.35f))
                                                    SelectionContainer {
                                                        Text(
                                                            text = message.thinkingText,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = AgentThinkingText,
                                                            modifier = Modifier
                                                                .padding(12.dp)
                                                                .testTag("message_thinking_content_${message.id}")
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                val executions = message.toolExecutions
                                if (!executions.isNullOrEmpty()) {
                                    Surface(
                                        modifier = Modifier
                                            .widthIn(max = maxBubbleWidth)
                                            .testTag("message_command_block_${message.id}"),
                                        shape = RoundedCornerShape(12.dp),
                                        color = AgentCommandContainer,
                                        border = BorderStroke(1.dp, AgentCommandBorder),
                                        tonalElevation = 2.dp
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "⚡ Command (${executions.size})",
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = AgentCommandHeader
                                            )
                                            executions.forEachIndexed { execIdx, exec ->
                                                var isExecExpanded by rememberSaveable(message.id, execIdx) {
                                                    mutableStateOf(execIdx == executions.lastIndex || executions.size <= 2)
                                                }
                                                Surface(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("message_command_item_${message.id}_$execIdx"),
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = AgentCommandOutputContainer,
                                                    border = BorderStroke(1.dp, AgentCommandBorder.copy(alpha = 0.45f))
                                                ) {
                                                    Column(modifier = Modifier.fillMaxWidth()) {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .heightIn(min = 48.dp)
                                                                .clickable { isExecExpanded = !isExecExpanded }
                                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    text = "🛠️ ${exec.tool}",
                                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                                        fontFamily = FontFamily.Monospace,
                                                                        fontWeight = FontWeight.Bold
                                                                    ),
                                                                    color = AgentCommandHeader
                                                                )
                                                                if (exec.args.isNotBlank()) {
                                                                    Text(
                                                                        text = exec.args.lineSequence().firstOrNull().orEmpty(),
                                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                                            fontFamily = FontFamily.Monospace
                                                                        ),
                                                                        color = AgentCommandArgsText,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                            }
                                                            Text(
                                                                text = if (isExecExpanded) "▾" else "▸",
                                                                style = MaterialTheme.typography.labelLarge,
                                                                color = AgentCommandHeader,
                                                                modifier = Modifier.padding(start = 8.dp)
                                                            )
                                                        }
                                                        AnimatedVisibility(visible = isExecExpanded) {
                                                            SelectionContainer {
                                                                Column(
                                                                    modifier = Modifier
                                                                        .fillMaxWidth()
                                                                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                                ) {
                                                                    if (exec.args.isNotBlank() && exec.args.contains("\n")) {
                                                                        Text(
                                                                            text = "Args:\n${exec.args}",
                                                                            style = MaterialTheme.typography.bodySmall.copy(
                                                                                fontFamily = FontFamily.Monospace,
                                                                                fontSize = 11.sp
                                                                            ),
                                                                            color = AgentCommandArgsText
                                                                        )
                                                                    }
                                                                    if (exec.output.isNotBlank()) {
                                                                        Text(
                                                                            text = exec.output,
                                                                            style = MaterialTheme.typography.bodySmall.copy(
                                                                                fontFamily = FontFamily.Monospace,
                                                                                fontSize = 11.sp
                                                                            ),
                                                                            color = AgentCommandOutputText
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

                                Surface(
                                    modifier = Modifier.widthIn(max = maxBubbleWidth),
                                    shape = RoundedCornerShape(
                                        topStart = 4.dp,
                                        topEnd = 18.dp,
                                        bottomStart = 18.dp,
                                        bottomEnd = 18.dp
                                    ),
                                    color = Color(0xCC0D1426),
                                    border = BorderStroke(1.dp, Color(0x6600F0FF))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp)
                                    ) {
                                        if (!message.attachmentName.isNullOrBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0x2200F0FF))
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    .testTag("message_attachment_badge_${message.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Description,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = CyberNeonCyan
                                                )
                                                Text(
                                                    text = message.attachmentName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                        }

                                        SelectionContainer {
                                            Markdown(
                                                content = message.content,
                                                colors = markdownColor(
                                                    text = Color.White.copy(alpha = 0.95f)
                                                ),
                                                typography = markdownTypography(
                                                    text = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                                                    h1 = MaterialTheme.typography.headlineMedium.copy(color = CyberNeonCyan),
                                                    h2 = MaterialTheme.typography.headlineSmall.copy(color = CyberNeonCyan),
                                                    h3 = MaterialTheme.typography.titleLarge.copy(color = CyberNeonCyan),
                                                    h4 = MaterialTheme.typography.titleMedium.copy(color = CyberNeonCyan),
                                                    h5 = MaterialTheme.typography.titleSmall.copy(color = CyberNeonCyan),
                                                    h6 = MaterialTheme.typography.titleSmall.copy(color = CyberNeonCyan),
                                                    paragraph = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                                                    code = MaterialTheme.typography.bodyMedium.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        color = CyberNeonCyan
                                                    )
                                                ),
                                                modifier = Modifier.padding(2.dp)
                                            )
                                        }
                                        if (!message.shellOutput.isNullOrBlank() && message.toolExecutions.isNullOrEmpty()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Surface(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("message_shell_output_${message.id}"),
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0x88050811),
                                                border = BorderStroke(1.dp, Color(0x4400F0FF))
                                            ) {
                                                SelectionContainer {
                                                    Column(modifier = Modifier.padding(10.dp)) {
                                                        Text(
                                                            text = "⚙️ Output Shell:",
                                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                            color = CyberNeonCyan
                                                        )
                                                        Spacer(modifier = Modifier.height(4.dp))
                                                        Text(
                                                            text = message.shellOutput,
                                                            style = MaterialTheme.typography.bodySmall.copy(
                                                                fontFamily = FontFamily.Monospace,
                                                                fontSize = 11.sp
                                                            ),
                                                            color = Color(0xFFE2E8F0)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (message.sources.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "📚 Sumber: ${message.sources.joinToString(", ")}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CyberNeonCyan.copy(alpha = 0.8f),
                                                modifier = Modifier
                                                    .padding(horizontal = 4.dp)
                                                    .testTag("message_sources_${message.id}")
                                            )
                                        }
                                        if (!message.webSources.isNullOrEmpty()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0x990A0E1A))
                                                    .border(1.dp, Color(0x4400F0FF), RoundedCornerShape(8.dp))
                                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                                    .testTag("message_web_sources_${message.id}"),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Language,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp),
                                                        tint = CyberNeonCyan
                                                    )
                                                    Text(
                                                        text = "Sumber Referensi Web:",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = CyberNeonCyan
                                                    )
                                                }
                                                message.webSources.forEachIndexed { sIdx, source ->
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .clickable {
                                                                try {
                                                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(source.url)).apply {
                                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                                    }
                                                                    context.startActivity(intent)
                                                                } catch (_: Throwable) {
                                                                    Toast.makeText(
                                                                        context,
                                                                        "Tidak dapat membuka tautan",
                                                                        Toast.LENGTH_SHORT
                                                                    ).show()
                                                                }
                                                            }
                                                            .padding(vertical = 4.dp, horizontal = 4.dp)
                                                            .testTag("web_source_link_${message.id}_$sIdx")
                                                    ) {
                                                        Text(
                                                            text = "🌐",
                                                            style = MaterialTheme.typography.bodySmall
                                                        )
                                                        Text(
                                                            text = source.title.ifBlank { source.url },
                                                            style = MaterialTheme.typography.bodySmall.copy(
                                                                textDecoration = TextDecoration.Underline,
                                                                color = CyberNeonCyan
                                                            ),
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (message.tokenCount != null && message.tokensPerSecond != null) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "${message.tokenCount} tok • ${"%.1f".format(java.util.Locale.US, message.tokensPerSecond)} tok/s",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                color = Color.White.copy(alpha = 0.6f),
                                                modifier = Modifier.testTag("message_token_speed_${message.id}")
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            if (message.fromCache) {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = Color(0x3300F0FF),
                                                    border = BorderStroke(1.dp, CyberNeonCyan),
                                                    modifier = Modifier.testTag("message_cached_badge_${message.id}")
                                                ) {
                                                    Text(
                                                        text = "📜 Dari Cache",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = CyberNeonCyan,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.width(1.dp))
                                            }
                                            Text(
                                                text = formatBubbleTime(message.timestamp),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                color = Color.White.copy(alpha = 0.6f)
                                            )
                                        }
                                    }
                                }

                                val isLiked = likedMessages.contains(message.id)
                                val isDisliked = dislikedMessages.contains(message.id)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Start,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .testTag("message_actions_row_${message.id}")
                                ) {
                                    IconButton(
                                        onClick = {
                                            clipboardManager.setText(AnnotatedString(message.content))
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.toast_copied_clipboard),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        modifier = Modifier.testTag("copy_message_button_${message.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = stringResource(R.string.action_copy_message),
                                            tint = Color.Gray,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    IconButton(
                                        onClick = {
                                            try {
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, message.content)
                                                }
                                                val chooser = Intent.createChooser(
                                                    shareIntent,
                                                    context.getString(R.string.share_chooser_title)
                                                ).apply {
                                                    if (context !is android.app.Activity) {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                }
                                                context.startActivity(chooser)
                                            } catch (_: Throwable) {
                                                Toast.makeText(
                                                    context,
                                                    "Tidak ada aplikasi untuk membagikan teks",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        },
                                        modifier = Modifier.testTag("share_message_button_${message.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Share,
                                            contentDescription = stringResource(R.string.action_share_message),
                                            tint = Color.Gray,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    IconButton(
                                        onClick = {
                                            val updatedLiked = if (isLiked) {
                                                likedMessages - message.id
                                            } else {
                                                likedMessages + message.id
                                            }
                                            val updatedDisliked = if (isLiked) {
                                                dislikedMessages
                                            } else {
                                                dislikedMessages - message.id
                                            }
                                            likedMessages = updatedLiked
                                            dislikedMessages = updatedDisliked
                                            persistFeedback(updatedLiked, updatedDisliked)
                                        },
                                        modifier = Modifier.testTag("like_message_button_${message.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ThumbUp,
                                            contentDescription = stringResource(R.string.action_like_message),
                                            tint = if (isLiked) Color(0xFF22C55E) else Color.Gray,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    IconButton(
                                        onClick = {
                                            val updatedDisliked = if (isDisliked) {
                                                dislikedMessages - message.id
                                            } else {
                                                dislikedMessages + message.id
                                            }
                                            val updatedLiked = if (isDisliked) {
                                                likedMessages
                                            } else {
                                                likedMessages - message.id
                                            }
                                            likedMessages = updatedLiked
                                            dislikedMessages = updatedDisliked
                                            persistFeedback(updatedLiked, updatedDisliked)
                                        },
                                        modifier = Modifier.testTag("dislike_message_button_${message.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ThumbDown,
                                            contentDescription = stringResource(R.string.action_dislike_message),
                                            tint = if (isDisliked) Color(0xFFEF4444) else Color.Gray,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val streamingContent = detailState.streamingText
                if (!streamingContent.isNullOrEmpty()) {
                    item(key = "streaming_assistant_bubble") {
                        val infiniteTransition = rememberInfiniteTransition(label = "cursor_blink")
                        val cursorAlpha by infiniteTransition.animateFloat(
                            initialValue = 1f,
                            targetValue = 0f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 500),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "cursor_alpha"
                        )
                        val cursorSymbol = if (cursorAlpha > 0.5f) " ▌" else "  "

                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Surface(
                                modifier = Modifier
                                    .widthIn(max = maxBubbleWidth)
                                    .testTag("streaming_assistant_bubble"),
                                shape = RoundedCornerShape(
                                    topStart = 4.dp,
                                    topEnd = 18.dp,
                                    bottomStart = 18.dp,
                                    bottomEnd = 18.dp
                                ),
                                color = Color(0xCC0D1426),
                                border = BorderStroke(1.dp, CyberNeonCyan)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    if (detailState.selectedKitab != null) {
                                        Text(
                                            text = "🔍 Mencari di: ${detailState.selectedKitab}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CyberNeonCyan,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(bottom = 4.dp)
                                        )
                                    }
                                    SelectionContainer {
                                        Markdown(
                                            content = streamingContent + cursorSymbol,
                                            colors = markdownColor(
                                                text = Color.White.copy(alpha = 0.95f)
                                            ),
                                            typography = markdownTypography(
                                                text = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                                                h1 = MaterialTheme.typography.headlineMedium.copy(color = CyberNeonCyan),
                                                h2 = MaterialTheme.typography.headlineSmall.copy(color = CyberNeonCyan),
                                                h3 = MaterialTheme.typography.titleLarge.copy(color = CyberNeonCyan),
                                                h4 = MaterialTheme.typography.titleMedium.copy(color = CyberNeonCyan),
                                                h5 = MaterialTheme.typography.titleSmall.copy(color = CyberNeonCyan),
                                                h6 = MaterialTheme.typography.titleSmall.copy(color = CyberNeonCyan),
                                                paragraph = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                                                code = MaterialTheme.typography.bodyMedium.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    color = CyberNeonCyan
                                                )
                                            ),
                                            modifier = Modifier.padding(2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (detailState.isGenerating) {
                    item(key = "typing_indicator") {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Surface(
                                modifier = Modifier
                                    .widthIn(max = maxBubbleWidth)
                                    .testTag("typing_indicator_bubble"),
                                shape = RoundedCornerShape(
                                    topStart = 4.dp,
                                    topEnd = 18.dp,
                                    bottomStart = 18.dp,
                                    bottomEnd = 18.dp
                                ),
                                color = Color(0xCC0D1426),
                                border = BorderStroke(1.dp, Color(0x6600F0FF))
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = CyberNeonCyan
                                    )
                                    Text(
                                        text = if (detailState.isSearchingWeb) "🌐 Mencari di internet... ▌" else "AI sedang mengetik... ▌",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.85f)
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

    detailState.pendingDangerousCommand?.let { dangerousPrompt ->
        AlertDialog(
            onDismissRequest = { viewModel.resolveDangerousCommand(false) },
            title = {
                Text(
                    text = "🛡️ Mode Aman: Konfirmasi Perintah",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Agent ingin menjalankan perintah shell (${dangerousPrompt.toolName}) yang terdeteksi berisiko (rm, dd, format, atau mkfs). Izinkan eksekusi?",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = dangerousPrompt.command,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(10.dp)
                                .testTag("sandbox_dangerous_command_text")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.resolveDangerousCommand(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("sandbox_allow_button")
                ) {
                    Text("Izinkan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.resolveDangerousCommand(false) },
                    modifier = Modifier.testTag("sandbox_deny_button")
                ) {
                    Text("Tolak")
                }
            }
        )
    }

    if (showLocalAdvancedDialog) {
        AdvancedSettingsDialog(
            settings = currentSettings,
            llamaViewModel = llamaViewModel,
            onSettingsChange = { updated ->
                currentSettings = updated
                SettingsRepository.save(context, updated)
                SettingsRepository.saveAgentPrompt(context, updated.agentSystemPrompt)
                SettingsRepository.saveToolCallFormat(context, updated.toolCallFormat)
                onThemeChanged(updated.appTheme)
                showLocalAdvancedDialog = false
                Toast.makeText(context, "Pengaturan lanjutan disimpan", Toast.LENGTH_SHORT).show()
            },
            onThemePreviewChange = { previewTheme ->
                onThemeChanged(previewTheme)
            },
            onDismiss = {
                onThemeChanged(currentSettings.appTheme)
                viewModel.refreshAvailableKitabs()
                showLocalAdvancedDialog = false
            },
            onReset = {
                val defaults = SettingsRepository.reset(context)
                currentSettings = defaults
                onThemeChanged(defaults.appTheme)
                Toast.makeText(context, "Pengaturan dikembalikan ke default", Toast.LENGTH_SHORT)
                    .show()
            }
        )
    }

    if (showToolsSheet) {
        ChatToolsBottomSheet(
            detailState = detailState,
            isModelLoaded = isModelLoaded,
            isEmbeddingLoaded = isEmbeddingLoaded,
            onDismiss = { showToolsSheet = false },
            onOpenCamera = { cameraLauncher.launch(null) },
            onPickImage = { imagePickerLauncher.launch("image/*") },
            onPickFile = { filePickerLauncher.launch("*/*") },
            onPasteClipboard = {
                val clipText = clipboardManager.getText()?.text?.trim().orEmpty()
                if (clipText.isNotEmpty()) {
                    inputText = if (inputText.isBlank()) clipText else "$inputText $clipText"
                } else {
                    Toast.makeText(context, "Clipboard kosong", Toast.LENGTH_SHORT).show()
                }
            },
            onOpenTaskQueue = { showTaskQueueSheet = true },
            onToggleWebSearch = { viewModel.toggleWebSearch() },
            onToggleTurboMode = { viewModel.toggleTurboMode() },
            onToggleCloudAi = { viewModel.toggleCloudAi() },
            onToggleTts = { viewModel.toggleTts() },
            onToggleTranslator = { viewModel.toggleTranslator() },
            onSetRootAgentEnabled = { viewModel.setRootAgentEnabled(it) },
            onStopRootAgent = {
                viewModel.stopTaskQueue()
                viewModel.stopRootAgent()
            },
            onToggleRetrievalOnlyMode = { viewModel.toggleRetrievalOnlyMode() },
            onSelectKitab = { viewModel.setSelectedKitab(it) },
            onOpenBlockWorld = onOpenBlockWorld,
            onOpenGodotBridge = onOpenGodotBridge,
            onOpenMinecraftBridge = onOpenMinecraftBridge,
            onOpenMinecraft090Bridge = onOpenMinecraft090Bridge,
            onOpenMinecraft120Bridge = onOpenMinecraft120Bridge,
            onOpenLinuxTerminal = onOpenLinuxTerminal,
            onOpenOfflineWeb = onOpenOfflineWeb,
            onOpenZipFolderTools = onOpenZipFolderTools
        )
    }

    if (showTaskQueueSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val session = detailState.session
        val currentTasks = session?.taskQueue ?: emptyList()
        val currentIndex = session?.currentTaskIndex ?: 0

        ModalBottomSheet(
            onDismissRequest = { showTaskQueueSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.testTag("task_queue_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 32.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "📋 Antrean Tugas Agent",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tugas akan dieksekusi berurutan via shell",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { showTaskQueueSheet = false },
                        modifier = Modifier.testTag("close_task_queue_sheet_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Tutup",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (detailState.isTaskRunning) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Antrean Sedang Berjalan...",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                val runningDesc = currentTasks.getOrNull(currentIndex)?.description ?: ""
                                Text(
                                    text = "Tugas ${currentIndex + 1}/${currentTasks.size}: $runningDesc",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = {
                                    viewModel.stopTaskQueue()
                                    viewModel.stopRootAgent()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("stop_queue_in_sheet_button")
                            ) {
                                Text("Hentikan", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Input tugas baru
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = localTaskInput,
                        onValueChange = { localTaskInput = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("new_task_input"),
                        placeholder = {
                            Text("Tambah tugas, misal: Buka WhatsApp", fontSize = 13.sp)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                    Button(
                        onClick = {
                            if (localTaskInput.isNotBlank()) {
                                viewModel.addTask(localTaskInput, sessionId)
                                localTaskInput = ""
                            }
                        },
                        enabled = localTaskInput.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("add_task_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Tambah Tugas",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tambah")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Daftar Tugas
                if (currentTasks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Belum ada tugas dalam antrean.\nKetik deskripsi tugas di atas lalu tekan Tambah.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(items = currentTasks, key = { it.id }) { task ->
                            val taskPos = currentTasks.indexOf(task)
                            val isCurrentlyRunning = detailState.isTaskRunning && taskPos == currentIndex

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("task_card_${task.id}"),
                                colors = CardDefaults.cardColors(
                                    containerColor = when {
                                        task.isCompleted -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        isCurrentlyRunning -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = when {
                                                task.isCompleted -> MaterialTheme.colorScheme.tertiary
                                                isCurrentlyRunning -> MaterialTheme.colorScheme.primary
                                                else -> MaterialTheme.colorScheme.outline
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "${taskPos + 1}",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp
                                                    ),
                                                    color = Color.White
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(10.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = task.description,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = when {
                                                    task.isCompleted -> "✅ Selesai"
                                                    isCurrentlyRunning -> "⏳ Sedang dieksekusi..."
                                                    else -> "⏳ Menunggu"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = when {
                                                    task.isCompleted -> MaterialTheme.colorScheme.tertiary
                                                    isCurrentlyRunning -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = { viewModel.removeTask(task.id, sessionId) },
                                        enabled = !detailState.isTaskRunning || !isCurrentlyRunning,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("delete_task_${task.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Hapus Tugas",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Bottom actions: Hapus Semua & Mulai Eksekusi
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.clearTasks(sessionId) },
                        enabled = currentTasks.isNotEmpty() && !detailState.isTaskRunning,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clear_all_tasks_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Hapus Semua",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Hapus Semua")
                    }

                    Button(
                        onClick = {
                            viewModel.startTaskQueue(sessionId)
                            showTaskQueueSheet = false
                        },
                        enabled = currentTasks.isNotEmpty() && !detailState.isTaskRunning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("start_task_queue_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Mulai Eksekusi",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (currentTasks.all { it.isCompleted }) "Ulangi Eksekusi" else "Mulai Eksekusi",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ModelSettingsDialog(
    llamaState: UiState,
    isDebating: Boolean = false,
    debateRounds: Int = 3,
    debateProgress: String? = null,
    debateSystemPromptA: String = DualModelDebateHelper.DEFAULT_SYSTEM_PROMPT_A,
    debateSystemPromptB: String = DualModelDebateHelper.DEFAULT_SYSTEM_PROMPT_B,
    onDebateRoundsChange: (Int) -> Unit = {},
    onDebateSystemPromptAChange: (String) -> Unit = {},
    onDebateSystemPromptBChange: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onPickFile: () -> Unit,
    onPickModelB: () -> Unit = {},
    onPickRuleBased: () -> Unit = {},
    onPickMmproj: () -> Unit = {},
    onLoadModel: () -> Unit,
    onLoadModelB: (modelPath: String) -> Unit = {},
    onLoadRuleBased: () -> Unit = {},
    onLoadVisionModel: (modelPath: String, mmprojPath: String) -> Unit = { _, _ -> },
    onFreeModel: () -> Unit,
    onFreeModelB: () -> Unit = {},
    onFreeRuleBased: () -> Unit = {},
    onFreeVisionModel: () -> Unit = {},
    onClearModel: () -> Unit,
    onStartDebate: (String) -> Unit = {},
    onOpenAdvancedSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    var debateTopic by rememberSaveable { mutableStateOf("") }
    var roundsInputText by remember { mutableStateOf(debateRounds.toString()) }
    LaunchedEffect(debateRounds) {
        if (roundsInputText.toIntOrNull() != debateRounds) {
            roundsInputText = debateRounds.toString()
        }
    }
    val isRuleBasedLoaded = llamaState.isRuleBasedLoaded || RuleBasedRepository.isRuleBasedLoaded
    val hasRuleBasedInternalFile = remember(llamaState.ruleBasedPath, llamaState.statusText, isRuleBasedLoaded) {
        !llamaState.ruleBasedPath.isNullOrBlank() || RuleBasedAiHelper.getInternalFile(context) != null
    }
    val isModelReady = remember(llamaState.statusText, llamaState.isLoading, llamaState.isModelLoaded) {
        ModelRepository.isModelReady(context)
    }
    val currentSettings = remember(llamaState.statusText, llamaState.isModelLoaded) {
        SettingsRepository.load(context)
    }
    val modelSizeMb = remember(llamaState.statusText, llamaState.isModelLoaded) {
        ModelRepository.getModelFile(context)?.let { it.length() / (1024 * 1024) } ?: 0L
    }
    val modelFilePath = remember(llamaState.statusText, llamaState.isModelLoaded, isModelReady) {
        ModelRepository.getModelFile(context)?.absolutePath
    }
    val modelBPath = remember(llamaState.modelBPath, llamaState.statusText, llamaState.isLoading, llamaState.isModelBLoaded) {
        llamaState.modelBPath ?: ModelRepository.getModelBFile(context)?.absolutePath
    }
    val isModelBReady = remember(modelBPath, llamaState.statusText, llamaState.isLoading) {
        !modelBPath.isNullOrBlank() && ModelRepository.getModelBFile(context) != null
    }
    val modelBSizeMb = remember(modelBPath, llamaState.statusText, llamaState.isLoading) {
        ModelRepository.getModelBFile(context)?.let { it.length() / (1024 * 1024) } ?: 0L
    }
    val isModelBLoaded = llamaState.isModelBLoaded || ModelHandleHolder.modelBHandle != 0L
    val mmprojPath = remember(llamaState.mmprojPath, llamaState.statusText, llamaState.isLoading) {
        llamaState.mmprojPath ?: ModelRepository.getMmprojFile(context)?.absolutePath
    }
    val mmprojSizeMb = remember(mmprojPath, llamaState.statusText, llamaState.isLoading) {
        ModelRepository.getMmprojFile(context)?.let { it.length() / (1024 * 1024) } ?: 0L
    }
    val isVisionLoaded = llamaState.isVisionLoaded || ModelHandleHolder.visionHandle != 0L
    val handleHex = remember(llamaState.statusText, llamaState.isModelLoaded) {
        val h = ModelHandleHolder.handle
        if (h != 0L) "0x${h.toString(16)}" else "0x0"
    }
    val modelBHandleHex = remember(llamaState.statusText, isModelBLoaded) {
        val bh = ModelHandleHolder.modelBHandle
        if (bh != 0L) "0x${bh.toString(16)}" else "0x0"
    }
    val visionHandleHex = remember(llamaState.statusText, isVisionLoaded) {
        val vh = ModelHandleHolder.visionHandle
        if (vh != 0L) "0x${vh.toString(16)}" else "0x0"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Memory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = LanguageManager.getString(context, "model_settings_title"),
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (llamaState.isModelLoaded) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = "Model: ${if (isModelReady) "Siap" else "Belum diimpor"}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Handle: $handleHex • $modelSizeMb MB • ${currentSettings.nThreads} Threads • Ctx ${currentSettings.nCtx}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isModelBLoaded || isModelBReady) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = when {
                                    isModelBLoaded -> "Model B: Siap (Dimuat • $modelBSizeMb MB • Handle: $modelBHandleHex)"
                                    isModelBReady -> "Model B: Siap ($modelBSizeMb MB • Sequential)"
                                    else -> "Model B: Belum dimuat"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("dialog_model_b_status_text")
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isVisionLoaded) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = if (isVisionLoaded) {
                                    stringResource(R.string.vision_status_ready)
                                } else {
                                    stringResource(R.string.vision_status_not_loaded)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("dialog_vision_status_text")
                            )
                        }
                        Text(
                            text = if (!mmprojPath.isNullOrBlank()) {
                                "mmproj: Siap (${mmprojSizeMb} MB • Vision Handle: $visionHandleHex)"
                            } else {
                                "mmproj: Belum dipilih"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = llamaState.statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (llamaState.isLoading) {
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        llamaState.error?.let { err ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onPickFile,
                    enabled = !llamaState.isLoading && !llamaState.isGenerating && !isDebating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_pick_model_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(LanguageManager.getString(context, "pick_model_file"))
                }

                OutlinedButton(
                    onClick = onPickModelB,
                    enabled = !llamaState.isLoading && !llamaState.isGenerating && !isDebating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_pick_model_b_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pilih Model B (.gguf)")
                }

                if (!modelBPath.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onLoadModelB(modelBPath) },
                            enabled = !llamaState.isLoading && !isModelBLoaded && !isDebating,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_load_model_b_button")
                        ) {
                            Text("Load Model B", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onFreeModelB,
                            enabled = isModelBLoaded && !llamaState.isLoading && !isDebating,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_free_model_b_button")
                        ) {
                            Text("Free Model B", fontSize = 12.sp)
                        }
                    }
                }

                OutlinedButton(
                    onClick = onPickMmproj,
                    enabled = !llamaState.isLoading && !llamaState.isGenerating && !isDebating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_pick_mmproj_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.pick_mmproj_file))
                }

                Button(
                    onClick = onLoadModel,
                    enabled = !llamaState.isLoading && !llamaState.isModelLoaded && !isDebating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_load_model_button")
                ) {
                    Text(LanguageManager.getString(context, "load_model"))
                }

                if (!modelFilePath.isNullOrBlank() && !mmprojPath.isNullOrBlank()) {
                    Button(
                        onClick = { onLoadVisionModel(modelFilePath, mmprojPath) },
                        enabled = !llamaState.isLoading && !isVisionLoaded && !isDebating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_load_vision_button")
                    ) {
                        Text(stringResource(R.string.load_vision_model))
                    }

                    if (isVisionLoaded) {
                        OutlinedButton(
                            onClick = onFreeVisionModel,
                            enabled = !llamaState.isLoading && !isDebating,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dialog_free_vision_button")
                        ) {
                            Text(stringResource(R.string.free_vision_model))
                        }
                    }
                }

                OutlinedButton(
                    onClick = onFreeModel,
                    enabled = llamaState.isModelLoaded && !llamaState.isLoading && !isDebating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_free_model_button")
                ) {
                    Text(LanguageManager.getString(context, "free_model"))
                }

                OutlinedButton(
                    onClick = onClearModel,
                    enabled = (llamaState.isModelLoaded || isModelReady) && !llamaState.isLoading && !isDebating,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_clear_model_button")
                ) {
                    Text(LanguageManager.getString(context, "delete_model"))
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                // Section: Dual Model Debate (AI-to-AI Sequential Loading)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dual_model_debate_section"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SmartToy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Dual Model Debate",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = "Diskusi bergantian AI A vs AI B (sequential loading hemat RAM, 1–1000 putaran).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = "Model A: ${if (isModelReady) "Siap" else "Belum dipilih"} • Model B: ${if (isModelBLoaded || isModelBReady) "Siap" else "Belum dimuat"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isModelReady && (isModelBLoaded || isModelBReady)) {
                                Color(0xFF34D399)
                            } else {
                                MaterialTheme.colorScheme.secondary
                            }
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Putaran: $debateRounds",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("debate_rounds_label")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Slider(
                                    value = debateRounds.coerceIn(1, 100).toFloat(),
                                    onValueChange = { raw ->
                                        val nextRounds = raw.roundToInt().coerceIn(1, 100)
                                        roundsInputText = nextRounds.toString()
                                        onDebateRoundsChange(nextRounds)
                                    },
                                    valueRange = 1f..100f,
                                    enabled = !isDebating && !llamaState.isLoading,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("debate_rounds_slider")
                                )

                                OutlinedTextField(
                                    value = roundsInputText,
                                    onValueChange = { rawText ->
                                        val digitsOnly = rawText.filter { it.isDigit() }.take(4)
                                        roundsInputText = digitsOnly
                                        val parsed = digitsOnly.toIntOrNull()
                                        if (parsed != null && parsed >= 1) {
                                            onDebateRoundsChange(parsed.coerceIn(1, DualModelDebateHelper.MAX_DEBATE_ROUNDS))
                                        }
                                    },
                                    label = { Text("Putaran") },
                                    singleLine = true,
                                    enabled = !isDebating && !llamaState.isLoading,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .width(96.dp)
                                        .testTag("debate_rounds_input")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = debateTopic,
                            onValueChange = { debateTopic = it },
                            label = { Text("Topik Debat") },
                            placeholder = { Text("Contoh: AI lokal vs AI cloud di masa depan") },
                            enabled = !isDebating && !llamaState.isLoading,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("debate_topic_input")
                        )

                        OutlinedTextField(
                            value = debateSystemPromptA,
                            onValueChange = onDebateSystemPromptAChange,
                            label = { Text("Persona AI A (Pendukung)") },
                            placeholder = { Text("Kamu adalah filsuf bijak yang mendukung topik...") },
                            enabled = !isDebating && !llamaState.isLoading,
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("debate_persona_a_input")
                        )

                        OutlinedTextField(
                            value = debateSystemPromptB,
                            onValueChange = onDebateSystemPromptBChange,
                            label = { Text("Persona AI B (Penentang)") },
                            placeholder = { Text("Kamu adalah kritikus tajam yang menentang topik...") },
                            enabled = !isDebating && !llamaState.isLoading,
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("debate_persona_b_input")
                        )

                        val canStartDebate = !isDebating &&
                            !llamaState.isLoading &&
                            !llamaState.isGenerating &&
                            debateTopic.isNotBlank() &&
                            debateSystemPromptA.isNotBlank() &&
                            debateSystemPromptB.isNotBlank()

                        Button(
                            onClick = { onStartDebate(debateTopic) },
                            enabled = canStartDebate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("start_debate_button")
                        ) {
                            if (isDebating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(debateProgress ?: "Debat Berlangsung...")
                            } else {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Mulai Debat ($debateRounds Putaran)")
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                // Section: Rule-Based AI (FAQ/Tanya Jawab) - terpisah dari model GGUF asli
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_based_ai_section"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Rule-Based AI (FAQ/Tanya Jawab)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = "Format yang didukung: JSON [{\"q\": \"...\", \"a\": \"...\"}] atau Teks Q: ... A: ...\nRename file .json atau .txt menjadi .gguf.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("dialog_rule_based_format_hint")
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isRuleBasedLoaded) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = if (isRuleBasedLoaded) {
                                    "Rule-Based: Siap (${RuleBasedRepository.entries.size} Q&A)"
                                } else {
                                    "Rule-Based: Belum dimuat"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isRuleBasedLoaded) Color(0xFF34D399) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("dialog_rule_based_status_text")
                            )
                        }

                        OutlinedButton(
                            onClick = onPickRuleBased,
                            enabled = !llamaState.isLoading && !llamaState.isGenerating && !isDebating,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("dialog_pick_rule_based_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pilih File Rule-Based (.gguf)")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onLoadRuleBased,
                                enabled = !llamaState.isLoading && !isRuleBasedLoaded && hasRuleBasedInternalFile && !isDebating,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dialog_load_rule_based_button")
                            ) {
                                Text("Load Rule-Based AI", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onFreeRuleBased,
                                enabled = isRuleBasedLoaded && !llamaState.isLoading && !isDebating,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dialog_free_rule_based_button")
                            ) {
                                Text("Free Rule-Based AI", fontSize = 12.sp)
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                OutlinedButton(
                    onClick = onOpenAdvancedSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_advanced_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("⚙️ ${LanguageManager.getString(context, "advanced_settings")}")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dialog_close_button")
            ) {
                Text(LanguageManager.getString(context, "close"))
            }
        }
    )
}

@Composable
fun AdvancedSettingsDialog(
    settings: GenerationSettings,
    llamaViewModel: LlamaViewModel = viewModel(),
    onSettingsChange: (GenerationSettings) -> Unit,
    onThemePreviewChange: (Int) -> Unit = {},
    onDismiss: () -> Unit,
    onReset: () -> Unit,
    onOpenKotensorTrainer: (() -> Unit)? = null,
    onOpenKotensorChat: (() -> Unit)? = null,
    onOpenGameStudio: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val llamaState by llamaViewModel.uiState.collectAsStateWithLifecycle()
    val indexingState by IndexingManager.indexingState.collectAsStateWithLifecycle()
    val commandTemplates by CommandDictionary.templates.collectAsStateWithLifecycle()

    val commandTemplatePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val res = CommandDictionary.importTemplateFile(context, uri)
                if (res.isSuccess) {
                    Toast.makeText(context, res.getOrNull() ?: "Template berhasil diimpor", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Gagal impor: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    var selectedEmbeddingUri by remember { mutableStateOf<Uri?>(null) }
    var indexedChunkCount by remember(indexingState.isIndexing, indexingState.currentChunk) {
        mutableStateOf(
            try {
                VectorStore.init(context)
                VectorStore.getChunkCount()
            } catch (_: Throwable) {
                0
            }
        )
    }
    var indexedFilesWithCounts by remember(indexingState.isIndexing, indexingState.currentChunk, indexedChunkCount) {
        mutableStateOf<List<Pair<String, Int>>>(
            try {
                VectorStore.init(context)
                VectorStore.getIndexedFiles().map { kitab ->
                    kitab to VectorStore.getChunkCountByKitab(kitab)
                }
            } catch (_: Throwable) {
                emptyList()
            }
        )
    }

    val embeddingPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedEmbeddingUri = uri
            llamaViewModel.loadEmbeddingModel(uri)
        }
    }

    val indexKitabPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            llamaViewModel.startIndexingFiles(uris)
        }
    }

    LaunchedEffect(Unit) {
        BackgroundManager.ensureInitialized(context)
    }
    val backgroundState by BackgroundManager.state.collectAsStateWithLifecycle()
    var liveWallpaperDropdownExpanded by remember { mutableStateOf(false) }

    val isWebServerRunning by WebChatServer.isRunning.collectAsStateWithLifecycle()
    val webServerUrl by WebChatServer.serverUrl.collectAsStateWithLifecycle()
    val webServerError by WebChatServer.lastError.collectAsStateWithLifecycle()
    var isTogglingWebServer by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current

    val backgroundImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val saved = withContext(Dispatchers.IO) {
                    BackgroundManager.setBackgroundImage(context, uri)
                }
                if (saved) {
                    Toast.makeText(context, "Background aplikasi diperbarui", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Gagal menyimpan gambar background", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    var appThemeValue by remember(settings) { mutableStateOf(settings.appTheme) }
    var systemPromptText by remember(settings) { mutableStateOf(settings.systemPrompt) }
    var agentSystemPromptText by remember(settings) { mutableStateOf(settings.agentSystemPrompt) }
    var chatmlTemplateText by remember(settings) { mutableStateOf(settings.chatmlTemplate) }
    var maxTokensText by remember(settings) { mutableStateOf(settings.maxTokens.toString()) }
    var temperatureValue by remember(settings) { mutableStateOf(settings.temperature) }
    var topKValue by remember(settings) { mutableStateOf(settings.topK) }
    var nCtxText by remember(settings) { mutableStateOf(settings.nCtx.toString()) }
    var nThreadsText by remember(settings) { mutableStateOf(settings.nThreads.toString()) }
    var openRouterApiKeyText by remember(settings) { mutableStateOf(settings.openRouterApiKey) }
    var openRouterModelText by remember(settings) { mutableStateOf(settings.openRouterModel) }
    var isScriptCacheEnabled by remember(settings) { mutableStateOf(settings.isScriptCacheEnabled) }
    var isSafeModeEnabled by remember(settings) { mutableStateOf(settings.isSafeModeEnabled) }
    var isDynamicPlanningEnabled by remember(settings) { mutableStateOf(settings.isDynamicPlanningEnabled) }
    var staticPlanningMode by remember(settings) { mutableStateOf(settings.staticPlanningMode) }
    var agentToolMode by remember(settings) { mutableStateOf(settings.agentToolMode) }
    var toolModeDropdownExpanded by remember { mutableStateOf(false) }
    var toolCallFormat by remember(settings) { mutableStateOf(settings.toolCallFormat) }
    var toolCallFormatDropdownExpanded by remember { mutableStateOf(false) }
    val deviceCapability = remember(context) { DeviceCapabilityDetector.detect(context) }
    var validationErrorMessage by remember { mutableStateOf<String?>(null) }

    val parsedNCtx = nCtxText.toIntOrNull()
    val isNCtxError = parsedNCtx == null || parsedNCtx < 128
    val nCtxSupportingText = when {
        nCtxText.isBlank() || parsedNCtx == null -> "Masukkan angka minimal 128"
        parsedNCtx < 128 -> "Minimum 128"
        parsedNCtx <= 32768 -> "Semakin besar, semakin banyak RAM. Perlu reload model."
        else -> "⚠️ Nilai sangat besar. Kemungkinan gagal load di HP ini."
    }

    val parsedNThreads = nThreadsText.toIntOrNull()
    val isNThreadsError = parsedNThreads == null || parsedNThreads < 1
    val nThreadsSupportingText = when {
        nThreadsText.isBlank() || parsedNThreads == null -> "Masukkan angka minimal 1"
        parsedNThreads < 1 -> "Minimum 1"
        parsedNThreads <= 16 -> "Sesuaikan dengan jumlah core CPU HP"
        else -> "⚠️ Nilai sangat besar, bisa memperlambat."
    }

    val scrollState = rememberScrollState()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = LanguageManager.getString(context, "advanced_settings"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Section: Bahasa / Language Switcher
                val activeLanguage = LanguageManager.getCurrentLanguage(context)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("language_selection_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = LanguageManager.getString(context, "language_section_title"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = LanguageManager.getString(context, "language_section_desc"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        val languageOptions = listOf(
                            LanguageManager.LANG_ID to LanguageManager.getString(context, "language_id"),
                            LanguageManager.LANG_EN to LanguageManager.getString(context, "language_en")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            languageOptions.forEach { (langCode, langLabel) ->
                                val isLangSelected = activeLanguage == langCode
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            LanguageManager.setLanguage(context, langCode)
                                        }
                                        .padding(vertical = 4.dp)
                                        .testTag("language_radio_$langCode")
                                ) {
                                    RadioButton(
                                        selected = isLangSelected,
                                        onClick = {
                                            LanguageManager.setLanguage(context, langCode)
                                        }
                                    )
                                    Text(
                                        text = langLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isLangSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // Section: Tema Tampilan (Light / Dark Mode)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("theme_selection_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = LanguageManager.getString(context, "theme_section_title"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = LanguageManager.getString(context, "theme_section_desc"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        val themeList = listOf(
                            0 to LanguageManager.getString(context, "theme_system"),
                            1 to LanguageManager.getString(context, "theme_light"),
                            2 to LanguageManager.getString(context, "theme_dark")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            themeList.forEach { (mode, label) ->
                                val isSelected = appThemeValue == mode
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        appThemeValue = mode
                                        onThemePreviewChange(mode)
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    leadingIcon = {
                                        val icon = when (mode) {
                                            1 -> "☀️"
                                            2 -> "🌙"
                                            else -> "⚙️"
                                        }
                                        Text(icon, fontSize = 11.sp)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_chip_$mode")
                                )
                            }
                        }
                    }
                }

                // Section: Background / Wallpaper Aplikasi
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("background_wallpaper_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Background / Wallpaper",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        val liveWallpaperLabel = when (backgroundState.liveWallpaperType) {
                            BackgroundManager.LIVE_GRADIENT -> "Gradient"
                            BackgroundManager.LIVE_PARTICLE -> "Particle"
                            else -> "None"
                        }
                        val activeBgStatus = when {
                            backgroundState.hasCustomImage -> "Aktif: Gambar Galeri (background.jpg)"
                            backgroundState.liveWallpaperType != BackgroundManager.LIVE_NONE ->
                                "Aktif: Live Wallpaper ($liveWallpaperLabel)"
                            else -> "Aktif: Default (Planet Statis)"
                        }
                        Text(
                            text = activeBgStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("background_status_text")
                        )

                        Button(
                            onClick = { backgroundImagePickerLauncher.launch("image/*") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("pick_background_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Photo,
                                contentDescription = "Pilih Gambar dari Galeri",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pilih Gambar dari Galeri")
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Live Wallpaper",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { liveWallpaperDropdownExpanded = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("live_wallpaper_dropdown_button")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Live Wallpaper: $liveWallpaperLabel")
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = "Pilih Live Wallpaper"
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = liveWallpaperDropdownExpanded,
                                    onDismissRequest = { liveWallpaperDropdownExpanded = false }
                                ) {
                                    val liveOptions = listOf(
                                        BackgroundManager.LIVE_NONE to "None",
                                        BackgroundManager.LIVE_GRADIENT to "Gradient",
                                        BackgroundManager.LIVE_PARTICLE to "Particle"
                                    )
                                    liveOptions.forEach { (typeKey, label) ->
                                        DropdownMenuItem(
                                            text = { Text(label) },
                                            onClick = {
                                                liveWallpaperDropdownExpanded = false
                                                BackgroundManager.setLiveWallpaperType(context, typeKey)
                                                Toast.makeText(
                                                    context,
                                                    "Live Wallpaper: $label",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            modifier = Modifier.testTag("live_wallpaper_option_$typeKey")
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                BackgroundManager.clearBackground(context)
                                Toast.makeText(
                                    context,
                                    "Background direset ke default",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("reset_background_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Reset ke Default",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Reset ke Default")
                        }
                    }
                }

                // Section: Web Chat Server (LAN / WiFi)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("web_chat_server_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Aktifkan Web Server (Port 8080)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Bagikan chat AI ke perangkat lain di jaringan WiFi yang sama via browser.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = isWebServerRunning,
                                enabled = !isTogglingWebServer,
                                onCheckedChange = { enable ->
                                    isTogglingWebServer = true
                                    coroutineScope.launch {
                                        if (enable) {
                                            val ok = withContext(Dispatchers.IO) {
                                                WebChatServer.start(context) { prompt ->
                                                    llamaViewModel.generateForWeb(prompt)
                                                }
                                            }
                                            isTogglingWebServer = false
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
                                            isTogglingWebServer = false
                                            Toast.makeText(
                                                context,
                                                "Web Server dihentikan",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("web_chat_server_switch")
                            )
                        }

                        if (isWebServerRunning && webServerUrl.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Buka di browser teman:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                        Text(
                                            text = webServerUrl,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.testTag("web_chat_server_url_text")
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            clipboardManager.setText(AnnotatedString(webServerUrl))
                                            Toast.makeText(
                                                context,
                                                "Alamat disalin: $webServerUrl",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        modifier = Modifier.testTag("copy_web_server_url_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = "Salin alamat server",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }

                        if (!llamaState.isModelLoaded && ModelHandleHolder.handle == 0L) {
                            Text(
                                text = "Catatan: Muat model GGUF di Pengaturan Model agar browser bisa menerima balasan AI.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }

                        webServerError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("web_chat_server_error_text")
                            )
                        }
                    }
                }

                if (onOpenKotensorTrainer != null || onOpenKotensorChat != null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("kotensor_settings_card"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Kotensor (AI Training + Chat)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Modul Kotlin murni terpisah untuk preprocess dataset, native fine-tuning di perangkat, dan chat model fine-tuned.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                onOpenKotensorTrainer?.let { openTrainer ->
                                    Button(
                                        onClick = openTrainer,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("open_kotensor_trainer_button")
                                    ) {
                                        Text("Kotensor Trainer", fontSize = 12.sp)
                                    }
                                }
                                onOpenKotensorChat?.let { openChat ->
                                    OutlinedButton(
                                        onClick = openChat,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("open_kotensor_chat_button")
                                    ) {
                                        Text("Kotensor Chat", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                if (onOpenGameStudio != null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("game_studio_settings_card"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Game Studio (HTML/JS/Canvas AI)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Buat dan edit game HTML/JS/Canvas berdasarkan nomor baris dengan AI Lokal atau Cloud, lalu mainkan langsung via WebView.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onOpenGameStudio,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("open_game_studio_button")
                            ) {
                                Text("Buka Game Studio", fontSize = 13.sp)
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                // Field 1: System Prompt (Persona AI)
                OutlinedTextField(
                    value = systemPromptText,
                    onValueChange = { systemPromptText = it },
                    label = { Text("System Prompt (Persona AI)") },
                    minLines = 4,
                    maxLines = 10,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("advanced_system_prompt_input")
                )

                // Field 1b: Agent Prompt (Instruksi Shell)
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Agent Prompt (Instruksi Shell)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(
                            onClick = {
                                agentSystemPromptText = GenerationSettingsDefaults.DEFAULT_AGENT_SYSTEM_PROMPT
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier.testTag("reset_agent_prompt_button")
                        ) {
                            Text("Reset ke Default", fontSize = 11.sp)
                        }
                    }
                    OutlinedTextField(
                        value = agentSystemPromptText,
                        onValueChange = { agentSystemPromptText = it },
                        label = { Text("Agent Prompt (Instruksi Shell)") },
                        placeholder = {
                            Text("Instruksi perintah [SHELL] untuk mode Agent...")
                        },
                        supportingText = {
                            Text("Instruksi ini hanya dikirim ke AI jika mode Agent/Root diaktifkan.")
                        },
                        minLines = 5,
                        maxLines = 12,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("advanced_agent_system_prompt_input")
                    )
                }

                // Field 2: ChatML Template
                OutlinedTextField(
                    value = chatmlTemplateText,
                    onValueChange = { chatmlTemplateText = it },
                    label = { Text("ChatML Template") },
                    supportingText = {
                        Text("Gunakan {system} dan {user} sebagai placeholder")
                    },
                    minLines = 4,
                    maxLines = 10,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("advanced_chatml_template_input")
                )

                // Field 3: Max Tokens
                OutlinedTextField(
                    value = maxTokensText,
                    onValueChange = { newValue ->
                        val digitsOnly = newValue.filter { it.isDigit() }
                        maxTokensText = digitsOnly
                    },
                    label = { Text("Max Tokens (panjang output)") },
                    supportingText = {
                        Text("Range: 32 - 800512")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("advanced_max_tokens_input")
                )

                // Field 4: Temperature
                Column(modifier = Modifier.fillMaxWidth()) {
                    val formattedTemp = String.format(Locale.US, "%.1f", temperatureValue)
                    Text(
                        text = "Temperature: $formattedTemp",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Slider(
                        value = temperatureValue,
                        onValueChange = { raw ->
                            temperatureValue = ((raw * 10f).roundToInt() / 10f).coerceIn(0.0f, 2.0f)
                        },
                        valueRange = 0.0f..2.0f,
                        steps = 19,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("advanced_temperature_slider")
                    )
                    Text(
                        text = "0.0 = faktual, 1.0 = seimbang, 2.0 = kreatif",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Field 5: Top K
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Top K: $topKValue",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Slider(
                        value = topKValue.toFloat(),
                        onValueChange = { raw ->
                            topKValue = raw.roundToInt().coerceIn(0, 100)
                        },
                        valueRange = 0f..100f,
                        steps = 99,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("advanced_topk_slider")
                    )
                    Text(
                        text = "0 = disabled, 40 = default",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Field A: Context Size (nCtx) - OutlinedTextField tanpa batas atas
                OutlinedTextField(
                    value = nCtxText,
                    onValueChange = {
                        nCtxText = it
                        validationErrorMessage = null
                    },
                    label = { Text("Context Size (nCtx)") },
                    isError = isNCtxError,
                    supportingText = {
                        Text(nCtxSupportingText)
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("advanced_nctx_input")
                )

                // Field B: Jumlah Thread (nThreads) - OutlinedTextField tanpa batas atas
                OutlinedTextField(
                    value = nThreadsText,
                    onValueChange = {
                        nThreadsText = it
                        validationErrorMessage = null
                    },
                    label = { Text("Jumlah Thread") },
                    isError = isNThreadsError,
                    supportingText = {
                        Text(nThreadsSupportingText)
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("advanced_nthreads_input")
                )

                // Nasihat & Warning untuk user
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "💡 Nilai terlalu besar bisa gagal load. Kalau gagal, kurangi nilainya. Setelah ubah nilai ini, tekan Free Model lalu Load Model.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                // Section Baru: Model Embedding (untuk RAG)
                Text(
                    text = "Model Embedding (untuk RAG)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                val isEmbeddingLoaded =
                    llamaState.isEmbeddingLoaded || ModelHandleHolder.embeddingHandle != 0L

                Text(
                    text = "Model Embedding: ${if (isEmbeddingLoaded) "Siap" else "Belum dimuat"}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isEmbeddingLoaded) Color(0xFF34D399) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("embedding_status_text")
                )

                Text(
                    text = "Index: $indexedChunkCount chunks dari ${indexedFilesWithCounts.size} file",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("index_summary_text")
                )

                if (indexedFilesWithCounts.isNotEmpty()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("indexed_files_list_card"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            indexedFilesWithCounts.forEach { (kitabName, count) ->
                                Text(
                                    text = "📖 $kitabName ($count chunks)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        embeddingPickerLauncher.launch(
                            arrayOf("application/octet-stream", "application/x-gguf", "*/*")
                        )
                    },
                    enabled = !llamaState.isLoading && !indexingState.isIndexing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pick_embedding_model_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pilih File Model Embedding (.gguf)")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { llamaViewModel.loadEmbeddingModel(selectedEmbeddingUri) },
                        enabled = !llamaState.isLoading && !isEmbeddingLoaded,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("load_embedding_button")
                    ) {
                        Text("Load Embedding", fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = { llamaViewModel.freeEmbeddingModel() },
                        enabled = isEmbeddingLoaded && !indexingState.isIndexing,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("free_embedding_button")
                    ) {
                        Text("Free Embedding", fontSize = 12.sp)
                    }
                }

                OutlinedButton(
                    onClick = {
                        indexKitabPickerLauncher.launch(
                            arrayOf("text/plain", "text/*", "application/octet-stream")
                        )
                    },
                    enabled = isEmbeddingLoaded && !indexingState.isIndexing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("index_kitab_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Index File .txt")
                }

                if (indexingState.isIndexing) {
                    val progressFraction = if (indexingState.totalChunks > 0) {
                        (indexingState.currentChunk.toFloat() / indexingState.totalChunks.toFloat())
                            .coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("indexing_progress_bar")
                    )
                    Text(
                        text = "Memproses file ${indexingState.processedFiles}/${indexingState.totalFiles} — ${indexingState.currentFile} (chunk ${indexingState.currentChunk}/${indexingState.totalChunks})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.testTag("indexing_status_text")
                    )
                }

                indexingState.error?.let { idxErr ->
                    Text(
                        text = idxErr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                OutlinedButton(
                    onClick = {
                        VectorStore.init(context)
                        VectorStore.clearAll()
                        indexedChunkCount = 0
                        indexedFilesWithCounts = emptyList()
                        Toast.makeText(context, "Index kitab dihapus", Toast.LENGTH_SHORT).show()
                    },
                    enabled = !indexingState.isIndexing && indexedChunkCount > 0,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clear_index_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Hapus Index")
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                // Section: Custom Command Dictionary (Agent Loop)
                Text(
                    text = "Custom Command Dictionary",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = "Template aktif: ${commandTemplates.size} perintah",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (commandTemplates.isNotEmpty()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("command_templates_card"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            commandTemplates.take(5).forEach { template ->
                                Text(
                                    text = "⚡ `${template.commandPattern}`: ${template.description.ifEmpty { "Custom template" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (commandTemplates.size > 5) {
                                Text(
                                    text = "+ ${commandTemplates.size - 5} template lainnya",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        commandTemplatePickerLauncher.launch(
                            arrayOf("application/json", "text/plain", "*/*")
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_command_template_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import Template JSON")
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                // Section: Cloud AI (OpenRouter)
                Text(
                    text = LanguageManager.getString(context, "cloud_ai_title"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = LanguageManager.getString(context, "cloud_ai_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = openRouterApiKeyText,
                    onValueChange = { openRouterApiKeyText = it },
                    label = { Text("OpenRouter API Key") },
                    placeholder = { Text("sk-or-v1-...") },
                    supportingText = {
                        Text("Dapatkan key di openrouter.ai (opsional, untuk Cloud AI)")
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("openrouter_api_key_input")
                )

                OutlinedTextField(
                    value = openRouterModelText,
                    onValueChange = { openRouterModelText = it },
                    label = { Text("Model OpenRouter") },
                    placeholder = { Text("google/gemini-flash-1.5:free") },
                    supportingText = {
                        Text("Default: google/gemini-flash-1.5:free")
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("openrouter_model_input")
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                // Section: Cache Jawaban (Scripted)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("script_cache_settings_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = LanguageManager.getString(context, "script_cache_toggle"),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = isScriptCacheEnabled,
                                onCheckedChange = { isScriptCacheEnabled = it },
                                modifier = Modifier.testTag("script_cache_toggle_switch")
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = LanguageManager.getString(context, "script_cache_desc"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Section: Mode Aman (Sandbox Agent)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("safe_mode_settings_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Mode Aman (Sandbox)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = isSafeModeEnabled,
                                onCheckedChange = { isSafeModeEnabled = it },
                                modifier = Modifier.testTag("safe_mode_toggle_switch")
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Jika aktif, perintah [TOOL] run_shell yang mengandung rm, dd, format, atau mkfs akan meminta dialog konfirmasi terlebih dahulu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Section: Dynamic ReAct Planning
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dynamic_planning_settings_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Dynamic ReAct Planning",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = isDynamicPlanningEnabled,
                                onCheckedChange = { isDynamicPlanningEnabled = it },
                                modifier = Modifier.testTag("dynamic_planning_toggle_switch")
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isDynamicPlanningEnabled) {
                                "AI memperkirakan sendiri jumlah iterasi (3–50) via [PLAN] dan dapat meminta perpanjangan [EXTEND +N]."
                            } else {
                                "Nonaktif: gunakan batas iterasi statis (FAST / STANDARD / DEEP)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!isDynamicPlanningEnabled) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AgentPlanningMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = staticPlanningMode.equals(mode.name, ignoreCase = true),
                                        onClick = { staticPlanningMode = mode.name },
                                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("static_planning_mode_${mode.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }

                // Section: Mode Tool Agent (AI Lokal & Cloud)
                val resolvedActiveMode = if (agentToolMode.equals(DeviceCapabilityDetector.MODE_AUTO, ignoreCase = true)) {
                    deviceCapability.recommendedMode
                } else {
                    agentToolMode
                }
                val activeModeDisplayName = DeviceCapabilityDetector.getModeDisplayName(resolvedActiveMode)
                val activeModeToolCount = SettingsRepository.getToolCountForDisplay(resolvedActiveMode)
                val toolModeOptions = listOf(
                    DeviceCapabilityDetector.MODE_AUTO to "Auto (deteksi RAM)",
                    DeviceCapabilityDetector.MODE_ULTRA_LITE to "Ultra-Lite (5 tools, Ctx 512)",
                    DeviceCapabilityDetector.MODE_LITE to "Lite (8 tools, Ctx 1024)",
                    DeviceCapabilityDetector.MODE_STANDARD to "Standard (20 tools, Ctx 2048)",
                    DeviceCapabilityDetector.MODE_FULL to "Full (52 tools, Ctx 4096)",
                    DeviceCapabilityDetector.MODE_FLAGSHIP to "Flagship (52 tools, Ctx 8192)"
                )
                val selectedToolModeLabel = toolModeOptions.firstOrNull {
                    it.first.equals(agentToolMode, ignoreCase = true)
                }?.second ?: "Auto (deteksi RAM)"

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("agent_tool_mode_settings_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Mode Tool Agent",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { toolModeDropdownExpanded = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("agent_tool_mode_dropdown_button")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = selectedToolModeLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Pilih Mode Tool Agent"
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = toolModeDropdownExpanded,
                                onDismissRequest = { toolModeDropdownExpanded = false }
                            ) {
                                toolModeOptions.forEach { (modeKey, optionLabel) ->
                                    DropdownMenuItem(
                                        text = { Text(optionLabel) },
                                        onClick = {
                                            agentToolMode = modeKey
                                            toolModeDropdownExpanded = false
                                        },
                                        modifier = Modifier.testTag("agent_tool_mode_option_${modeKey.lowercase()}")
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "RAM: ${DeviceCapabilityDetector.formatRamLabel(deviceCapability.totalRamMb)} → Rekomendasi: ${DeviceCapabilityDetector.getModeDisplayName(deviceCapability.recommendedMode)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("agent_tool_mode_ram_info")
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Mode aktif: $activeModeDisplayName ($activeModeToolCount tools)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("agent_tool_mode_active_info")
                        )
                    }
                }

                // Section: Format Tool Calling
                val toolCallFormatOptions = listOf(
                    SettingsRepository.TOOL_FORMAT_TOOL to "[TOOL] (Default — teks sederhana)",
                    SettingsRepository.TOOL_FORMAT_JSON to "tool_calls (OpenAI JSON)",
                    SettingsRepository.TOOL_FORMAT_XML to "<tool_call> (XML)",
                    SettingsRepository.TOOL_FORMAT_AUTO to "Auto (deteksi otomatis)"
                )
                val selectedToolCallFormatLabel = toolCallFormatOptions.firstOrNull {
                    it.first.equals(toolCallFormat, ignoreCase = true)
                }?.second ?: "[TOOL] (Default — teks sederhana)"

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tool_call_format_settings_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Format Tool Calling",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { toolCallFormatDropdownExpanded = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("tool_call_format_dropdown_button")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = selectedToolCallFormatLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Pilih Format Tool Calling"
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = toolCallFormatDropdownExpanded,
                                onDismissRequest = { toolCallFormatDropdownExpanded = false }
                            ) {
                                toolCallFormatOptions.forEach { (formatKey, optionLabel) ->
                                    DropdownMenuItem(
                                        text = { Text(optionLabel) },
                                        onClick = {
                                            toolCallFormat = formatKey
                                            toolCallFormatDropdownExpanded = false
                                        },
                                        modifier = Modifier.testTag("tool_call_format_option_${formatKey.lowercase()}")
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val formatHelperText = when (toolCallFormat.uppercase()) {
                            SettingsRepository.TOOL_FORMAT_JSON -> "System prompt & parser menggunakan OpenAI JSON (tool_calls) dengan balasan role tool."
                            SettingsRepository.TOOL_FORMAT_XML -> "System prompt & parser menggunakan tag <tool_call>{...}</tool_call>."
                            SettingsRepository.TOOL_FORMAT_AUTO -> "Parser mencoba mendeteksi [TOOL], tool_calls JSON, dan <tool_call> XML secara otomatis."
                            else -> "Format teks sederhana paling kompatibel untuk model lokal & cloud."
                        }
                        Text(
                            text = formatHelperText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("tool_call_format_helper_text")
                        )
                    }
                }

                validationErrorMessage?.let { errMsg ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("advanced_validation_error_card"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = errMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // Tombol: "Reset ke Default"
                OutlinedButton(
                    onClick = {
                        onReset()
                        systemPromptText = GenerationSettingsDefaults.DEFAULT_SYSTEM_PROMPT
                        agentSystemPromptText = GenerationSettingsDefaults.DEFAULT_AGENT_SYSTEM_PROMPT
                        chatmlTemplateText = GenerationSettingsDefaults.DEFAULT_CHATML_TEMPLATE
                        maxTokensText = GenerationSettingsDefaults.DEFAULT_MAX_TOKENS.toString()
                        temperatureValue = GenerationSettingsDefaults.DEFAULT_TEMPERATURE
                        topKValue = GenerationSettingsDefaults.DEFAULT_TOP_K
                        nCtxText = GenerationSettingsDefaults.DEFAULT_N_CTX.toString()
                        nThreadsText = GenerationSettingsDefaults.DEFAULT_N_THREADS.toString()
                        openRouterApiKeyText = GenerationSettingsDefaults.DEFAULT_OPENROUTER_API_KEY
                        openRouterModelText = GenerationSettingsDefaults.DEFAULT_OPENROUTER_MODEL
                        isScriptCacheEnabled = GenerationSettingsDefaults.DEFAULT_IS_SCRIPT_CACHE_ENABLED
                        isSafeModeEnabled = GenerationSettingsDefaults.DEFAULT_IS_SAFE_MODE_ENABLED
                        isDynamicPlanningEnabled = GenerationSettingsDefaults.DEFAULT_IS_DYNAMIC_PLANNING_ENABLED
                        staticPlanningMode = GenerationSettingsDefaults.DEFAULT_STATIC_PLANNING_MODE
                        agentToolMode = GenerationSettingsDefaults.DEFAULT_AGENT_TOOL_MODE
                        toolCallFormat = GenerationSettingsDefaults.DEFAULT_TOOL_CALL_FORMAT
                        appThemeValue = GenerationSettingsDefaults.DEFAULT_APP_THEME
                        onThemePreviewChange(GenerationSettingsDefaults.DEFAULT_APP_THEME)
                        validationErrorMessage = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("advanced_reset_button")
                ) {
                    Text(LanguageManager.getString(context, "reset_default"))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val validNCtx = nCtxText.trim().toIntOrNull()
                    val validNThreads = nThreadsText.trim().toIntOrNull()

                    if (validNCtx == null || validNCtx < 128) {
                        val msg = "Context Size (nCtx) harus berupa angka valid minimal 128"
                        validationErrorMessage = msg
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    if (validNThreads == null || validNThreads < 1) {
                        val msg = "Jumlah Thread harus berupa angka valid minimal 1"
                        validationErrorMessage = msg
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    val parsedMaxTokens = maxTokensText.toIntOrNull()
                        ?.coerceIn(32, 800512)
                        ?: GenerationSettingsDefaults.DEFAULT_MAX_TOKENS

                    val finalSettings = GenerationSettings(
                        systemPrompt = systemPromptText.ifBlank {
                            GenerationSettingsDefaults.DEFAULT_SYSTEM_PROMPT
                        },
                        agentSystemPrompt = agentSystemPromptText,
                        chatmlTemplate = chatmlTemplateText.ifBlank {
                            GenerationSettingsDefaults.DEFAULT_CHATML_TEMPLATE
                        },
                        maxTokens = parsedMaxTokens,
                        temperature = ((temperatureValue * 10f).roundToInt() / 10f).coerceIn(0.0f, 2.0f),
                        topK = topKValue.coerceIn(0, 100),
                        nCtx = validNCtx,
                        nThreads = validNThreads,
                        appTheme = appThemeValue,
                        openRouterApiKey = openRouterApiKeyText.trim(),
                        openRouterModel = openRouterModelText.trim().ifBlank { GenerationSettingsDefaults.DEFAULT_OPENROUTER_MODEL },
                        isScriptCacheEnabled = isScriptCacheEnabled,
                        isSafeModeEnabled = isSafeModeEnabled,
                        isDynamicPlanningEnabled = isDynamicPlanningEnabled,
                        staticPlanningMode = staticPlanningMode,
                        agentMaxIterations = settings.agentMaxIterations,
                        agentToolMode = agentToolMode,
                        toolCallFormat = toolCallFormat
                    )
                    onSettingsChange(finalSettings)
                },
                modifier = Modifier.testTag("advanced_save_button")
            ) {
                Text(LanguageManager.getString(context, "save"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("advanced_cancel_button")
            ) {
                Text(LanguageManager.getString(context, "cancel"))
            }
        }
    )
}

private fun formatTanggal(timestamp: Long): String {
    return SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault()).format(Date(timestamp))
}

private fun formatSessionTimestamp(timestamp: Long): String {
    val nowCal = Calendar.getInstance()
    val msgCal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val isSameDay = nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
        nowCal.get(Calendar.DAY_OF_YEAR) == msgCal.get(Calendar.DAY_OF_YEAR)

    val pattern = if (isSameDay) "HH:mm" else "dd/MM"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestamp))
}

private fun formatBubbleTime(timestamp: Long): String {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentMemoryScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var memories by remember { mutableStateOf<List<MemoryEntry>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var showClearConfirm by remember { mutableStateOf(false) }

    BackHandler {
        onBack()
    }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            AgentMemoryRepository.getAll(context)
        }
        memories = loaded
        isLoading = false
    }

    val filteredMemories = remember(memories, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            memories
        } else {
            memories.filter { entry ->
                entry.key.lowercase().contains(q) ||
                    entry.value.lowercase().contains(q) ||
                    entry.type.lowercase().contains(q) ||
                    entry.tags.any { it.lowercase().contains(q) }
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = Color(0xFF070B14),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("memory_back_button")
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
                        text = "🧠 Memori Agent",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        ),
                        color = Color.White
                    )
                },
                actions = {
                    if (memories.isNotEmpty()) {
                        IconButton(
                            onClick = { showClearConfirm = true },
                            modifier = Modifier.testTag("memory_clear_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Hapus semua memori",
                                tint = CyberNeonMagenta
                            )
                        }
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
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Cari memori (key, fakta, tipe)...",
                        color = Color.White.copy(alpha = 0.5f)
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Cari memori",
                        tint = CyberNeonCyan
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Bersihkan pencarian",
                                tint = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyberNeonCyan,
                    unfocusedBorderColor = CyberBorderCyan,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = CyberNeonCyan
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("memory_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${filteredMemories.size} dari ${memories.size} memori tersimpan",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberNeonCyan.copy(alpha = 0.85f)
                )
                if (memories.isNotEmpty()) {
                    TextButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier.testTag("memory_clear_all_text_button")
                    ) {
                        Text(
                            text = "Hapus Semua",
                            color = CyberNeonMagenta,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = CyberNeonCyan)
                    }
                }
                filteredMemories.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Memory,
                                contentDescription = null,
                                tint = CyberNeonCyan.copy(alpha = 0.5f),
                                modifier = Modifier.size(56.dp)
                            )
                            Text(
                                text = if (memories.isEmpty()) {
                                    "Belum ada memori jangka panjang tersimpan.\nAI akan otomatis mengingat fakta penting dari percakapan atau saat menggunakan tool remember."
                                } else {
                                    "Tidak ada memori yang cocok dengan \"$searchQuery\"."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.7f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("memory_empty_text")
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("memory_lazy_column"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(
                            items = filteredMemories,
                            key = { it.id }
                        ) { entry ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = Color(0xFF0E1628)
                                ),
                                border = BorderStroke(1.dp, CyberBorderCyan),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("memory_item_${entry.key}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = entry.key,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                color = CyberNeonCyan,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Surface(
                                                color = CyberNeonCyan.copy(alpha = 0.15f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = entry.type,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CyberNeonCyan,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Surface(
                                                color = CyberNeonAmber.copy(alpha = 0.15f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "${(entry.importance * 100).roundToInt()}%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CyberNeonAmber,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        IconButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    withContext(Dispatchers.IO) {
                                                        AgentMemoryRepository.forget(context, entry.key)
                                                    }
                                                    memories = withContext(Dispatchers.IO) {
                                                        AgentMemoryRepository.getAll(context)
                                                    }
                                                }
                                            },
                                            modifier = Modifier.testTag("memory_delete_${entry.key}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Hapus memori ${entry.key}",
                                                tint = CyberNeonMagenta
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    Text(
                                        text = entry.value,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (entry.tags.isNotEmpty()) {
                                                entry.tags.joinToString(" • ") { "#$it" }
                                            } else {
                                                ""
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.55f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = formatTanggal(entry.updatedAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.5f)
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

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Hapus Semua Memori?") },
            text = {
                Text("Semua fakta dan preferensi yang tersimpan di Memori Agent akan dihapus permanen.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        coroutineScope.launch {
                            withContext(Dispatchers.IO) {
                                AgentMemoryRepository.clearAll(context)
                            }
                            memories = emptyList()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberNeonMagenta),
                    modifier = Modifier.testTag("memory_confirm_clear_all")
                ) {
                    Text("Hapus Semua", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirm = false },
                    modifier = Modifier.testTag("memory_cancel_clear_all")
                ) {
                    Text("Batal")
                }
            }
        )
    }
}
