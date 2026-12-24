package com.example.ai

import android.app.ActivityManager
import android.content.Context
import kotlin.math.roundToInt

data class DeviceCapability(
    val totalRamMb: Long,
    val recommendedMode: String
)

object DeviceCapabilityDetector {
    const val MODE_AUTO = "AUTO"
    const val MODE_ULTRA_LITE = "ULTRA_LITE"
    const val MODE_LITE = "LITE"
    const val MODE_STANDARD = "STANDARD"
    const val MODE_FULL = "FULL"
    const val MODE_FLAGSHIP = "FLAGSHIP"

    val ALL_MANUAL_MODES = listOf(
        MODE_ULTRA_LITE,
        MODE_LITE,
        MODE_STANDARD,
        MODE_FULL,
        MODE_FLAGSHIP
    )

    val ALL_TOOL_MODE_OPTIONS = listOf(MODE_AUTO) + ALL_MANUAL_MODES

    fun detect(context: Context): DeviceCapability {
        val totalRamMb = try {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (activityManager != null) {
                val memoryInfo = ActivityManager.MemoryInfo()
                activityManager.getMemoryInfo(memoryInfo)
                (memoryInfo.totalMem / (1024L * 1024L)).coerceAtLeast(512L)
            } else {
                4096L
            }
        } catch (_: Throwable) {
            4096L
        }

        val recommendedMode = when {
            totalRamMb < 4096L -> MODE_ULTRA_LITE
            totalRamMb < 6144L -> MODE_LITE
            totalRamMb < 8192L -> MODE_STANDARD
            totalRamMb < 16384L -> MODE_FULL
            else -> MODE_FLAGSHIP
        }

        return DeviceCapability(
            totalRamMb = totalRamMb,
            recommendedMode = recommendedMode
        )
    }

    fun formatRamLabel(totalRamMb: Long): String {
        val gb = totalRamMb / 1024.0
        val rounded = (gb * 10.0).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) {
            "${rounded.toInt()} GB"
        } else {
            "$rounded GB"
        }
    }

    fun getModeDisplayName(mode: String): String {
        return when (mode.trim().uppercase()) {
            MODE_ULTRA_LITE -> "Ultra-Lite"
            MODE_LITE -> "Lite"
            MODE_STANDARD -> "Standard"
            MODE_FULL -> "Full"
            MODE_FLAGSHIP -> "Flagship"
            else -> "Auto"
        }
    }

    fun getRecommendedCtxForMode(mode: String): Int {
        return when (mode.trim().uppercase()) {
            MODE_ULTRA_LITE -> 512
            MODE_LITE -> 1024
            MODE_STANDARD -> 2048
            MODE_FULL -> 4096
            MODE_FLAGSHIP -> 8192
            else -> 2048
        }
    }
}
