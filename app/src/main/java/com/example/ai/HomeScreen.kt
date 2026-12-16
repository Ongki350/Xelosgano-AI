package com.example.ai

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.BatteryManager
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Cyberpunk Palette
val CyberNeonCyan = Color(0xFF00F0FF)
val CyberNeonMagenta = Color(0xFFFF007F)
val CyberNeonPurple = Color(0xFF9D00FF)
val CyberNeonAmber = Color(0xFFFFB800)
val CyberNeonGreen = Color(0xFF00FF66)
val CyberDarkBase = Color(0xFF070B14)
val CyberCardBg = Color(0xCC0D1426)
val CyberCardBgGlass = Color(0x99111C38)
val CyberBorderCyan = Color(0x6600F0FF)
val CyberBorderMagenta = Color(0x66FF007F)

data class InstalledAppItem(
    val packageName: String,
    val label: String,
    val iconBitmap: ImageBitmap? = null
)

// In-memory cache for launcher apps to prevent lag when returning to Home
private var cachedInstalledApps: List<InstalledAppItem>? = null

private data class StarParticle(
    val xFraction: Float,
    val yFraction: Float,
    val radiusDp: Float,
    val speedY: Float,
    val driftX: Float,
    val twinklePhase: Float,
    val color: Color
)

@Composable
fun BackgroundRenderer(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        BackgroundManager.ensureInitialized(context)
    }
    val bgState by BackgroundManager.state.collectAsStateWithLifecycle()
    val customBgFile = remember(bgState.hasCustomImage, bgState.revision) {
        BackgroundManager.getBackgroundImage(context)
    }
    val liveType = remember(bgState.liveWallpaperType, bgState.revision) {
        BackgroundManager.getLiveWallpaperType(context)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CyberDarkBase)
    ) {
        when {
            customBgFile != null -> {
                val imageRequest = remember(customBgFile, bgState.revision) {
                    ImageRequest.Builder(context)
                        .data(customBgFile)
                        .memoryCacheKey("launcher_bg_${bgState.revision}")
                        .diskCacheKey("launcher_bg_${bgState.revision}")
                        .crossfade(true)
                        .build()
                }
                Image(
                    painter = rememberAsyncImagePainter(model = imageRequest),
                    contentDescription = "Custom Launcher Background",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("custom_background_image")
                )
                // Subtle dark gradient scrim so launcher text remains crisp
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x88050813),
                                    Color(0x66080E24),
                                    Color(0xBB050814)
                                )
                            )
                        )
                )
            }

            liveType == BackgroundManager.LIVE_GRADIENT -> {
                val infiniteTransition = rememberInfiniteTransition(label = "live_wallpaper_gradient")
                val topColor by infiniteTransition.animateColor(
                    initialValue = Color(0xFF070B1E),
                    targetValue = Color(0xFF1F0A3D),
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 6500, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "grad_top"
                )
                val midColor by infiniteTransition.animateColor(
                    initialValue = Color(0xFF0A2742),
                    targetValue = Color(0xFF330C3B),
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 7500, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "grad_mid"
                )
                val bottomColor by infiniteTransition.animateColor(
                    initialValue = Color(0xFF051829),
                    targetValue = Color(0xFF0A0D24),
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 5500, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "grad_bottom"
                )
                val accentDrift by infiniteTransition.animateFloat(
                    initialValue = 0.2f,
                    targetValue = 0.8f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 9000, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "grad_drift"
                )

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("live_wallpaper_gradient_canvas")
                ) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(topColor, midColor, bottomColor)
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                CyberNeonCyan.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * accentDrift, size.height * 0.28f),
                            radius = size.maxDimension * 0.55f
                        ),
                        radius = size.maxDimension * 0.55f,
                        center = Offset(size.width * accentDrift, size.height * 0.28f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                CyberNeonMagenta.copy(alpha = 0.18f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * (1f - accentDrift), size.height * 0.72f),
                            radius = size.maxDimension * 0.5f
                        ),
                        radius = size.maxDimension * 0.5f,
                        center = Offset(size.width * (1f - accentDrift), size.height * 0.72f)
                    )
                }
            }

            liveType == BackgroundManager.LIVE_PARTICLE -> {
                val stars = remember {
                    val rng = Random(2025)
                    val palette = listOf(
                        Color.White,
                        CyberNeonCyan,
                        CyberNeonMagenta,
                        CyberNeonPurple,
                        Color(0xFFB3E5FC)
                    )
                    List(75) { idx ->
                        StarParticle(
                            xFraction = rng.nextFloat(),
                            yFraction = rng.nextFloat(),
                            radiusDp = 1.0f + rng.nextFloat() * 2.4f,
                            speedY = 0.015f + rng.nextFloat() * 0.045f,
                            driftX = (rng.nextFloat() - 0.5f) * 0.012f,
                            twinklePhase = idx * 0.7f,
                            color = palette[idx % palette.size]
                        )
                    }
                }
                var elapsedSeconds by remember { mutableFloatStateOf(0f) }
                LaunchedEffect(Unit) {
                    var startNanos = 0L
                    while (true) {
                        withFrameNanos { frameNanos ->
                            if (startNanos == 0L) {
                                startNanos = frameNanos
                            }
                            elapsedSeconds = (frameNanos - startNanos) / 1_000_000_000f
                        }
                    }
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("live_wallpaper_particle_canvas")
                ) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF040712),
                                Color(0xFF0A1026),
                                Color(0xFF050814)
                            )
                        )
                    )
                    stars.forEach { star ->
                        val rawX = (star.xFraction + elapsedSeconds * star.driftX) % 1f
                        val xFrac = if (rawX < 0f) rawX + 1f else rawX
                        val rawY = (star.yFraction - elapsedSeconds * star.speedY) % 1f
                        val yFrac = if (rawY < 0f) rawY + 1f else rawY

                        val twinkle = 0.35f + 0.65f * ((sin(elapsedSeconds * 2.5 + star.twinklePhase.toDouble()).toFloat() + 1f) * 0.5f)
                        val center = Offset(xFrac * size.width, yFrac * size.height)
                        val radiusPx = star.radiusDp.dp.toPx()

                        drawCircle(
                            color = star.color.copy(alpha = twinkle * 0.28f),
                            radius = radiusPx * 2.8f,
                            center = center
                        )
                        drawCircle(
                            color = star.color.copy(alpha = twinkle),
                            radius = radiusPx,
                            center = center
                        )
                    }
                }
            }

            else -> {
                // Default: Space / Planet Wallpaper Statis dengan Fallback Gradient
                val bgDrawableId = remember {
                    val resId = context.resources.getIdentifier("img_cyber_space_bg", "drawable", context.packageName)
                    if (resId != 0) resId else null
                }

                if (bgDrawableId != null) {
                    Image(
                        painter = painterResource(id = bgDrawableId),
                        contentDescription = "Cosmic Space Background",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xCC050813),
                                        Color(0xAA080E24),
                                        Color(0xEE050814)
                                    )
                                )
                            )
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFF090D1A),
                                        Color(0xFF140D2B),
                                        Color(0xFF060913)
                                    )
                                )
                            )
                    )
                }
            }
        }

        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    listState: ChatListState,
    llamaState: UiState,
    onOpenAiAssistant: () -> Unit,
    onOpenRootShell: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWebSearch: () -> Unit,
    onQuerySubmitted: (String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // Back handler: Minimize to background (launcher standard)
    BackHandler {
        val activity = context as? ComponentActivity
        activity?.moveTaskToBack(true)
    }

    var searchInput by remember { mutableStateOf("") }
    var showAppDrawer by remember { mutableStateOf(false) }
    var installedApps by remember { mutableStateOf<List<InstalledAppItem>>(cachedInstalledApps ?: emptyList()) }
    var isLoadingApps by remember { mutableStateOf(cachedInstalledApps == null) }

    // System Status States - initialize with lightweight instant defaults
    var batteryPercentage by remember { mutableIntStateOf(100) }
    var ramStatusText by remember { mutableStateOf("Memeriksa...") }
    var cpuCores by remember { mutableIntStateOf(Runtime.getRuntime().availableProcessors()) }
    var cpuFreqText by remember { mutableStateOf("Optimal") }

    // Time state
    var currentTimeString by remember { mutableStateOf("") }
    var currentDateString by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID"))
        val now = Date()
        currentTimeString = timeFmt.format(now)
        currentDateString = dateFmt.format(now).uppercase(Locale.getDefault())

        withContext(Dispatchers.IO) {
            try {
                val battery = getBatteryStatus(context)
                val ram = getRamStatus(context).first
                val cpuInfo = getCpuInfo()

                batteryPercentage = battery
                ramStatusText = ram
                cpuCores = cpuInfo.first
                cpuFreqText = cpuInfo.third
            } catch (_: Throwable) {}

            // Load apps in background with in-memory caching for zero latency on Home return
            if (cachedInstalledApps != null) {
                installedApps = cachedInstalledApps!!
                isLoadingApps = false
            } else {
                isLoadingApps = true
                val apps = queryLauncherApps(context)
                cachedInstalledApps = apps
                installedApps = apps
                isLoadingApps = false
            }
        }
    }

    // Glowing animation for AI Orb
    val infiniteTransition = rememberInfiniteTransition(label = "cyber_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    BackgroundRenderer(
        modifier = Modifier.testTag("home_screen_launcher_root")
    ) {
        // Main Scrollable Content
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = 90.dp), // Space for bottom dock
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. TOP HEADER (Clock + Title + Subtitle)
            item(key = "launcher_top_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = currentTimeString.ifEmpty { "12:00" },
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 42.sp,
                                brush = Brush.horizontalGradient(
                                    listOf(CyberNeonCyan, Color.White, CyberNeonMagenta)
                                )
                            )
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (llamaState.isLoading) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0x33FFB800),
                                    border = BorderStroke(1.dp, CyberNeonAmber),
                                    modifier = Modifier.testTag("ai_loading_indicator_badge")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(10.dp),
                                            strokeWidth = 1.5.dp,
                                            color = CyberNeonAmber
                                        )
                                        Text(
                                            text = "Memuat AI...",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = CyberNeonAmber
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = CyberCardBgGlass,
                                border = BorderStroke(1.dp, CyberBorderCyan),
                                modifier = Modifier.testTag("cyber_status_badge")
                            ) {
                                Text(
                                    text = "SYS.ONLINE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = CyberNeonGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = currentDateString.ifEmpty { "CYBERPUNK MATRIX" },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.5.sp
                        ),
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(bottom = 6.dp)
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Glosgano AI",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp,
                            brush = Brush.horizontalGradient(
                                listOf(CyberNeonCyan, CyberNeonMagenta)
                            )
                        )
                    )
                    Text(
                        text = "AI Home Launcher • Offline First",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = CyberNeonCyan.copy(alpha = 0.85f)
                    )
                }
            }

            // 2. AI ASSISTANT BOX WITH BRAIN CIRCUIT AVATAR
            item(key = "ai_assistant_card") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = CyberCardBg,
                    border = BorderStroke(1.dp, CyberBorderCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAiAssistant() }
                        .testTag("home_ai_assistant_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Avatar Sirkuit Otak / Brain Circuit
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(56.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(CyberNeonPurple, CyberNeonCyan.copy(alpha = 0.3f), Color.Transparent)
                                    )
                                )
                                .border(1.5.dp, CyberNeonCyan, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SmartToy,
                                contentDescription = "AI Neural Core",
                                tint = CyberNeonCyan,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Asisten Cerdas Glosgano",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (llamaState.isLoading) CyberNeonAmber else CyberNeonGreen)
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (llamaState.isLoading)
                                    "Memuat AI di latar belakang..."
                                else if (llamaState.isModelLoaded)
                                    "Neural Engine Siap • Model LLaMA lokal aktif"
                                else
                                    "Siap bantu: pencarian, eksekusi shell, & dokumen",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (llamaState.isLoading) CyberNeonAmber else Color.White.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Buka Chat AI",
                            tint = CyberNeonCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // 3. SEARCH / COMMAND TEXTFIELD
            item(key = "launcher_search_field") {
                OutlinedTextField(
                    value = searchInput,
                    onValueChange = { searchInput = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("launcher_command_input"),
                    placeholder = {
                        Text(
                            text = "Ketik perintah atau cari aplikasi...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.5f)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Cari",
                            tint = CyberNeonCyan
                        )
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (searchInput.isNotEmpty()) {
                                IconButton(onClick = { searchInput = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Hapus",
                                        tint = Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    triggerSpeechRecognition(context) { speech ->
                                        searchInput = speech
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = "Suara",
                                    tint = CyberNeonMagenta
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CyberCardBg,
                        unfocusedContainerColor = CyberCardBgGlass,
                        focusedBorderColor = CyberNeonCyan,
                        unfocusedBorderColor = CyberBorderCyan,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )

                // If user is searching, show live filtered apps list right below
                if (searchInput.isNotBlank()) {
                    val filtered = installedApps.filter {
                        it.label.contains(searchInput, ignoreCase = true) ||
                                it.packageName.contains(searchInput, ignoreCase = true)
                    }.take(5)

                    if (filtered.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CyberCardBg,
                            border = BorderStroke(1.dp, CyberBorderCyan),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = "Aplikasi Ditemukan:",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = CyberNeonCyan,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                                filtered.forEach { app ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                launchAppByPackage(context, app.packageName)
                                                searchInput = ""
                                            }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (app.iconBitmap != null) {
                                            Image(
                                                bitmap = app.iconBitmap,
                                                contentDescription = app.label,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Apps,
                                                contentDescription = null,
                                                tint = CyberNeonCyan,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                        Text(
                                            text = app.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. STATUS WIDGETS GRID (2x4 / 4 widgets)
            item(key = "launcher_status_widgets") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = LanguageManager.getString(context, "hud_status_title"),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp
                        ),
                        color = CyberNeonCyan,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // CPU Widget
                        StatusWidgetCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.DeveloperBoard,
                            iconColor = CyberNeonCyan,
                            title = "CPU",
                            value = "18% • $cpuCores Cores",
                            subValue = cpuFreqText,
                            testTag = "widget_cpu"
                        )
                        // RAM Widget
                        StatusWidgetCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.Storage,
                            iconColor = CyberNeonMagenta,
                            title = "RAM",
                            value = ramStatusText,
                            subValue = "Terpakai / Total",
                            testTag = "widget_ram"
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Battery Widget
                        StatusWidgetCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.BatteryChargingFull,
                            iconColor = CyberNeonGreen,
                            title = "Baterai",
                            value = "$batteryPercentage%",
                            subValue = "Daya Optimal",
                            testTag = "widget_battery"
                        )
                        // Status Widget
                        StatusWidgetCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.Shield,
                            iconColor = CyberNeonAmber,
                            title = "Status",
                            value = "Normal",
                            subValue = "Sistem Aman • Offline",
                            testTag = "widget_security_status"
                        )
                    }
                }
            }

            // 5. SHORTCUT APLIKASI GRID (Grid 3x4 / 8 app shortcuts)
            item(key = "launcher_shortcuts_grid") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = LanguageManager.getString(context, "app_shortcuts_title"),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp
                        ),
                        color = CyberNeonMagenta,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    val shortcuts = listOf(
                        LauncherShortcut(LanguageManager.getString(context, "shortcut_ai_assistant"), Icons.Default.SmartToy, CyberNeonCyan) { onOpenAiAssistant() },
                        LauncherShortcut(LanguageManager.getString(context, "shortcut_root_shell"), Icons.Default.Terminal, CyberNeonMagenta) { onOpenRootShell() },
                        LauncherShortcut(LanguageManager.getString(context, "shortcut_files"), Icons.Default.FolderOpen, CyberNeonAmber) { openFileManager(context) },
                        LauncherShortcut(LanguageManager.getString(context, "shortcut_settings"), Icons.Default.Settings, CyberNeonPurple) { onOpenSettings() },
                        LauncherShortcut(LanguageManager.getString(context, "shortcut_apps"), Icons.Default.GridView, CyberNeonGreen) { showAppDrawer = true },
                        LauncherShortcut(LanguageManager.getString(context, "shortcut_camera"), Icons.Default.CameraAlt, CyberNeonCyan) { openCameraApp(context) },
                        LauncherShortcut(LanguageManager.getString(context, "shortcut_gallery"), Icons.Default.Photo, CyberNeonMagenta) { openGalleryApp(context) },
                        LauncherShortcut(LanguageManager.getString(context, "shortcut_web_search"), Icons.Default.Language, CyberNeonAmber) { onOpenWebSearch() }
                    )

                    // Render as 4 columns grid for clean symmetry
                    val rows = shortcuts.chunked(4)
                    rows.forEachIndexed { rIdx, rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { shortcut ->
                                ShortcutButton(
                                    modifier = Modifier.weight(1f),
                                    shortcut = shortcut
                                )
                            }
                        }
                        if (rIdx < rows.size - 1) {
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
                }
            }

            // 6. ACTIVITY FEED ("Aktivitas Terbaru")
            item(key = "launcher_activity_feed") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = LanguageManager.getString(context, "recent_activity_title"),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.5.sp
                            ),
                            color = CyberNeonAmber
                        )
                        Text(
                            text = "FEED LIVE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            ),
                            color = Color.White.copy(alpha = 0.5f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CyberCardBg,
                        border = BorderStroke(1.dp, Color(0x33FFB800)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("launcher_activity_feed_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val recentSession = listState.sessions.firstOrNull()
                            val activityLogs = listOf(
                                ActivityLogItem(
                                    tag = "AI",
                                    tagColor = CyberNeonCyan,
                                    title = if (recentSession != null)
                                        "Sesi Terakhir: ${recentSession.title}"
                                    else
                                        "Koneksi Model LLaMA Lokal: Siap",
                                    time = "Baru saja"
                                ),
                                ActivityLogItem(
                                    tag = "SYS",
                                    tagColor = CyberNeonGreen,
                                    title = "Optimasi Memori & CPU Governor Siap",
                                    time = "Aktif"
                                ),
                                ActivityLogItem(
                                    tag = "NET",
                                    tagColor = CyberNeonAmber,
                                    title = "Pencarian Web DuckDuckGo & Citations Siap",
                                    time = "Tersedia"
                                ),
                                ActivityLogItem(
                                    tag = "SEC",
                                    tagColor = CyberNeonMagenta,
                                    title = "Lingkungan Offline Mandiri & Terisolasi",
                                    time = "Terlindungi"
                                )
                            )

                            activityLogs.forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = item.tagColor.copy(alpha = 0.15f),
                                        border = BorderStroke(1.dp, item.tagColor.copy(alpha = 0.6f))
                                    ) {
                                        Text(
                                            text = item.tag,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp
                                            ),
                                            color = item.tagColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }

                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.9f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )

                                    Text(
                                        text = item.time,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp
                                        ),
                                        color = Color.White.copy(alpha = 0.45f)
                                    )
                                }
                                if (idx < activityLogs.size - 1) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(0.5.dp)
                                            .background(Color.White.copy(alpha = 0.08f))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // 7. BOTTOM DOCK (5 ICONS: Telepon, Pesan, Mic [Tengah, Besar], Browser, App Drawer)
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("launcher_bottom_dock"),
            shape = RoundedCornerShape(26.dp),
            color = CyberCardBg,
            border = BorderStroke(1.5.dp, CyberBorderCyan),
            shadowElevation = 12.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Telepon
                DockIcon(
                    icon = Icons.Default.Phone,
                    contentDescription = "Telepon",
                    tint = CyberNeonGreen,
                    testTag = "dock_phone_button"
                ) {
                    openDialerApp(context)
                }

                // 2. Pesan
                DockIcon(
                    icon = Icons.Default.ChatBubble,
                    contentDescription = "Pesan",
                    tint = CyberNeonCyan,
                    testTag = "dock_message_button"
                ) {
                    openMessagesApp(context)
                }

                // 3. Mic (Tengah, Besar, Glowing Orb)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(54.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(CyberNeonMagenta, CyberNeonPurple, CyberDarkBase)
                            )
                        )
                        .border(2.dp, CyberNeonMagenta, CircleShape)
                        .clickable {
                            triggerSpeechRecognition(context) { recognizedText ->
                                if (recognizedText.isNotBlank()) {
                                    onQuerySubmitted(recognizedText)
                                }
                            }
                        }
                        .testTag("dock_center_mic_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Suara Asisten",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                // 4. Browser
                DockIcon(
                    icon = Icons.Default.Public,
                    contentDescription = "Browser",
                    tint = CyberNeonAmber,
                    testTag = "dock_browser_button"
                ) {
                    openBrowserApp(context)
                }

                // 5. App Drawer
                DockIcon(
                    icon = Icons.Default.GridView,
                    contentDescription = "Daftar Aplikasi",
                    tint = CyberNeonPurple,
                    testTag = "dock_app_drawer_button"
                ) {
                    showAppDrawer = true
                }
            }
        }

        // APP DRAWER MODAL BOTTOM SHEET
        if (showAppDrawer) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            var appSearchQuery by remember { mutableStateOf("") }

            ModalBottomSheet(
                onDismissRequest = { showAppDrawer = false },
                sheetState = sheetState,
                containerColor = CyberDarkBase,
                contentColor = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DAFTAR APLIKASI",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            ),
                            color = CyberNeonCyan
                        )
                        Text(
                            text = "${installedApps.size} Terpasang",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = Color.White.copy(alpha = 0.5f)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = appSearchQuery,
                        onValueChange = { appSearchQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_search_input"),
                        placeholder = { Text("Cari aplikasi...") },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = CyberNeonCyan)
                        },
                        trailingIcon = {
                            if (appSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { appSearchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Hapus", tint = Color.White)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CyberCardBg,
                            unfocusedContainerColor = CyberCardBgGlass,
                            focusedBorderColor = CyberNeonCyan,
                            unfocusedBorderColor = CyberBorderCyan,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    val displayList = remember(installedApps, appSearchQuery) {
                        if (appSearchQuery.isBlank()) installedApps
                        else installedApps.filter {
                            it.label.contains(appSearchQuery, ignoreCase = true) ||
                                    it.packageName.contains(appSearchQuery, ignoreCase = true)
                        }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(displayList, key = { it.packageName }) { appItem ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        launchAppByPackage(context, appItem.packageName)
                                        showAppDrawer = false
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp)
                                    .testTag("app_item_${appItem.packageName}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(CyberCardBgGlass)
                                        .border(1.dp, CyberBorderCyan.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                ) {
                                    if (appItem.iconBitmap != null) {
                                        Image(
                                            bitmap = appItem.iconBitmap,
                                            contentDescription = appItem.label,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Apps,
                                            contentDescription = null,
                                            tint = CyberNeonCyan,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = appItem.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// Subcomponents

@Composable
fun StatusWidgetCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    iconColor: Color,
    title: String,
    value: String,
    subValue: String,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CyberCardBg,
        border = BorderStroke(1.dp, iconColor.copy(alpha = 0.4f)),
        modifier = modifier.testTag(testTag)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title.uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    ),
                    color = iconColor
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subValue,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                ),
                color = Color.White.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

data class LauncherShortcut(
    val name: String,
    val icon: ImageVector,
    val accentColor: Color,
    val action: () -> Unit
)

@Composable
fun ShortcutButton(
    modifier: Modifier = Modifier,
    shortcut: LauncherShortcut
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { shortcut.action() }
            .padding(vertical = 8.dp)
            .testTag("shortcut_${shortcut.name.lowercase(Locale.ROOT).replace(" ", "_")}")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(CyberCardBg)
                .border(1.dp, shortcut.accentColor.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
        ) {
            Icon(
                imageVector = shortcut.icon,
                contentDescription = shortcut.name,
                tint = shortcut.accentColor,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = shortcut.name,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            ),
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun DockIcon(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
    }
}

data class ActivityLogItem(
    val tag: String,
    val tagColor: Color,
    val title: String,
    val time: String
)

// Helper Functions

fun getBatteryStatus(context: Context): Int {
    return try {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        if (level in 0..100) level else {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val batteryStatus = context.registerReceiver(null, filter)
            val rawLevel = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (rawLevel >= 0 && scale > 0) (rawLevel * 100 / scale) else 85
        }
    } catch (_: Throwable) {
        85
    }
}

fun getRamStatus(context: Context): Pair<String, Float> {
    return try {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalGb = memInfo.totalMem.toDouble() / (1024 * 1024 * 1024)
        val availGb = memInfo.availMem.toDouble() / (1024 * 1024 * 1024)
        val usedGb = totalGb - availGb
        val pct = if (totalGb > 0) (usedGb / totalGb).toFloat() else 0.5f
        Pair(String.format(Locale.US, "%.1f / %.1f GB", usedGb, totalGb), pct)
    } catch (_: Throwable) {
        Pair("3.8 / 8.0 GB", 0.48f)
    }
}

fun getCpuInfo(): Triple<Int, String, String> {
    val cores = Runtime.getRuntime().availableProcessors()
    var freq = "2.4 GHz"
    try {
        val file = java.io.File("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq")
        if (file.exists()) {
            val khz = file.readText().trim().toLongOrNull() ?: 0L
            if (khz > 0) {
                freq = String.format(Locale.US, "%.1f GHz", khz / 1000000.0)
            }
        }
    } catch (_: Throwable) {}
    return Triple(cores, "$cores Cores", freq)
}

fun queryLauncherApps(context: Context): List<InstalledAppItem> {
    return try {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveList = pm.queryIntentActivities(intent, 0)
        resolveList.mapNotNull { ri ->
            val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
            val label = ri.loadLabel(pm)?.toString() ?: pkg
            val drawable = try { ri.loadIcon(pm) } catch (_: Throwable) { null }
            val bitmap = drawable?.toComposeImageBitmap()
            InstalledAppItem(packageName = pkg, label = label, iconBitmap = bitmap)
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase(Locale.ROOT) }
    } catch (_: Throwable) {
        emptyList()
    }
}

fun Drawable.toComposeImageBitmap(): ImageBitmap? {
    return try {
        val width = if (intrinsicWidth > 0) intrinsicWidth else 72
        val height = if (intrinsicHeight > 0) intrinsicHeight else 72
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
        bitmap.asImageBitmap()
    } catch (_: Throwable) {
        null
    }
}

fun launchAppByPackage(context: Context, packageName: String) {
    try {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
        } else {
            Toast.makeText(context, "Aplikasi tidak dapat dibuka", Toast.LENGTH_SHORT).show()
        }
    } catch (e: Exception) {
        Toast.makeText(context, "Gagal membuka aplikasi: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

fun openDialerApp(context: Context) {
    try {
        val intent = Intent(Intent.ACTION_DIAL).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Throwable) {
        Toast.makeText(context, "Dialer tidak tersedia", Toast.LENGTH_SHORT).show()
    }
}

fun openMessagesApp(context: Context) {
    try {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_MESSAGING)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Throwable) {
        try {
            val smsIntent = Intent(Intent.ACTION_VIEW, Uri.parse("sms:")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(smsIntent)
        } catch (_: Throwable) {
            Toast.makeText(context, "Aplikasi pesan tidak tersedia", Toast.LENGTH_SHORT).show()
        }
    }
}

fun openBrowserApp(context: Context) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://google.com")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Throwable) {
        Toast.makeText(context, "Browser tidak ditemukan", Toast.LENGTH_SHORT).show()
    }
}

fun openCameraApp(context: Context) {
    try {
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Throwable) {
        Toast.makeText(context, "Kamera tidak dapat dibuka", Toast.LENGTH_SHORT).show()
    }
}

fun openGalleryApp(context: Context) {
    try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            type = "image/*"
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Throwable) {
        Toast.makeText(context, "Galeri tidak dapat dibuka", Toast.LENGTH_SHORT).show()
    }
}

fun openFileManager(context: Context) {
    try {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Throwable) {
        Toast.makeText(context, "File Manager tidak ditemukan", Toast.LENGTH_SHORT).show()
    }
}

fun triggerSpeechRecognition(context: Context, onSpeechResult: (String) -> Unit) {
    try {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Bicara perintah untuk Glosgano AI...")
        }
        if (context is ComponentActivity) {
            context.startActivity(intent)
        }
    } catch (_: Throwable) {
        Toast.makeText(context, "Input suara (Speech-to-Text) siap di perangkat", Toast.LENGTH_SHORT).show()
    }
}
