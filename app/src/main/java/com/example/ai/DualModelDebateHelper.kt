package com.example.ai

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

object DualModelDebateHelper {

    const val DEFAULT_SYSTEM_PROMPT_A =
        "Kamu adalah AI Pendukung. Berikan argumen logis yang mendukung topik debat dengan tegas."

    const val DEFAULT_SYSTEM_PROMPT_B =
        "Kamu adalah AI Penentang. Berikan argumen kritis yang menentang topik debat dengan tajam."

    const val MAX_DEBATE_ROUNDS = 1000

    suspend fun runDebate(
        context: Context,
        topic: String,
        modelAPath: String,
        modelBPath: String,
        systemPromptA: String = DEFAULT_SYSTEM_PROMPT_A,
        systemPromptB: String = DEFAULT_SYSTEM_PROMPT_B,
        maxRounds: Int = 3,
        onUpdate: (String) -> Unit,
        onComplete: () -> Unit,
        onError: (String) -> Unit,
        onProgress: ((currentRound: Int, totalRounds: Int, speaker: String) -> Unit)? = null
    ) {
        val trimmedTopic = topic.trim()
        if (trimmedTopic.isEmpty()) {
            withContext(Dispatchers.Main) {
                onError("Topik debat tidak boleh kosong.")
            }
            return
        }

        val fileA = File(modelAPath)
        if (!fileA.exists() || fileA.length() == 0L) {
            withContext(Dispatchers.Main) {
                onError("File Model A (.gguf) tidak ditemukan atau belum dipilih.")
            }
            return
        }

        val fileB = File(modelBPath)
        if (!fileB.exists() || fileB.length() == 0L) {
            withContext(Dispatchers.Main) {
                onError("File Model B (.gguf) tidak ditemukan atau belum dipilih.")
            }
            return
        }

        val rounds = maxRounds.coerceIn(1, MAX_DEBATE_ROUNDS)

        try {
            if (!LlamaNativeBridge.isNativeLibLoaded) {
                throw UnsatisfiedLinkError(
                    LlamaNativeBridge.nativeLoadError
                        ?: "Native library (.so) untuk perangkat ini belum tersedia."
                )
            }

            val settings = SettingsRepository.load(context)

            // Bebaskan handle model yang mungkin sedang aktif agar RAM optimal sebelum sequential loading
            withContext(Dispatchers.IO) {
                freePreloadedModels()
            }

            val effectivePromptA = systemPromptA.trim().ifEmpty { DEFAULT_SYSTEM_PROMPT_A }
            val effectivePromptB = systemPromptB.trim().ifEmpty { DEFAULT_SYSTEM_PROMPT_B }
            var lastResponseB = ""

            for (round in 1..rounds) {
                coroutineContext.ensureActive()

                withContext(Dispatchers.Main) {
                    onProgress?.invoke(round, rounds, "AI A")
                }

                // === ROUND A: Load Model A -> Generate -> Free Model A ===
                val formattedPromptA = buildString {
                    append("<|im_start|>system\n")
                    append(effectivePromptA)
                    append("\n\nTopik Debat: ")
                    append(trimmedTopic)
                    if (round > 1 && lastResponseB.isNotBlank()) {
                        append("\nArgumen lawan sebelumnya: ")
                        append(lastResponseB)
                    }
                    append("\n<|im_end|>\n<|im_start|>assistant\n")
                }

                val jawabanA = executeSingleModelTurn(
                    modelPath = modelAPath,
                    modelLabel = "Model A",
                    formattedPrompt = formattedPromptA,
                    settings = settings,
                    isModelA = true
                )

                withContext(Dispatchers.Main) {
                    onUpdate("AI A: $jawabanA")
                }

                coroutineContext.ensureActive()

                withContext(Dispatchers.Main) {
                    onProgress?.invoke(round, rounds, "AI B")
                }

                // === ROUND B: Load Model B -> Generate -> Free Model B ===
                val formattedPromptB = buildString {
                    append("<|im_start|>system\n")
                    append(effectivePromptB)
                    append("\n\nTopik Debat: ")
                    append(trimmedTopic)
                    append("\nArgumen lawan sebelumnya: ")
                    append(jawabanA)
                    append("\n<|im_end|>\n<|im_start|>assistant\n")
                }

                val jawabanB = executeSingleModelTurn(
                    modelPath = modelBPath,
                    modelLabel = "Model B",
                    formattedPrompt = formattedPromptB,
                    settings = settings,
                    isModelA = false
                )

                lastResponseB = jawabanB

                withContext(Dispatchers.Main) {
                    onUpdate("AI B: $jawabanB")
                }
            }

            withContext(Dispatchers.Main) {
                onComplete()
            }
        } catch (ce: CancellationException) {
            withContext(Dispatchers.IO) {
                freePreloadedModels()
            }
            throw ce
        } catch (oom: OutOfMemoryError) {
            withContext(Dispatchers.IO) {
                freePreloadedModels()
            }
            withContext(Dispatchers.Main) {
                onError("Memori tidak cukup (OOM) saat menjalankan Dual Model Debate. Gunakan model .gguf yang lebih kecil atau kurangi Context Size.")
            }
        } catch (t: Throwable) {
            withContext(Dispatchers.IO) {
                freePreloadedModels()
            }
            withContext(Dispatchers.Main) {
                onError(t.localizedMessage ?: t.message ?: "Gagal menjalankan Dual Model Debate.")
            }
        }
    }

    private fun freePreloadedModels() {
        val oldA = ModelHandleHolder.handle
        ModelHandleHolder.handle = 0L
        if (oldA != 0L && LlamaNativeBridge.isNativeLibLoaded) {
            try {
                LlamaNativeBridge.nativeFreeModel(oldA)
            } catch (_: Throwable) {
            }
        }

        val oldB = ModelHandleHolder.modelBHandle
        ModelHandleHolder.modelBHandle = 0L
        if (oldB != 0L && LlamaNativeBridge.isNativeLibLoaded) {
            try {
                LlamaNativeBridge.nativeFreeModel(oldB)
            } catch (_: Throwable) {
            }
        }
    }

    private suspend fun executeSingleModelTurn(
        modelPath: String,
        modelLabel: String,
        formattedPrompt: String,
        settings: GenerationSettings,
        isModelA: Boolean
    ): String = withContext(Dispatchers.IO) {
        var handle = 0L
        try {
            handle = LlamaNativeBridge.nativeInitModel(
                modelPath = modelPath,
                nThreads = settings.nThreads,
                nCtx = settings.nCtx
            )
            if (handle == 0L) {
                throw IllegalStateException(
                    "Gagal memuat $modelLabel (handle = 0). Kemungkinan RAM tidak mencukupi atau format GGUF tidak kompatibel."
                )
            }

            if (isModelA) {
                ModelHandleHolder.handle = handle
            } else {
                ModelHandleHolder.modelBHandle = handle
            }

            val rawResponse = generateStreamingText(
                handle = handle,
                prompt = formattedPrompt,
                settings = settings
            )
            val cleaned = rawResponse
                .substringBefore("<|im_end|>")
                .replace("<|im_start|>assistant", "")
                .replace("<|im_start|>", "")
                .trim()
                .ifEmpty {
                    rawResponse
                        .replace("<|im_end|>", "")
                        .replace("<|im_start|>", "")
                        .trim()
                }
            cleaned.ifEmpty { "(Tidak ada respons dari $modelLabel)" }
        } finally {
            if (handle != 0L && LlamaNativeBridge.isNativeLibLoaded) {
                try {
                    LlamaNativeBridge.nativeFreeModel(handle)
                } catch (_: Throwable) {
                }
            }
            if (isModelA) {
                ModelHandleHolder.handle = 0L
            } else {
                ModelHandleHolder.modelBHandle = 0L
            }
        }
    }

    private fun generateStreamingText(
        handle: Long,
        prompt: String,
        settings: GenerationSettings
    ): String {
        val sb = StringBuilder()
        var failure: Throwable? = null

        val callback = object : TokenCallback {
            override fun onToken(token: String) {
                sb.append(token)
            }

            override fun onComplete(fullText: String) {
                if (fullText.isNotEmpty() && sb.isEmpty()) {
                    sb.append(fullText)
                }
            }

            override fun onError(error: Throwable) {
                failure = error
            }
        }

        try {
            LlamaNativeBridge.nativeGenerateStreaming(
                handle = handle,
                prompt = prompt,
                maxTokens = settings.maxTokens,
                temperature = settings.temperature,
                topK = settings.topK,
                callback = callback
            )
        } catch (_: UnsatisfiedLinkError) {
            return LlamaNativeBridge.nativeGenerate(
                handle = handle,
                prompt = prompt,
                maxTokens = settings.maxTokens,
                temperature = settings.temperature,
                topK = settings.topK
            )
        } catch (t: Throwable) {
            failure = t
        }

        if (failure != null && sb.isEmpty()) {
            return try {
                LlamaNativeBridge.nativeGenerate(
                    handle = handle,
                    prompt = prompt,
                    maxTokens = settings.maxTokens,
                    temperature = settings.temperature,
                    topK = settings.topK
                )
            } catch (_: Throwable) {
                throw failure ?: IllegalStateException("Gagal menghasilkan teks.")
            }
        }

        return sb.toString()
    }
}
