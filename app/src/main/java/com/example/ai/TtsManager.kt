package com.example.ai

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class TtsManager : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var isReady: Boolean = false
    private val tag = "TtsManager"

    fun init(context: Context) {
        if (tts == null) {
            tts = TextToSpeech(context.applicationContext, this)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val localeId = Locale("id", "ID")
            val result = tts?.setLanguage(localeId)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w(tag, "Bahasa Indonesia tidak didukung atau data belum diunduh, fallback ke default.")
                tts?.language = Locale.getDefault()
            }
            isReady = true
            Log.d(tag, "TTS initialized successfully")
        } else {
            Log.e(tag, "Gagal menginisialisasi TextToSpeech, status: $status")
            isReady = false
        }
    }

    fun speak(text: String) {
        if (!isReady || tts == null) {
            Log.w(tag, "TTS belum siap untuk berbicara.")
            return
        }
        val cleanText = text
            .replace(Regex("""\[SHELL\].*"""), "")
            .replace(Regex("""[`*_#>-]"""), "")
            .trim()
        if (cleanText.isBlank()) return

        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "AI_RESPONSE_${System.currentTimeMillis()}")
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.e(tag, "Error saat menghentikan TTS", e)
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
            tts = null
            isReady = false
        } catch (e: Exception) {
            Log.e(tag, "Error saat shutdown TTS", e)
        }
    }
}
