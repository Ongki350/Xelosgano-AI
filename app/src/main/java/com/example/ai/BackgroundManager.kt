package com.example.ai

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream

data class BackgroundState(
    val hasCustomImage: Boolean = false,
    val liveWallpaperType: String = BackgroundManager.LIVE_NONE,
    val revision: Long = 0L
)

object BackgroundManager {
    const val LIVE_NONE = "none"
    const val LIVE_GRADIENT = "gradient"
    const val LIVE_PARTICLE = "particle"

    private const val PREFS_NAME = "glosgano_background_prefs"
    private const val KEY_LIVE_WALLPAPER = "live_wallpaper_type"
    private const val KEY_BG_REVISION = "background_revision"
    private const val BACKGROUND_FILE_NAME = "background.jpg"
    private const val BACKGROUND_TEMP_NAME = "background.jpg.tmp"

    private val _state = MutableStateFlow(BackgroundState())
    val state: StateFlow<BackgroundState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                refreshState(context.applicationContext)
                initialized = true
            }
        }
    }

    fun setBackgroundImage(context: Context, uri: Uri): Boolean {
        val appContext = context.applicationContext
        val destFile = File(appContext.filesDir, BACKGROUND_FILE_NAME)
        val tempFile = File(appContext.filesDir, BACKGROUND_TEMP_NAME)

        return try {
            val input = appContext.contentResolver.openInputStream(uri) ?: return false
            input.use { inStream ->
                FileOutputStream(tempFile).use { outStream ->
                    inStream.copyTo(outStream)
                    outStream.flush()
                }
            }
            if (!tempFile.exists() || tempFile.length() <= 0L) {
                tempFile.delete()
                return false
            }
            if (destFile.exists()) {
                destFile.delete()
            }
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }

            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val newRevision = System.currentTimeMillis()
            prefs.edit()
                .putString(KEY_LIVE_WALLPAPER, LIVE_NONE)
                .putLong(KEY_BG_REVISION, newRevision)
                .apply()

            initialized = true
            _state.value = BackgroundState(
                hasCustomImage = true,
                liveWallpaperType = LIVE_NONE,
                revision = newRevision
            )
            true
        } catch (_: Throwable) {
            try {
                tempFile.delete()
            } catch (_: Throwable) {
            }
            false
        }
    }

    fun getBackgroundImage(context: Context): File? {
        val file = File(context.applicationContext.filesDir, BACKGROUND_FILE_NAME)
        return if (file.exists() && file.isFile && file.length() > 0L) file else null
    }

    fun getBackgroundFileUri(context: Context): Uri? {
        val file = getBackgroundImage(context) ?: return null
        return try {
            FileProvider.getUriForFile(
                context.applicationContext,
                "${context.packageName}.fileprovider",
                file
            )
        } catch (_: Throwable) {
            Uri.fromFile(file)
        }
    }

    fun setLiveWallpaperType(context: Context, type: String) {
        val appContext = context.applicationContext
        val normalized = normalizeType(type)

        // Jika pengguna memilih live wallpaper aktif, hapus gambar kustom agar live wallpaper tampil
        if (normalized != LIVE_NONE) {
            val bgFile = File(appContext.filesDir, BACKGROUND_FILE_NAME)
            if (bgFile.exists()) {
                bgFile.delete()
            }
        }

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val newRevision = System.currentTimeMillis()
        prefs.edit()
            .putString(KEY_LIVE_WALLPAPER, normalized)
            .putLong(KEY_BG_REVISION, newRevision)
            .apply()

        initialized = true
        _state.value = BackgroundState(
            hasCustomImage = getBackgroundImage(appContext) != null,
            liveWallpaperType = normalized,
            revision = newRevision
        )
    }

    fun getLiveWallpaperType(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_LIVE_WALLPAPER, LIVE_NONE) ?: LIVE_NONE
        return normalizeType(raw)
    }

    fun clearBackground(context: Context) {
        val appContext = context.applicationContext
        val bgFile = File(appContext.filesDir, BACKGROUND_FILE_NAME)
        if (bgFile.exists()) {
            bgFile.delete()
        }
        val tempFile = File(appContext.filesDir, BACKGROUND_TEMP_NAME)
        if (tempFile.exists()) {
            tempFile.delete()
        }

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val newRevision = System.currentTimeMillis()
        prefs.edit()
            .putString(KEY_LIVE_WALLPAPER, LIVE_NONE)
            .putLong(KEY_BG_REVISION, newRevision)
            .apply()

        initialized = true
        _state.value = BackgroundState(
            hasCustomImage = false,
            liveWallpaperType = LIVE_NONE,
            revision = newRevision
        )
    }

    private fun refreshState(appContext: Context) {
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val type = normalizeType(prefs.getString(KEY_LIVE_WALLPAPER, LIVE_NONE) ?: LIVE_NONE)
        val rev = prefs.getLong(KEY_BG_REVISION, 0L)
        _state.value = BackgroundState(
            hasCustomImage = getBackgroundImage(appContext) != null,
            liveWallpaperType = type,
            revision = rev
        )
    }

    private fun normalizeType(type: String): String {
        return when (type.trim().lowercase()) {
            LIVE_GRADIENT -> LIVE_GRADIENT
            LIVE_PARTICLE -> LIVE_PARTICLE
            else -> LIVE_NONE
        }
    }
}
