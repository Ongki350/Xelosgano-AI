package com.example.ai

import android.annotation.SuppressLint
import android.net.http.SslError
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Water
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.games.BlockWorldObserver
import com.example.ai.games.BlockWorldSkillExecutor
import com.example.ai.games.BlockWorldSkillRepository
import com.example.ai.games.Skill
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

private object SkillResultCallbackRegistry {
    private val nextId = AtomicInteger(1)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<String>>()

    fun createRequest(): Pair<String, CompletableDeferred<String>> {
        val id = "skill_${nextId.getAndIncrement()}"
        val deferred = CompletableDeferred<String>()
        pending[id] = deferred
        return id to deferred
    }

    fun complete(requestId: String, resultJson: String) {
        pending.remove(requestId)?.complete(resultJson)
    }

    fun cancel(requestId: String) {
        pending.remove(requestId)?.cancel()
    }

    fun clearAll() {
        val all = pending.values.toList()
        pending.clear()
        all.forEach { it.complete("{\"success\":false,\"error\":\"WebView ditutup\"}") }
    }
}

private object BlueprintPickCallbackRegistry {
    @Volatile
    private var listener: ((Int, Int, Int) -> Unit)? = null

    fun setListener(cb: ((Int, Int, Int) -> Unit)?) {
        listener = cb
    }

    fun dispatch(x: Int, y: Int, z: Int) {
        listener?.invoke(x, y, z)
    }
}

private class BlockWorldJsBridge {
    @JavascriptInterface
    fun onGameState(stateJson: String) {
        BlockWorldRepository.updateState(stateJson)
    }

    @JavascriptInterface
    fun onSkillResult(requestId: String, resultJson: String) {
        SkillResultCallbackRegistry.complete(requestId, resultJson)
    }

    @JavascriptInterface
    fun onTargetPicked(x: Int, y: Int, z: Int) {
        BlueprintPickCallbackRegistry.dispatch(x, y, z)
    }
}

private fun registerWebViewSkillRunner(webView: WebView) {
    BlockWorldSkillExecutor.registerJsRunner { code ->
        val (reqId, deferred) = SkillResultCallbackRegistry.createRequest()
        val posted = webView.post {
            val quotedReqId = JSONObject.quote(reqId)
            val quotedCode = JSONObject.quote(code)
            val jsCall = "window.applySkillWithCallback($quotedReqId, $quotedCode);"
            webView.evaluateJavascript(jsCall, null)
        }
        if (!posted) {
            SkillResultCallbackRegistry.cancel(reqId)
            return@registerJsRunner "{\"success\":false,\"error\":\"WebView tidak aktif\"}"
        }
        withTimeoutOrNull(45_000L) {
            deferred.await()
        } ?: run {
            SkillResultCallbackRegistry.cancel(reqId)
            "{\"success\":false,\"error\":\"Timeout menunggu hasil skill async\"}"
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BlockWorldScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gameMeta = remember {
        BuiltInGameRegistry.findById(BuiltInGameRegistry.BLOCK_WORLD_ID)
    }
    val gameUrl = remember(gameMeta) {
        val assetDir = gameMeta?.assetPath ?: "games/block_world/"
        "file:///android_asset/${assetDir}index.html"
    }

    val currentState by BlockWorldRepository.currentState.collectAsStateWithLifecycle()
    val currentDecision by BlockWorldRepository.currentDecision.collectAsStateWithLifecycle()
    val currentTask by BlockWorldRepository.currentTask.collectAsStateWithLifecycle()
    val isAiRunning by BlockWorldRepository.isAiRunning.collectAsStateWithLifecycle()
    val decisionSeq by BlockWorldRepository.decisionSeq.collectAsStateWithLifecycle()
    val lastError by BlockWorldRepository.lastError.collectAsStateWithLifecycle()

    val skills by BlockWorldSkillRepository.skillsFlow.collectAsStateWithLifecycle()
    val autoSaveSkills by BlockWorldSkillRepository.autoSaveFlow.collectAsStateWithLifecycle()

    var taskInput by rememberSaveable { mutableStateOf(currentTask) }
    var useCloudAi by rememberSaveable { mutableStateOf(false) }
    var isPanelExpanded by rememberSaveable { mutableStateOf(true) }
    var showSkillLibrarySheet by rememberSaveable { mutableStateOf(false) }
    var showCraftingSheet by rememberSaveable { mutableStateOf(false) }
    var showFurnaceSheet by rememberSaveable { mutableStateOf(false) }
    var showFoodSheet by rememberSaveable { mutableStateOf(false) }
    var showEnchantSheet by rememberSaveable { mutableStateOf(false) }
    var showTradeSheet by rememberSaveable { mutableStateOf(false) }
    var showBossSheet by rememberSaveable { mutableStateOf(false) }
    var showArmorSheet by rememberSaveable { mutableStateOf(false) }
    var showBrewingSheet by rememberSaveable { mutableStateOf(false) }
    var showFarmingSheet by rememberSaveable { mutableStateOf(false) }
    var showRedstoneSheet by rememberSaveable { mutableStateOf(false) }
    var showBlueprintSheet by rememberSaveable { mutableStateOf(false) }
    var isPickingBlueprintTarget by remember { mutableStateOf(false) }
    val blueprintsList = remember(context) {
        BlockWorldBlueprintRepository.getAllBlueprints(context)
    }
    var selectedBlueprintName by rememberSaveable {
        mutableStateOf(blueprintsList.firstOrNull()?.name ?: "house_5x5")
    }
    var bpTargetX by rememberSaveable { mutableStateOf("32") }
    var bpTargetY by rememberSaveable { mutableStateOf("64") }
    var bpTargetZ by rememberSaveable { mutableStateOf("32") }
    var bpRotation by rememberSaveable { mutableStateOf(0) }
    var blueprintFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var isBuildingBlueprint by remember { mutableStateOf(false) }
    var stationFeedback by remember { mutableStateOf<String?>(null) }
    var endgameFeedback by remember { mutableStateOf<String?>(null) }
    var mechanicsFeedback by remember { mutableStateOf<String?>(null) }
    var skillTestFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var isTestingSkill by remember { mutableStateOf(false) }
    var observerJob by remember { mutableStateOf<Job?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val stevePos = remember(currentState) {
        runCatching {
            val pos = JSONObject(currentState).optJSONObject("steve")?.optJSONObject("pos")
            if (pos != null) {
                Triple(pos.optInt("x", 32), pos.optInt("y", 64), pos.optInt("z", 32))
            } else {
                Triple(32, 64, 32)
            }
        }.getOrElse { Triple(32, 64, 32) }
    }

    val statusLine = remember(currentState) {
        BlockWorldGameHelper.formatStateSummary(currentState)
    }
    val decisionLog = remember(currentDecision) {
        BlockWorldGameHelper.formatDecisionLog(currentDecision)
    }
    val mapSummary = remember(currentState) {
        BlockWorldGameHelper.parseMapSummary(currentState)
    }
    val toolsState = remember(currentState) {
        BlockWorldGameHelper.parseTools(currentState)
    }
    val miningProgress = remember(currentState) {
        BlockWorldGameHelper.parseMiningProgress(currentState)
    }
    val dropCount = remember(currentState) {
        BlockWorldGameHelper.parseDropCount(currentState)
    }
    val survivalState = remember(currentState) {
        BlockWorldGameHelper.parseSurvival(currentState)
    }
    val stationsState = remember(currentState) {
        BlockWorldGameHelper.parseStations(currentState)
    }
    val smeltingProgress = remember(currentState) {
        BlockWorldGameHelper.parseSmelting(currentState)
    }
    val inventoryMap = remember(currentState) {
        BlockWorldGameHelper.parseInventoryMap(currentState)
    }
    val armorState = remember(currentState) {
        BlockWorldGameHelper.parseArmor(currentState)
    }
    val xpState = remember(currentState) {
        BlockWorldGameHelper.parseXp(currentState)
    }
    val enchantState = remember(currentState) {
        BlockWorldGameHelper.parseEnchantments(currentState)
    }
    val tradesList = remember(currentState) {
        BlockWorldGameHelper.parseTrades(currentState)
    }
    val bossState = remember(currentState) {
        BlockWorldGameHelper.parseBoss(currentState)
    }
    val activePotions = remember(currentState) {
        BlockWorldGameHelper.parseActivePotions(currentState)
    }
    val potionStock = remember(currentState) {
        BlockWorldGameHelper.parsePotionStock(currentState)
    }
    val brewingProgress = remember(currentState) {
        BlockWorldGameHelper.parseBrewing(currentState)
    }
    val fishingProgress = remember(currentState) {
        BlockWorldGameHelper.parseFishing(currentState)
    }
    val seedsState = remember(currentState) {
        BlockWorldGameHelper.parseSeeds(currentState)
    }
    val cropsList = remember(currentState) {
        BlockWorldGameHelper.parseCrops(currentState)
    }
    val redstoneSummary = remember(currentState) {
        BlockWorldGameHelper.parseRedstone(currentState)
    }

    fun evalJsonMsg(jsExpr: String, onMsg: (String) -> Unit) {
        val webView = webViewRef ?: return
        webView.evaluateJavascript("JSON.stringify($jsExpr);") { raw ->
            val msg = runCatching {
                val decoded = org.json.JSONTokener(raw).nextValue().toString()
                val obj = JSONObject(decoded)
                obj.optString("msg").ifBlank { obj.optString("error", decoded) }
            }.getOrElse { raw ?: "Selesai" }
            onMsg(msg)
        }
    }

    fun stopAiLoop() {
        BlockWorldObserver.stopObserverLoop()
        observerJob?.cancel()
        observerJob = null
    }

    fun startAiLoop() {
        stopAiLoop()
        val effectiveTask = taskInput.trim().ifBlank { "bangun rumah dari kayu" }
        BlockWorldRepository.setTask(effectiveTask)
        observerJob = scope.launch {
            BlockWorldObserver.runObserverLoop(
                context = context,
                task = effectiveTask,
                intervalMs = 2000L,
                preferCloudAi = if (useCloudAi) true else null
            )
        }
    }

    BackHandler {
        when {
            isPickingBlueprintTarget -> {
                isPickingBlueprintTarget = false
                webViewRef?.evaluateJavascript("window.BlueprintEngine && window.BlueprintEngine.setPickMode(false);", null)
                showBlueprintSheet = true
            }
            showBlueprintSheet -> showBlueprintSheet = false
            showBrewingSheet -> showBrewingSheet = false
            showFarmingSheet -> showFarmingSheet = false
            showRedstoneSheet -> showRedstoneSheet = false
            showArmorSheet -> showArmorSheet = false
            showEnchantSheet -> showEnchantSheet = false
            showTradeSheet -> showTradeSheet = false
            showBossSheet -> showBossSheet = false
            showCraftingSheet -> showCraftingSheet = false
            showFurnaceSheet -> showFurnaceSheet = false
            showFoodSheet -> showFoodSheet = false
            showSkillLibrarySheet -> showSkillLibrarySheet = false
            else -> {
                stopAiLoop()
                onBack()
            }
        }
    }

    // Dispatch every new non-skill AI decision into WebView window.applyDecision(...)
    // Note: "use_skill" decisions are already executed by BlockWorldSkillExecutor via window.applySkill(...)
    LaunchedEffect(decisionSeq) {
        if (decisionSeq > 0L && currentDecision.isNotBlank()) {
            val isUseSkill = try {
                JSONObject(currentDecision).optString("action", "")
                    .equals("use_skill", ignoreCase = true)
            } catch (_: Throwable) {
                false
            }
            if (!isUseSkill) {
                val webView = webViewRef ?: return@LaunchedEffect
                val quotedJson = JSONObject.quote(currentDecision)
                webView.evaluateJavascript("window.applyDecision($quotedJson);", null)
            }
        }
    }

    DisposableEffect(Unit) {
        BlockWorldObserver.init(context)
        BlockWorldSkillRepository.getAllSkills(context)
        BlueprintPickCallbackRegistry.setListener { px, py, pz ->
            scope.launch {
                bpTargetX = px.toString()
                bpTargetY = py.toString()
                bpTargetZ = pz.toString()
                isPickingBlueprintTarget = false
                blueprintFeedback = true to "Target dipilih dari dunia: ($px, $py, $pz)"
                showBlueprintSheet = true
                webViewRef?.evaluateJavascript(
                    "window.BlueprintEngine && window.BlueprintEngine.previewBlueprint(${JSONObject.quote(selectedBlueprintName)}, {x:$px,y:$py,z:$pz}, $bpRotation);",
                    null
                )
            }
        }
        onDispose {
            stopAiLoop()
            BlueprintPickCallbackRegistry.setListener(null)
            SkillResultCallbackRegistry.clearAll()
            BlockWorldSkillExecutor.unregisterJsRunner()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("block_world_screen"),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = CyberDarkBase,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.SmartToy,
                            contentDescription = null,
                            tint = CyberNeonCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = gameMeta?.name ?: "Block World (Steve)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isAiRunning) "AI Mengontrol Steve" else "Sandbox 3D • ${skills.size} Skill",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isAiRunning) CyberNeonGreen else Color.White.copy(alpha = 0.65f),
                                maxLines = 1
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            stopAiLoop()
                            onBack()
                        },
                        modifier = Modifier.testTag("block_world_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali",
                            tint = CyberNeonCyan
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            blueprintFeedback = null
                            bpTargetX = stevePos.first.toString()
                            bpTargetY = stevePos.second.toString()
                            bpTargetZ = stevePos.third.toString()
                            showBlueprintSheet = true
                        },
                        modifier = Modifier.testTag("block_world_topbar_blueprint_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Architecture,
                            contentDescription = "Buka Blueprint Builder",
                            tint = CyberNeonGreen
                        )
                    }
                    IconButton(
                        onClick = {
                            skillTestFeedback = null
                            showSkillLibrarySheet = true
                        },
                        modifier = Modifier.testTag("block_world_topbar_skill_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Buka Skill Library",
                            tint = CyberNeonAmber
                        )
                    }
                    IconButton(
                        onClick = { isPanelExpanded = !isPanelExpanded },
                        modifier = Modifier.testTag("block_world_toggle_panel_button")
                    ) {
                        Icon(
                            imageVector = if (isPanelExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (isPanelExpanded) "Sembunyikan Panel Kontrol" else "Tampilkan Panel Kontrol",
                            tint = CyberNeonCyan
                        )
                    }
                    IconButton(
                        onClick = {
                            stopAiLoop()
                            webViewRef?.reload()
                        },
                        modifier = Modifier.testTag("block_world_reload_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Muat Ulang Dunia",
                            tint = CyberNeonCyan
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
                .background(CyberDarkBase)
        ) {
            // Full-screen Game WebView
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("block_world_webview"),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = true
                        settings.allowContentAccess = true
                        @Suppress("DEPRECATION")
                        settings.allowFileAccessFromFileURLs = true
                        @Suppress("DEPRECATION")
                        settings.allowUniversalAccessFromFileURLs = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true

                        addJavascriptInterface(BlockWorldJsBridge(), "Android")

                        webViewClient = object : WebViewClient() {
                            @SuppressLint("WebViewClientOnReceivedSslError")
                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: SslErrorHandler?,
                                error: SslError?
                            ) {
                                handler?.proceed()
                            }
                        }
                        webChromeClient = WebChromeClient()
                        loadUrl(gameUrl)
                        registerWebViewSkillRunner(this)
                        webViewRef = this
                    }
                }
            )

            // AI Control Overlay Panel (Top)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnimatedVisibility(visible = isPanelExpanded) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xDE070B14)
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isAiRunning) CyberNeonGreen.copy(alpha = 0.75f) else CyberBorderCyan
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("block_world_control_panel")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = taskInput,
                                onValueChange = {
                                    taskInput = it
                                    BlockWorldRepository.setTask(it)
                                },
                                label = { Text("Perintah / Tugas untuk Steve") },
                                placeholder = { Text("Contoh: bangun rumah dari kayu") },
                                singleLine = true,
                                enabled = !isAiRunning,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CyberNeonCyan,
                                    unfocusedBorderColor = CyberBorderCyan,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedLabelColor = CyberNeonCyan,
                                    unfocusedLabelColor = Color.White.copy(alpha = 0.7f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("block_world_task_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (isAiRunning) {
                                            stopAiLoop()
                                        } else {
                                            startAiLoop()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isAiRunning) CyberNeonMagenta else CyberNeonCyan,
                                        contentColor = if (isAiRunning) Color.White else CyberDarkBase
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("block_world_toggle_ai_button")
                                ) {
                                    Icon(
                                        imageVector = if (isAiRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isAiRunning) "Stop AI Kontrol" else "Mulai AI Kontrol",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                FilterChip(
                                    selected = useCloudAi,
                                    onClick = { useCloudAi = !useCloudAi },
                                    enabled = !isAiRunning,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Cloud,
                                            contentDescription = "Mode Cloud AI",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (useCloudAi) "Cloud" else "Auto",
                                            fontSize = 12.sp
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyberNeonMagenta.copy(alpha = 0.25f),
                                        selectedLabelColor = CyberNeonMagenta,
                                        selectedLeadingIconColor = CyberNeonMagenta,
                                        containerColor = CyberCardBg,
                                        labelColor = Color.White.copy(alpha = 0.8f),
                                        iconColor = Color.White.copy(alpha = 0.8f)
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("block_world_cloud_chip")
                                )
                            }

                            // Blueprint Builder Row
                            OutlinedButton(
                                onClick = {
                                    blueprintFeedback = null
                                    bpTargetX = stevePos.first.toString()
                                    bpTargetY = stevePos.second.toString()
                                    bpTargetZ = stevePos.third.toString()
                                    showBlueprintSheet = true
                                },
                                border = BorderStroke(1.dp, CyberNeonGreen.copy(alpha = 0.75f)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("block_world_open_blueprint_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Architecture,
                                    contentDescription = "Buka Blueprint Builder",
                                    tint = CyberNeonGreen,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Blueprint Builder (${blueprintsList.size} struktur)",
                                    color = CyberNeonGreen,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Skill Library & Auto-Save Skill Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        skillTestFeedback = null
                                        showSkillLibrarySheet = true
                                    },
                                    border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.75f)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("block_world_open_skill_library_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = CyberNeonAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Skill Library (${skills.size})",
                                        color = CyberNeonAmber,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (autoSaveSkills) CyberNeonGreen.copy(alpha = 0.12f) else CyberCardBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (autoSaveSkills) CyberNeonGreen.copy(alpha = 0.55f) else CyberBorderCyan.copy(alpha = 0.4f)
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            BlockWorldSkillRepository.setAutoSaveEnabled(context, !autoSaveSkills)
                                        }
                                        .testTag("block_world_autosave_toggle")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(end = 10.dp)
                                    ) {
                                        Checkbox(
                                            checked = autoSaveSkills,
                                            onCheckedChange = { enabled ->
                                                BlockWorldSkillRepository.setAutoSaveEnabled(context, enabled)
                                            },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = CyberNeonGreen,
                                                uncheckedColor = Color.White.copy(alpha = 0.6f),
                                                checkmarkColor = CyberDarkBase
                                            ),
                                            modifier = Modifier.testTag("block_world_autosave_checkbox")
                                        )
                                        Text(
                                            text = "Auto-Save",
                                            color = if (autoSaveSkills) CyberNeonGreen else Color.White.copy(alpha = 0.85f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            // Map Info Strip (Biome, Village, Caves, FPS) & Quick Teleport
                            Surface(
                                color = Color(0x990E1B2A),
                                border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.3f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("block_world_map_info_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Map: ${mapSummary.mapSizeLabel} • Biome: ${mapSummary.biome.replaceFirstChar { it.uppercase() }}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp
                                            ),
                                            color = CyberNeonAmber,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (mapSummary.fps > 0) {
                                            Text(
                                                text = "${mapSummary.fps} FPS",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 10.sp
                                                ),
                                                color = if (mapSummary.fps >= 20) CyberNeonGreen else CyberNeonMagenta
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${mapSummary.villageLabel} • ${mapSummary.cavesLabel}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp
                                        ),
                                        color = Color.White.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        webViewRef?.evaluateJavascript("window.teleportToVillage();", null)
                                    },
                                    border = BorderStroke(1.dp, CyberNeonCyan.copy(alpha = 0.55f)),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("block_world_teleport_village_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Home,
                                        contentDescription = "Teleport ke Desa",
                                        tint = CyberNeonCyan,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Ke Desa",
                                        color = CyberNeonCyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        webViewRef?.evaluateJavascript("window.teleportToCave(0);", null)
                                    },
                                    border = BorderStroke(1.dp, CyberNeonPurple.copy(alpha = 0.65f)),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("block_world_teleport_cave_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Landscape,
                                        contentDescription = "Teleport ke Gua",
                                        tint = Color(0xFFD0A9FF),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Ke Gua",
                                        color = Color(0xFFD0A9FF),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }

                            // Health & Hunger Bars
                            Surface(
                                color = Color(0x990E1B2A),
                                border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.28f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("block_world_survival_card")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SurvivalStatBar(
                                        icon = Icons.Default.Favorite,
                                        label = "HP ${survivalState.health}/${survivalState.maxHealth}",
                                        ratio = survivalState.health.toFloat() / survivalState.maxHealth.toFloat(),
                                        color = if (survivalState.health < 6) CyberNeonMagenta else Color(0xFFFF5C77),
                                        modifier = Modifier.weight(1f)
                                    )
                                    SurvivalStatBar(
                                        icon = Icons.Default.Restaurant,
                                        label = "Hunger ${survivalState.hunger}/${survivalState.maxHunger}",
                                        ratio = survivalState.hunger.toFloat() / survivalState.maxHunger.toFloat(),
                                        color = if (survivalState.hunger < 6) CyberNeonMagenta else CyberNeonAmber,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            // Big Red Boss HP Bar (visible whenever Ender Dragon is active)
                            AnimatedVisibility(visible = bossState.active) {
                                Surface(
                                    color = Color(0xDD2E0814),
                                    border = BorderStroke(1.5.dp, Color(0xFFFF2A5F)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            endgameFeedback = null
                                            showBossSheet = true
                                        }
                                        .testTag("block_world_boss_hp_card")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "BOSS: ${bossState.name} (Fase ${bossState.phase})",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp
                                                ),
                                                color = Color(0xFFFFB3C1),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "${bossState.hp}/${bossState.maxHp}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp
                                                ),
                                                color = Color(0xFFFF3D6E)
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { bossState.ratio },
                                            color = Color(0xFFFF2A5F),
                                            trackColor = Color.White.copy(alpha = 0.16f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(99.dp))
                                        )
                                    }
                                }
                            }

                            // Armor Slots + DEF + XP Bar Strip (tap to craft/equip armor)
                            Surface(
                                color = Color(0x990E1B2A),
                                border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.32f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        endgameFeedback = null
                                        showArmorSheet = true
                                    }
                                    .testTag("block_world_armor_xp_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Shield,
                                                contentDescription = "Armor dan Defense",
                                                tint = CyberNeonCyan,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "DEF ${armorState.defense} (${armorState.equippedCount}/4)",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 9.sp
                                                ),
                                                color = CyberNeonCyan,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "H:${armorState.helmetDurability} C:${armorState.chestplateDurability} L:${armorState.leggingsDurability} B:${armorState.bootsDurability}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 8.sp
                                                ),
                                                color = Color.White.copy(alpha = 0.68f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.width(110.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "Lv.${xpState.level} (${xpState.xp} XP)",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = CyberNeonGreen,
                                                maxLines = 1
                                            )
                                            LinearProgressIndicator(
                                                progress = { xpState.progressToNextLevel },
                                                color = CyberNeonGreen,
                                                trackColor = Color.White.copy(alpha = 0.14f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                                    .clip(RoundedCornerShape(99.dp))
                                            )
                                        }
                                    }
                                    if (!enchantState.isEmpty) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            enchantState.allLabels().take(4).forEach { label ->
                                                Surface(
                                                    color = CyberNeonPurple.copy(alpha = 0.24f),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = label,
                                                        fontSize = 8.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        color = Color(0xFFEDE0FF),
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Tools & Durability Strip
                            Surface(
                                color = Color(0x990E1B2A),
                                border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.28f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("block_world_tools_card")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ToolDurabilityChip(
                                        label = "Pickaxe",
                                        tool = toolsState.pickaxe,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ToolDurabilityChip(
                                        label = "Axe",
                                        tool = toolsState.axe,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (dropCount > 0) {
                                        Surface(
                                            color = CyberNeonAmber.copy(alpha = 0.18f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "Drop: $dropCount",
                                                color = CyberNeonAmber,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Contextual Station & Food Action Row (Craft, Smelt, Makan)
                            if (stationsState.nearCraftingTable || stationsState.nearFurnace || survivalState.food.total > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (stationsState.nearCraftingTable) {
                                        Button(
                                            onClick = {
                                                stationFeedback = null
                                                showCraftingSheet = true
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = CyberNeonAmber,
                                                contentColor = CyberDarkBase
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("block_world_craft_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Build,
                                                contentDescription = "Buka Crafting Table",
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Craft", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    }
                                    if (stationsState.nearFurnace) {
                                        Button(
                                            onClick = {
                                                stationFeedback = null
                                                showFurnaceSheet = true
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFFFF6B35),
                                                contentColor = Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("block_world_smelt_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.LocalFireDepartment,
                                                contentDescription = "Buka Furnace",
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Smelt", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    }
                                    if (survivalState.food.total > 0) {
                                        Button(
                                            onClick = { showFoodSheet = true },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = CyberNeonGreen,
                                                contentColor = CyberDarkBase
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("block_world_eat_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Restaurant,
                                                contentDescription = "Makan",
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Makan (${survivalState.food.total})", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    }
                                }
                            }

                            // Contextual Endgame Row (Enchant, Trade, Armor, Fight/Spawn Boss)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (stationsState.nearEnchantingTable) {
                                    Button(
                                        onClick = {
                                            endgameFeedback = null
                                            showEnchantSheet = true
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF9C6BFF),
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("block_world_enchant_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = "Buka Enchanting Table",
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Enchant", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                                if (stationsState.nearVillager) {
                                    Button(
                                        onClick = {
                                            endgameFeedback = null
                                            showTradeSheet = true
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF00B894),
                                            contentColor = CyberDarkBase
                                        ),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("block_world_trade_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Storefront,
                                            contentDescription = "Trade dengan Villager",
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Trade", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        endgameFeedback = null
                                        showArmorSheet = true
                                    },
                                    border = BorderStroke(1.dp, CyberNeonCyan.copy(alpha = 0.65f)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("block_world_armor_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Shield,
                                        contentDescription = "Buka Panel Armor",
                                        tint = CyberNeonCyan,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Armor", color = CyberNeonCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                Button(
                                    onClick = {
                                        endgameFeedback = null
                                        showBossSheet = true
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (bossState.active) Color(0xFFFF2A5F) else Color(0xFF7A1A35),
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("block_world_boss_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = if (bossState.active) "Lawan Boss" else "Boss Arena",
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = if (bossState.active) "Fight Boss" else "Boss",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }

                            // Active Potion Effect Chips
                            if (activePotions.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    activePotions.forEach { pot ->
                                        Surface(
                                            color = Color(0xCC2E1065),
                                            border = BorderStroke(1.dp, Color(0xFFC084FC).copy(alpha = 0.75f)),
                                            shape = RoundedCornerShape(99.dp)
                                        ) {
                                            Text(
                                                text = "${pot.type.replaceFirstChar { it.uppercase() }} ${pot.durationSec}s",
                                                fontSize = 9.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFF3E8FF),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Mechanics Row: Brew, Farm, Fish, Redstone
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = {
                                        mechanicsFeedback = null
                                        showBrewingSheet = true
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF7E22CE),
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("block_world_brew_button")
                                ) {
                                    Icon(imageVector = Icons.Default.Science, contentDescription = "Brewing Stand", modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Brew", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                Button(
                                    onClick = {
                                        mechanicsFeedback = null
                                        showFarmingSheet = true
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF65A30D),
                                        contentColor = CyberDarkBase
                                    ),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("block_world_farm_button")
                                ) {
                                    Icon(imageVector = Icons.Default.Eco, contentDescription = "Farming", modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Farm", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                Button(
                                    onClick = {
                                        webViewRef?.evaluateJavascript("window.fishInWater();", null)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF0284C7),
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("block_world_fish_button")
                                ) {
                                    Icon(imageVector = Icons.Default.Water, contentDescription = "Memancing", modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Fish", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                Button(
                                    onClick = {
                                        mechanicsFeedback = null
                                        showRedstoneSheet = true
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (redstoneSummary.viewMode) Color(0xFFDC2626) else Color(0xFF475569),
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("block_world_redstone_button")
                                ) {
                                    Icon(imageVector = Icons.Default.Bolt, contentDescription = "Redstone", modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("RS", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }

                            // Active Fishing Progress Bar
                            AnimatedVisibility(visible = fishingProgress.active) {
                                Surface(
                                    color = Color(0xCC082032),
                                    border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "Memancing... (${(fishingProgress.progress * 100).toInt()}%)",
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = Color(0xFF7DD3FC)
                                        )
                                        LinearProgressIndicator(
                                            progress = { fishingProgress.progress },
                                            color = Color(0xFF38BDF8),
                                            trackColor = Color.White.copy(alpha = 0.16f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(99.dp))
                                        )
                                    }
                                }
                            }

                            // Active Brewing Progress Bar
                            AnimatedVisibility(visible = brewingProgress.active) {
                                Surface(
                                    color = Color(0xCC240B36),
                                    border = BorderStroke(1.dp, Color(0xFFA855F7)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "Brewing ${brewingProgress.ingredient} → ${brewingProgress.output} (${(brewingProgress.progress * 100).toInt()}%)",
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = Color(0xFFD8B4FE)
                                        )
                                        LinearProgressIndicator(
                                            progress = { brewingProgress.progress },
                                            color = Color(0xFFA855F7),
                                            trackColor = Color.White.copy(alpha = 0.16f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(99.dp))
                                        )
                                    }
                                }
                            }

                            // Crop Growth Progress Indicator (first crop summary)
                            if (cropsList.isNotEmpty()) {
                                val topCrop = cropsList.maxByOrNull { it.stage } ?: cropsList.first()
                                Surface(
                                    color = Color(0x9912210E),
                                    border = BorderStroke(1.dp, Color(0xFF84CC16).copy(alpha = 0.55f)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "Kebun (${cropsList.size}): ${topCrop.type} ${topCrop.stage}/4${if (topCrop.mature) " (SIAP PANEN)" else ""}",
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = if (topCrop.mature) CyberNeonAmber else Color(0xFFBEF264)
                                        )
                                        LinearProgressIndicator(
                                            progress = { topCrop.ratio },
                                            color = if (topCrop.mature) CyberNeonAmber else Color(0xFF84CC16),
                                            trackColor = Color.White.copy(alpha = 0.14f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(99.dp))
                                        )
                                    }
                                }
                            }

                            // Active Mining Progress Bar
                            AnimatedVisibility(visible = miningProgress.active) {
                                Surface(
                                    color = Color(0xCC1E1608),
                                    border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("block_world_mining_progress_card")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Menambang ${miningProgress.blockType} (${miningProgress.toolUsed})",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 10.sp
                                                ),
                                                color = CyberNeonAmber,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "${(miningProgress.progress * 100).toInt()}%",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = CyberNeonCyan
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { miningProgress.progress },
                                            color = CyberNeonAmber,
                                            trackColor = Color.White.copy(alpha = 0.16f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(99.dp))
                                        )
                                    }
                                }
                            }

                            // Active Smelting Progress Bar
                            AnimatedVisibility(visible = smeltingProgress.active) {
                                Surface(
                                    color = Color(0xCC24120B),
                                    border = BorderStroke(1.dp, Color(0xFFFF8C42).copy(alpha = 0.75f)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("block_world_smelting_progress_card")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Memasak ${smeltingProgress.input} → ${smeltingProgress.output}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 10.sp
                                                ),
                                                color = Color(0xFFFFB27D),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "${(smeltingProgress.progress * 100).toInt()}%",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = CyberNeonAmber
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { smeltingProgress.progress },
                                            color = Color(0xFFFF8C42),
                                            trackColor = Color.White.copy(alpha = 0.16f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(99.dp))
                                        )
                                    }
                                }
                            }

                            // Status Line
                            Surface(
                                color = Color(0x99111C38),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = statusLine,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    ),
                                    color = CyberNeonCyan,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("block_world_status_text")
                                )
                            }

                            // Decision Log
                            Surface(
                                color = Color(0x991A1230),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = lastError?.let { "Error AI: $it" } ?: decisionLog,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    ),
                                    color = if (lastError != null) Color(0xFFFF758F) else CyberNeonGreen,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("block_world_decision_log")
                                )
                            }
                        }
                    }
                }
            }

            // Floating Banner while picking Blueprint Target in 3D World
            if (isPickingBlueprintTarget) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xEE070B14),
                    border = BorderStroke(1.5.dp, CyberNeonAmber),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 76.dp)
                        .testTag("blueprint_pick_target_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.TouchApp,
                            contentDescription = null,
                            tint = CyberNeonAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Ketuk blok di dunia untuk posisi target",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        OutlinedButton(
                            onClick = {
                                isPickingBlueprintTarget = false
                                webViewRef?.evaluateJavascript(
                                    "window.BlueprintEngine && window.BlueprintEngine.setPickMode(false);",
                                    null
                                )
                                showBlueprintSheet = true
                            },
                            border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.8f)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("blueprint_pick_cancel_button")
                        ) {
                            Text("Batal", color = CyberNeonAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showSkillLibrarySheet) {
        SkillLibraryBottomSheet(
            skills = skills,
            autoSaveSkills = autoSaveSkills,
            isTestingSkill = isTestingSkill,
            testFeedback = skillTestFeedback,
            onDismiss = { showSkillLibrarySheet = false },
            onToggleAutoSave = { enabled ->
                BlockWorldSkillRepository.setAutoSaveEnabled(context, enabled)
            },
            onTestSkill = { skill ->
                if (!isTestingSkill) {
                    isTestingSkill = true
                    skillTestFeedback = null
                    val defaultArgs = when (skill.id.lowercase()) {
                        "saveworldtozip" -> "quick_backup"
                        "makeworldfolder" -> "test_folder"
                        else -> ""
                    }
                    scope.launch {
                        val result = BlockWorldSkillExecutor.executeSkillDetailed(
                            context = context,
                            skill = skill,
                            args = defaultArgs
                        )
                        val ok = result.success && result.verified
                        skillTestFeedback = ok to if (ok) {
                            "${skill.name}: ${result.message}"
                        } else {
                            "${skill.name} gagal: ${result.message}"
                        }
                        BlockWorldRepository.updateDecision(
                            JSONObject().apply {
                                put("action", "use_skill")
                                put("skill_id", skill.id)
                                if (defaultArgs.isNotBlank()) put("args", defaultArgs)
                                put("reason", if (ok) "Test OK: ${result.message}" else "Test gagal: ${result.message}")
                            }.toString()
                        )
                        isTestingSkill = false
                    }
                }
            },
            onDeleteSkill = { skill ->
                BlockWorldSkillRepository.deleteSkill(context, skill.id)
                skillTestFeedback = true to "Skill '${skill.name}' dihapus."
            }
        )
    }

    if (showCraftingSheet) {
        CraftingTableBottomSheet(
            nearTable = stationsState.nearCraftingTable,
            inventory = inventoryMap,
            feedback = stationFeedback,
            onDismiss = { showCraftingSheet = false },
            onCraftFromGrid = { gridJson ->
                val webView = webViewRef ?: return@CraftingTableBottomSheet
                val quoted = JSONObject.quote(gridJson)
                webView.evaluateJavascript("JSON.stringify(window.craftFromGrid($quoted));") { raw ->
                    stationFeedback = runCatching {
                        JSONObject(org.json.JSONTokener(raw).nextValue().toString()).optString("msg", raw)
                    }.getOrElse { raw ?: "Selesai" }
                }
            },
            onCraftQuickRecipe = { recipeId ->
                val webView = webViewRef ?: return@CraftingTableBottomSheet
                val quoted = JSONObject.quote(recipeId)
                val fn = if (stationsState.nearCraftingTable) "window.craftAtTable" else "window.craft"
                webView.evaluateJavascript("JSON.stringify($fn($quoted));") { raw ->
                    stationFeedback = runCatching {
                        JSONObject(org.json.JSONTokener(raw).nextValue().toString()).optString("msg", raw)
                    }.getOrElse { raw ?: "Selesai" }
                }
            }
        )
    }

    if (showFurnaceSheet) {
        FurnaceBottomSheet(
            inventory = inventoryMap,
            food = survivalState.food,
            stations = stationsState,
            smelting = smeltingProgress,
            feedback = stationFeedback,
            onDismiss = { showFurnaceSheet = false },
            onStartSmelt = { input, fuel ->
                val webView = webViewRef ?: return@FurnaceBottomSheet
                val qi = JSONObject.quote(input)
                val qf = JSONObject.quote(fuel)
                stationFeedback = "Mulai memasak $input dengan $fuel..."
                webView.evaluateJavascript("window.smeltInFurnace($qi, $qf);", null)
            }
        )
    }

    if (showFoodSheet) {
        EatFoodBottomSheet(
            survival = survivalState,
            onDismiss = { showFoodSheet = false },
            onEat = { foodId ->
                val webView = webViewRef ?: return@EatFoodBottomSheet
                val q = JSONObject.quote(foodId)
                webView.evaluateJavascript("window.eatFood($q);", null)
            }
        )
    }

    if (showArmorSheet) {
        ArmorPanelBottomSheet(
            armor = armorState,
            nearCraftingTable = stationsState.nearCraftingTable,
            inventory = inventoryMap,
            feedback = endgameFeedback,
            onDismiss = { showArmorSheet = false },
            onCraftArmor = { slot, material ->
                evalJsonMsg("window.craftArmor(${JSONObject.quote(slot)}, ${JSONObject.quote(material)})") {
                    endgameFeedback = it
                }
            },
            onEquipArmor = { slot, armorName ->
                evalJsonMsg("window.equipArmor(${JSONObject.quote(slot)}, ${JSONObject.quote(armorName)})") {
                    endgameFeedback = it
                }
            }
        )
    }

    if (showEnchantSheet) {
        EnchantingTableBottomSheet(
            xpState = xpState,
            enchantments = enchantState,
            inventory = inventoryMap,
            nearEnchantingTable = stationsState.nearEnchantingTable,
            feedback = endgameFeedback,
            onDismiss = { showEnchantSheet = false },
            onEnchant = { item, enchant, level ->
                evalJsonMsg(
                    "window.enchantItem(${JSONObject.quote(item)}, ${JSONObject.quote(enchant)}, $level)"
                ) { endgameFeedback = it }
            }
        )
    }

    if (showTradeSheet) {
        VillagerTradeBottomSheet(
            villagerName = stationsState.villagerName,
            nearVillager = stationsState.nearVillager,
            trades = tradesList,
            inventory = inventoryMap,
            feedback = endgameFeedback,
            onDismiss = { showTradeSheet = false },
            onTrade = { tradeIndex ->
                evalJsonMsg("window.tradeWithVillager(null, $tradeIndex)") {
                    endgameFeedback = it
                }
            }
        )
    }

    if (showBossSheet) {
        BossFightBottomSheet(
            boss = bossState,
            survival = survivalState,
            armor = armorState,
            feedback = endgameFeedback,
            onDismiss = { showBossSheet = false },
            onSpawnBoss = {
                evalJsonMsg("window.spawnBoss()") { endgameFeedback = it }
            },
            onAttack = {
                evalJsonMsg("window.attackBoss()") { endgameFeedback = it }
            },
            onDodge = {
                evalJsonMsg("window.dodgeBoss()") { endgameFeedback = it }
            },
            onHeal = {
                evalJsonMsg("window.healInBoss()") { endgameFeedback = it }
            },
            onAutoFight = {
                endgameFeedback = "Menjalankan Auto Fight Boss (attack / dodge / heal)..."
                webViewRef?.evaluateJavascript("window.fightBoss();", null)
            }
        )
    }

    if (showBrewingSheet) {
        BrewingStandBottomSheet(
            brewing = brewingProgress,
            potionStock = potionStock,
            inventory = inventoryMap,
            nearBrewingStand = stationsState.nearBrewingStand,
            feedback = mechanicsFeedback,
            onDismiss = { showBrewingSheet = false },
            onBrew = { ingredient ->
                mechanicsFeedback = "Mulai meracik $ingredient (10 detik)..."
                webViewRef?.evaluateJavascript("window.brewPotion(${JSONObject.quote(ingredient)});", null)
            },
            onDrinkPotion = { type ->
                evalJsonMsg("window.drinkPotion(${JSONObject.quote(type)})") { mechanicsFeedback = it }
            }
        )
    }

    if (showFarmingSheet) {
        FarmingBottomSheet(
            seeds = seedsState,
            crops = cropsList,
            nearFarmland = stationsState.nearFarmland,
            boneMealCount = inventoryMap["bone_meal"] ?: 0,
            feedback = mechanicsFeedback,
            onDismiss = { showFarmingSheet = false },
            onTillSoil = {
                evalJsonMsg("window.tillSoil()") { mechanicsFeedback = it }
            },
            onPlant = { cropType ->
                evalJsonMsg("window.plantSeeds(null, ${JSONObject.quote(cropType)})") { mechanicsFeedback = it }
            },
            onHarvest = {
                evalJsonMsg("window.harvestCrops()") { mechanicsFeedback = it }
            },
            onBoneMeal = {
                evalJsonMsg("window.useBoneMeal()") { mechanicsFeedback = it }
            }
        )
    }

    if (showRedstoneSheet) {
        RedstoneBottomSheet(
            redstone = redstoneSummary,
            inventory = inventoryMap,
            feedback = mechanicsFeedback,
            onDismiss = { showRedstoneSheet = false },
            onToggleView = {
                evalJsonMsg("window.toggleRedstoneView()") { mechanicsFeedback = it }
            },
            onPlaceBlock = { type ->
                evalJsonMsg("window.placeRedstone(${JSONObject.quote(type)})") { mechanicsFeedback = it }
            },
            onToggleLever = {
                evalJsonMsg("window.activateLever()") { mechanicsFeedback = it }
            },
            onBuildPistonDoor = {
                evalJsonMsg("window.buildPistonDoor()") { mechanicsFeedback = it }
            }
        )
    }

    if (showBlueprintSheet) {
        BlueprintBuilderBottomSheet(
            blueprints = blueprintsList,
            selectedBlueprintName = selectedBlueprintName,
            onSelectBlueprint = { bp ->
                selectedBlueprintName = bp.name
                blueprintFeedback = null
            },
            targetX = bpTargetX,
            targetY = bpTargetY,
            targetZ = bpTargetZ,
            onTargetXChange = { bpTargetX = it },
            onTargetYChange = { bpTargetY = it },
            onTargetZChange = { bpTargetZ = it },
            rotationDeg = bpRotation,
            onRotationChange = { bpRotation = it },
            inventory = inventoryMap,
            stevePosLabel = "(${stevePos.first},${stevePos.second},${stevePos.third})",
            isBuilding = isBuildingBlueprint,
            feedback = blueprintFeedback,
            onUseStevePos = {
                bpTargetX = stevePos.first.toString()
                bpTargetY = stevePos.second.toString()
                bpTargetZ = stevePos.third.toString()
                blueprintFeedback = true to "Target diset ke posisi Steve (${stevePos.first}, ${stevePos.second}, ${stevePos.third})"
            },
            onPickInWorld = {
                showBlueprintSheet = false
                isPanelExpanded = false
                isPickingBlueprintTarget = true
                webViewRef?.evaluateJavascript(
                    "window.BlueprintEngine && window.BlueprintEngine.setPickMode(true);",
                    null
                )
            },
            onPreview = { bp, x, y, z, rot ->
                val webView = webViewRef ?: return@BlueprintBuilderBottomSheet
                val rawJson = BlockWorldBlueprintRepository.readRawBlueprintJson(context, bp.assetFile)
                if (rawJson != null) {
                    val qJson = JSONObject.quote(rawJson)
                    val qName = JSONObject.quote(bp.name)
                    val js = "(function(){ window.BlueprintEngine.registerBlueprint(JSON.parse($qJson)); return JSON.stringify(window.BlueprintEngine.previewBlueprint($qName, {x:$x,y:$y,z:$z}, $rot)); })()"
                    webView.evaluateJavascript(js) { raw ->
                        val msg = runCatching {
                            val decoded = org.json.JSONTokener(raw).nextValue().toString()
                            val obj = JSONObject(decoded)
                            obj.optString("msg").ifBlank { obj.optString("error", decoded) }
                        }.getOrElse { "Preview ditampilkan di dunia 3D" }
                        blueprintFeedback = true to msg
                    }
                } else {
                    blueprintFeedback = false to "Gagal membaca file blueprint ${bp.assetFile}"
                }
            },
            onBuild = { bp, x, y, z, rot ->
                val webView = webViewRef ?: return@BlueprintBuilderBottomSheet
                if (!isBuildingBlueprint) {
                    isBuildingBlueprint = true
                    blueprintFeedback = null
                    val rawJson = BlockWorldBlueprintRepository.readRawBlueprintJson(context, bp.assetFile)
                    if (rawJson != null) {
                        val qJson = JSONObject.quote(rawJson)
                        val qName = JSONObject.quote(bp.name)
                        val js = "(function(){ window.BlueprintEngine.registerBlueprint(JSON.parse($qJson)); return JSON.stringify(window.BlueprintEngine.applyBlueprint($qName, {x:$x,y:$y,z:$z}, $rot)); })()"
                        webView.evaluateJavascript(js) { raw ->
                            val parsed = runCatching {
                                val decoded = org.json.JSONTokener(raw).nextValue().toString()
                                val obj = JSONObject(decoded)
                                val ok = obj.optBoolean("success", false)
                                val msg = obj.optString("msg").ifBlank { obj.optString("error", decoded) }
                                ok to msg
                            }.getOrElse { false to (raw ?: "Gagal membangun blueprint") }
                            blueprintFeedback = parsed
                            isBuildingBlueprint = false
                        }
                    } else {
                        blueprintFeedback = false to "Gagal membaca file blueprint ${bp.assetFile}"
                        isBuildingBlueprint = false
                    }
                }
            },
            onDismiss = {
                showBlueprintSheet = false
                webViewRef?.evaluateJavascript(
                    "window.BlueprintEngine && window.BlueprintEngine.clearPreview();",
                    null
                )
            }
        )
    }
}

@Composable
private fun SurvivalStatBar(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    ratio: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        LinearProgressIndicator(
            progress = { ratio.coerceIn(0f, 1f) },
            color = color,
            trackColor = Color.White.copy(alpha = 0.14f),
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(99.dp))
        )
    }
}

@Composable
private fun ToolDurabilityChip(
    label: String,
    tool: ToolStatus?,
    modifier: Modifier = Modifier
) {
    val barColor = when {
        tool == null -> Color.White.copy(alpha = 0.2f)
        tool.ratio > 0.5f -> CyberNeonGreen
        tool.ratio > 0.2f -> CyberNeonAmber
        else -> CyberNeonMagenta
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Build,
                contentDescription = label,
                tint = if (tool != null) barColor else Color.White.copy(alpha = 0.4f),
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = if (tool != null) {
                    "$label (${tool.tier}) ${tool.durability}/${tool.maxDurability}"
                } else {
                    "$label: kosong"
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp
                ),
                color = if (tool != null) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.45f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        LinearProgressIndicator(
            progress = { tool?.ratio ?: 0f },
            color = barColor,
            trackColor = Color.White.copy(alpha = 0.14f),
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(99.dp))
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SkillLibraryBottomSheet(
    skills: List<Skill>,
    autoSaveSkills: Boolean,
    isTestingSkill: Boolean,
    testFeedback: Pair<Boolean, String>?,
    onDismiss: () -> Unit,
    onToggleAutoSave: (Boolean) -> Unit,
    onTestSkill: (Skill) -> Unit,
    onDeleteSkill: (Skill) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0D1426),
        contentColor = Color.White,
        modifier = Modifier.testTag("skill_library_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = CyberNeonAmber,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Skill Library (Voyager)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        val zipSkillCount = skills.count { BlockWorldSkillRepository.isZipSkill(it.id) }
                        val jsSkillCount = skills.size - zipSkillCount
                        Text(
                            text = if (zipSkillCount > 0) {
                                "${skills.size} skill ($jsSkillCount JS • $zipSkillCount ZIP & Folder)"
                            } else {
                                "${skills.size} skill JavaScript tersimpan untuk Steve"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_skill_library_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup Skill Library",
                        tint = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            // Auto-Save Skill Option inside sheet
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CyberCardBg,
                border = BorderStroke(
                    1.dp,
                    if (autoSaveSkills) CyberNeonGreen.copy(alpha = 0.55f) else CyberBorderCyan.copy(alpha = 0.35f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onToggleAutoSave(!autoSaveSkills) }
                    .testTag("skill_sheet_autosave_row")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = autoSaveSkills,
                        onCheckedChange = onToggleAutoSave,
                        colors = CheckboxDefaults.colors(
                            checkedColor = CyberNeonGreen,
                            uncheckedColor = Color.White.copy(alpha = 0.6f),
                            checkmarkColor = CyberDarkBase
                        ),
                        modifier = Modifier.testTag("skill_sheet_autosave_checkbox")
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Save Skill",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (autoSaveSkills) CyberNeonGreen else Color.White
                        )
                        Text(
                            text = "Simpan otomatis rangkaian aksi AI yang berhasil sebagai skill baru",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                }
            }

            if (testFeedback != null) {
                val (ok, msg) = testFeedback
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (ok) CyberNeonGreen.copy(alpha = 0.14f) else CyberNeonMagenta.copy(alpha = 0.16f),
                    border = BorderStroke(
                        1.dp,
                        if (ok) CyberNeonGreen.copy(alpha = 0.6f) else CyberNeonMagenta.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skill_test_feedback_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = if (ok) CyberNeonGreen else Color(0xFFFF758F),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ok) CyberNeonGreen else Color(0xFFFFB3C1),
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = CyberBorderCyan.copy(alpha = 0.3f))

            if (skills.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "Belum ada skill tersimpan",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                        Text(
                            text = "Aktifkan Auto-Save agar AI menyimpan skill setelah berhasil.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.5f)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .testTag("skill_library_list"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items = skills, key = { it.id }) { skill ->
                        SkillItemCard(
                            skill = skill,
                            isTesting = isTestingSkill,
                            onTest = { onTestSkill(skill) },
                            onDelete = { onDeleteSkill(skill) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SkillItemCard(
    skill: Skill,
    isTesting: Boolean,
    onTest: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
        border = BorderStroke(1.dp, CyberBorderCyan.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("skill_card_${skill.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val isZip = BlockWorldSkillRepository.isZipSkill(skill.id)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = skill.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isZip) CyberNeonAmber else CyberNeonCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isZip) {
                            Surface(
                                color = CyberNeonAmber.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, CyberNeonAmber.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "ZIP/Folder",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = CyberNeonAmber,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "id: ${skill.id}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        ),
                        color = Color.White.copy(alpha = 0.5f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = CyberNeonGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, CyberNeonGreen.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "✓ ${skill.successCount}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = CyberNeonGreen,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        color = CyberNeonMagenta.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, CyberNeonMagenta.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "✗ ${skill.failureCount}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = Color(0xFFFF758F),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (skill.description.isNotBlank()) {
                Text(
                    text = skill.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }

            Surface(
                color = Color(0x99070B14),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = skill.code,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    ),
                    color = Color(0xFF9BE7FF),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onTest,
                    enabled = !isTesting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberNeonCyan,
                        contentColor = CyberDarkBase
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("skill_test_button_${skill.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Test ${skill.name}",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isTesting) "Menjalankan..." else "Test",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                OutlinedButton(
                    onClick = onDelete,
                    border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("skill_delete_button_${skill.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Hapus ${skill.name}",
                        tint = Color(0xFFFF758F),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Hapus",
                        color = Color(0xFFFF758F),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
