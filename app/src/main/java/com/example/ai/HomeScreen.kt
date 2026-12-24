package com.example.ai

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import kotlin.math.sin
import kotlin.random.Random

// Cyberpunk Palette (shared across app screens)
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
                        .memoryCacheKey("app_bg_${bgState.revision}")
                        .diskCacheKey("app_bg_${bgState.revision}")
                        .crossfade(true)
                        .build()
                }
                Image(
                    painter = rememberAsyncImagePainter(model = imageRequest),
                    contentDescription = "Custom App Background",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("custom_background_image")
                )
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
