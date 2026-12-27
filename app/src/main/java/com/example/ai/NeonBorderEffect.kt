package com.example.ai

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Efek lampu neon berputar mengelilingi sudut/perimeter kotak (misalnya kotak input chat).
 * Menggabungkan:
 * - aura sweep gradient berputar di seluruh garis tepi (kotak tetap diam)
 * - dua jejak cahaya neon (comet trail) yang meluncur mulus mengelilingi keliling RoundedRect
 */
fun Modifier.rotatingNeonBorder(
    cornerRadius: Dp = 24.dp,
    borderWidth: Dp = 2.dp,
    glowWidth: Dp = 6.dp,
    isFocused: Boolean = false,
    colors: List<Color> = listOf(
        CyberNeonCyan,
        Color(0xFF0072FF),
        CyberNeonPurple,
        CyberNeonMagenta,
        CyberNeonCyan
    ),
    rotationDurationMs: Int = 3200
): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "neon_chat_border")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isFocused) (rotationDurationMs * 0.72f).toInt() else rotationDurationMs,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "neon_orbit_progress"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "neon_glow_pulse"
    )

    val path = remember { Path() }
    val outerPath = remember { Path() }
    val innerPath = remember { Path() }
    val segmentPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }

    drawBehind {
        val strokePx = borderWidth.toPx()
        val glowPx = glowWidth.toPx()
        val inset = strokePx / 2f
        val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
        val rectWidth = (size.width - strokePx).coerceAtLeast(1f)
        val rectHeight = (size.height - strokePx).coerceAtLeast(1f)
        val center = Offset(size.width / 2f, size.height / 2f)
        val angleDeg = progress * 360f
        val alphaBoost = if (isFocused) 1f else 0.8f

        // 1. Halo neon lembut di luar perimeter
        val glowColors = colors.map { it.copy(alpha = 0.34f * pulse * alphaBoost) }
        val angleRad = angleDeg * (PI / 180.0)
        val diag = hypot(size.width, size.height)
        val gx = cos(angleRad).toFloat() * diag * 0.5f
        val gy = sin(angleRad).toFloat() * diag * 0.5f
        val auraBrush = Brush.linearGradient(
            colors = glowColors,
            start = Offset(center.x - gx, center.y - gy),
            end = Offset(center.x + gx, center.y + gy)
        )
        drawRoundRect(
            brush = auraBrush,
            topLeft = Offset(inset, inset),
            size = Size(rectWidth, rectHeight),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = glowPx, cap = StrokeCap.Round)
        )

        // 2. Garis dasar neon berputar di dalam cincin border (rectangle tetap diam)
        outerPath.reset()
        outerPath.addRoundRect(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                cornerRadius = CornerRadius(radiusPx, radiusPx)
            )
        )
        val innerRadius = (radiusPx - strokePx).coerceAtLeast(0f)
        innerPath.reset()
        innerPath.addRoundRect(
            RoundRect(
                left = strokePx,
                top = strokePx,
                right = (size.width - strokePx).coerceAtLeast(strokePx + 1f),
                bottom = (size.height - strokePx).coerceAtLeast(strokePx + 1f),
                cornerRadius = CornerRadius(innerRadius, innerRadius)
            )
        )
        val baseBrush = Brush.sweepGradient(
            colors = colors.map { it.copy(alpha = 0.62f * alphaBoost) },
            center = center
        )
        clipPath(outerPath) {
            clipPath(innerPath, clipOp = ClipOp.Difference) {
                rotate(degrees = angleDeg, pivot = center) {
                    drawCircle(
                        brush = baseBrush,
                        radius = diag * 0.55f,
                        center = center
                    )
                }
            }
        }

        // 3. Dua sinar neon terang mengejar sepanjang keliling rounded rect (kecepatan konstan)
        path.reset()
        path.addRoundRect(
            RoundRect(
                left = inset,
                top = inset,
                right = inset + rectWidth,
                bottom = inset + rectHeight,
                cornerRadius = CornerRadius(radiusPx, radiusPx)
            )
        )
        pathMeasure.setPath(path, forceClosed = true)
        val totalLen = pathMeasure.length
        if (totalLen > 0f) {
            val trailLen = totalLen * 0.24f
            drawNeonComet(
                pathMeasure = pathMeasure,
                segmentPath = segmentPath,
                totalLen = totalLen,
                headFraction = progress,
                trailLen = trailLen,
                color = CyberNeonCyan.copy(alpha = alphaBoost),
                strokePx = strokePx,
                glowPx = glowPx * 1.1f
            )
            drawNeonComet(
                pathMeasure = pathMeasure,
                segmentPath = segmentPath,
                totalLen = totalLen,
                headFraction = (progress + 0.5f) % 1f,
                trailLen = trailLen,
                color = CyberNeonMagenta.copy(alpha = alphaBoost),
                strokePx = strokePx,
                glowPx = glowPx * 1.1f
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNeonComet(
    pathMeasure: PathMeasure,
    segmentPath: Path,
    totalLen: Float,
    headFraction: Float,
    trailLen: Float,
    color: Color,
    strokePx: Float,
    glowPx: Float
) {
    val head = (headFraction % 1f) * totalLen
    val layers = 3
    for (i in layers downTo 1) {
        val ratio = i.toFloat() / layers
        val len = trailLen * ratio
        val start = head - len
        val alpha = (1f - ratio * 0.65f).coerceIn(0.18f, 1f)
        segmentPath.reset()
        if (start >= 0f) {
            pathMeasure.getSegment(start, head, segmentPath, startWithMoveTo = true)
        } else {
            pathMeasure.getSegment(totalLen + start, totalLen, segmentPath, startWithMoveTo = true)
            pathMeasure.getSegment(0f, head, segmentPath, startWithMoveTo = true)
        }
        // Halo luar
        drawPath(
            path = segmentPath,
            color = color.copy(alpha = alpha * 0.28f),
            style = Stroke(width = glowPx * (0.7f + 0.35f * (1f - ratio)), cap = StrokeCap.Round)
        )
        // Inti sinar neon
        drawPath(
            path = segmentPath,
            color = if (i == 1) Color.White.copy(alpha = 0.85f * color.alpha) else color.copy(alpha = alpha * 0.95f),
            style = Stroke(width = strokePx * (0.85f + 0.25f * (1f - ratio)), cap = StrokeCap.Round)
        )
    }
    // Titik cahaya putih terang di kepala sinar
    val headPos = pathMeasure.getPosition(head)
    drawCircle(
        color = color.copy(alpha = 0.55f),
        radius = glowPx * 0.72f,
        center = headPos
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.95f * color.alpha),
        radius = strokePx * 1.15f,
        center = headPos
    )
}
