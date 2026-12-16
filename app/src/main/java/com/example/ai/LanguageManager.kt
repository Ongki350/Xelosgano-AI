package com.example.ai

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject

object LanguageManager {
    private const val TAG = "LanguageManager"
    private const val PREFS_NAME = "app_language_prefs"
    private const val KEY_LANGUAGE = "selected_language"
    const val LANG_ID = "id"
    const val LANG_EN = "en"

    private val cache = mutableMapOf<String, Map<String, String>>()
    private val currentLangState = mutableStateOf(LANG_ID)

    @Volatile
    private var isInitialized = false

    private fun ensureInitialized(context: Context) {
        if (!isInitialized) {
            synchronized(this) {
                if (!isInitialized) {
                    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    val saved = prefs.getString(KEY_LANGUAGE, LANG_ID) ?: LANG_ID
                    val normalized = normalizeLang(saved)
                    currentLangState.value = normalized
                    loadLanguage(context, normalized)
                    isInitialized = true
                }
            }
        }
    }

    fun loadLanguage(context: Context, lang: String): Map<String, String> {
        val normalized = normalizeLang(lang)
        cache[normalized]?.let { return it }

        synchronized(this) {
            cache[normalized]?.let { return it }
            val loaded = mutableMapOf<String, String>()
            try {
                val jsonText = context.applicationContext.assets
                    .open("languages/strings_${normalized}.json")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }

                val jsonObj = JSONObject(jsonText)
                val keys = jsonObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = jsonObj.optString(key, "")
                    if (key.isNotEmpty() && value.isNotEmpty()) {
                        loaded[key] = value
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Gagal memuat kamus bahasa strings_${normalized}.json: ${t.message}", t)
            }

            val immutable = loaded.toMap()
            if (immutable.isNotEmpty()) {
                cache[normalized] = immutable
            }
            return immutable
        }
    }

    fun getString(context: Context, key: String): String {
        ensureInitialized(context)
        val activeLang = currentLangState.value
        val dict = loadLanguage(context, activeLang)
        return dict[key] ?: loadLanguage(context, LANG_ID)[key] ?: key
    }

    fun getCurrentLanguage(context: Context): String {
        ensureInitialized(context)
        return currentLangState.value
    }

    fun setLanguage(context: Context, lang: String) {
        val normalized = normalizeLang(lang)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LANGUAGE, normalized).apply()
        loadLanguage(context, normalized)
        isInitialized = true
        currentLangState.value = normalized
    }

    private fun normalizeLang(lang: String): String {
        return if (lang.trim().lowercase() == LANG_EN) LANG_EN else LANG_ID
    }
}
