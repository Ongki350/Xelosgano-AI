package com.example.ai

import android.content.Context
import android.util.Log
import org.json.JSONObject

object OfflineTranslatorHelper {
    private const val TAG = "OfflineTranslatorHelper"
    private const val DICTIONARY_ASSET_PATH = "translator/english_indonesian.json"
    private const val PREFS_NAME = "offline_translator_prefs"
    private const val KEY_ENABLED = "is_translator_enabled"

    @Volatile
    private var cachedDictionary: Map<String, String>? = null

    fun loadDictionary(context: Context): Map<String, String> {
        cachedDictionary?.let { return it }

        synchronized(this) {
            cachedDictionary?.let { return it }

            val loaded = mutableMapOf<String, String>()
            try {
                val jsonText = context.applicationContext.assets
                    .open(DICTIONARY_ASSET_PATH)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }

                val jsonObj = JSONObject(jsonText)
                val keys = jsonObj.keys()
                while (keys.hasNext()) {
                    val rawKey = keys.next()
                    val key = rawKey.trim().lowercase()
                    val value = jsonObj.optString(rawKey, "").trim()
                    if (key.isNotEmpty() && value.isNotEmpty()) {
                        loaded[key] = value
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Gagal memuat kamus translator dari assets: ${t.message}", t)
            }

            val immutable = loaded.toMap()
            if (immutable.isNotEmpty()) {
                cachedDictionary = immutable
            }
            return immutable
        }
    }

    fun translate(text: String, dictionary: Map<String, String>): String {
        if (text.isBlank() || dictionary.isEmpty()) return text

        var workingText = text

        // 1. Tangani frasa multi-kata terlebih dahulu (urutkan dari frasa terpanjang)
        val phrases = dictionary.entries
            .filter { it.key.contains(" ") }
            .sortedByDescending { it.key.length }

        for ((phrase, translation) in phrases) {
            val phraseRegex = Regex("""\b${Regex.escape(phrase)}\b""", RegexOption.IGNORE_CASE)
            workingText = phraseRegex.replace(workingText) { matchResult ->
                preserveLeadingCase(matchResult.value, translation)
            }
        }

        // 2. Terjemahkan token non-spasi dengan mempertahankan seluruh spasi, tab, newline, dan tanda baca
        val tokenRegex = Regex("""\S+""")
        return tokenRegex.replace(workingText) { matchResult ->
            translateToken(matchResult.value, dictionary)
        }
    }

    private fun translateToken(token: String, dictionary: Map<String, String>): String {
        // Pisahkan tanda baca di awal & akhir token agar kata seperti "hello," tetap cocok
        val match = Regex("""^([^A-Za-z0-9']*)([A-Za-z0-9']+)([^A-Za-z0-9']*)$""").find(token)
            ?: return token

        val prefix = match.groupValues[1]
        val coreWord = match.groupValues[2]
        val suffix = match.groupValues[3]

        val lookup = dictionary[coreWord.lowercase()] ?: return token
        val casedTranslation = preserveLeadingCase(coreWord, lookup)
        return "$prefix$casedTranslation$suffix"
    }

    private fun preserveLeadingCase(original: String, translated: String): String {
        if (original.isEmpty() || translated.isEmpty()) return translated
        return if (original.first().isUpperCase()) {
            translated.replaceFirstChar { it.uppercaseChar() }
        } else {
            translated
        }
    }

    fun isEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, false)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }
}
