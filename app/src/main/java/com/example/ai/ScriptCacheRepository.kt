package com.example.ai

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ScriptCacheRepository {
    private const val TAG = "ScriptCacheRepo"
    private const val PREF_CACHE_NAME = "offline_ai_permanent_script_cache"

    private fun normalizeKey(question: String): String {
        return question.trim().lowercase()
    }

    suspend fun getCachedAnswer(context: Context, question: String): String? = withContext(Dispatchers.IO) {
        val key = normalizeKey(question)
        if (key.isBlank()) return@withContext null
        try {
            val prefs = context.getSharedPreferences(PREF_CACHE_NAME, Context.MODE_PRIVATE)
            return@withContext prefs.getString(key, null)
        } catch (t: Throwable) {
            Log.e(TAG, "Gagal membaca cache skrip", t)
            return@withContext null
        }
    }

    suspend fun saveCachedAnswer(context: Context, question: String, answer: String) = withContext(Dispatchers.IO) {
        val key = normalizeKey(question)
        if (key.isBlank() || answer.isBlank()) return@withContext
        try {
            val prefs = context.getSharedPreferences(PREF_CACHE_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(key, answer.trim()).apply()
        } catch (t: Throwable) {
            Log.e(TAG, "Gagal menyimpan cache skrip", t)
        }
    }

    suspend fun clearCache(context: Context) = withContext(Dispatchers.IO) {
        try {
            val prefs = context.getSharedPreferences(PREF_CACHE_NAME, Context.MODE_PRIVATE)
            prefs.edit().clear().apply()
        } catch (t: Throwable) {
            Log.e(TAG, "Gagal menghapus cache skrip", t)
        }
    }

    suspend fun getCacheCount(context: Context): Int = withContext(Dispatchers.IO) {
        try {
            val prefs = context.getSharedPreferences(PREF_CACHE_NAME, Context.MODE_PRIVATE)
            return@withContext prefs.all.size
        } catch (t: Throwable) {
            return@withContext 0
        }
    }
}
