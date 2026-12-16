package com.example.ai

import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Environment
import android.util.Log
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

object MusicGeneratorHelper {
    private const val TAG = "MusicGeneratorHelper"
    private const val DEFAULT_SAMPLE_RATE = 44100

    /**
     * 1. FM Piano synthesis:
     *    Carrier (sin) + Modulator (sin) ratio 2:1.
     *    ADSR Envelope: Attack 10ms, Decay 200ms, Sustain 0.6, Release 300ms.
     */
    fun generateFMPiano(
        frequency: Double,
        durationMs: Int,
        sampleRate: Int = DEFAULT_SAMPLE_RATE
    ): DoubleArray {
        val totalSamples = ((durationMs.coerceAtLeast(1) / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
        val output = DoubleArray(totalSamples)
        if (frequency <= 0.0) return output

        val attackSamples = ((10.0 / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
        val decaySamples = ((200.0 / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
        val releaseSamples = ((300.0 / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
        val sustainLevel = 0.6

        val carrierFreq = frequency
        val modulatorFreq = frequency * 2.0 // ratio 2:1

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val env = computeAdsrEnvelope(
                sampleIndex = i,
                totalSamples = totalSamples,
                attackSamples = attackSamples,
                decaySamples = decaySamples,
                sustainLevel = sustainLevel,
                releaseSamples = releaseSamples
            )

            // Dynamic brightness modulation index that softens over decay
            val modIndex = 2.4 * exp(-3.5 * t) + 0.35
            val modulator = sin(2.0 * PI * modulatorFreq * t)
            val sample = sin(2.0 * PI * carrierFreq * t + modIndex * modulator)

            output[i] = sample * env
        }

        return normalizePeak(output, targetPeak = 0.95)
    }

    /**
     * 2. FM Bass synthesis:
     *    Carrier (sin) + Modulator (sawtooth) ratio 1:1.
     *    ADSR Envelope: Attack 5ms, Decay 100ms, Sustain 0.8, Release 200ms.
     */
    fun generateFMBass(
        frequency: Double,
        durationMs: Int,
        sampleRate: Int = DEFAULT_SAMPLE_RATE
    ): DoubleArray {
        val totalSamples = ((durationMs.coerceAtLeast(1) / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
        val output = DoubleArray(totalSamples)
        if (frequency <= 0.0) return output

        val attackSamples = ((5.0 / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
        val decaySamples = ((100.0 / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
        val releaseSamples = ((200.0 / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
        val sustainLevel = 0.8

        val carrierFreq = frequency
        val modulatorFreq = frequency * 1.0 // ratio 1:1

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val env = computeAdsrEnvelope(
                sampleIndex = i,
                totalSamples = totalSamples,
                attackSamples = attackSamples,
                decaySamples = decaySamples,
                sustainLevel = sustainLevel,
                releaseSamples = releaseSamples
            )

            val phase = (modulatorFreq * t) % 1.0
            val sawModulator = 2.0 * phase - 1.0
            val modIndex = 1.6 * exp(-4.0 * t) + 0.5
            val sample = sin(2.0 * PI * carrierFreq * t + modIndex * sawModulator)

            output[i] = sample * env
        }

        return normalizePeak(output, targetPeak = 0.95)
    }

    /**
     * 3. Rhythm synthesis:
     *    Kick on every beat, Snare on beats 2 & 4, Hi-hat on every 1/8 beat.
     */
    fun generateRhythm(
        durationMs: Int,
        bpm: Int,
        sampleRate: Int = DEFAULT_SAMPLE_RATE
    ): DoubleArray {
        return generateRhythmPattern(durationMs, bpm, "basic", sampleRate)
    }

    private fun generateRhythmPattern(
        durationMs: Int,
        bpm: Int,
        rhythmType: String,
        sampleRate: Int = DEFAULT_SAMPLE_RATE
    ): DoubleArray {
        val totalSamples = ((durationMs.coerceAtLeast(1) / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
        val output = DoubleArray(totalSamples)
        val normalizedType = rhythmType.trim().lowercase()
        if (normalizedType == "none" || bpm <= 0) return output

        val safeBpm = bpm.coerceIn(40, 240)
        val beatDurationSec = 60.0 / safeBpm
        val beatSamples = (beatDurationSec * sampleRate).toInt().coerceAtLeast(1)
        val eighthSamples = (beatSamples / 2).coerceAtLeast(1)

        val rng = Random(42)

        val includeKick = normalizedType == "kick" || normalizedType == "basic"
        val includeSnare = normalizedType == "snare" || normalizedType == "basic"
        val includeHiHat = normalizedType == "basic"

        // Trigger Kick & Snare on quarter-note beats
        var beatIdx = 0
        var samplePos = 0
        while (samplePos < totalSamples) {
            if (includeKick) {
                addKickHit(output, samplePos, sampleRate)
            }
            // Snare on beat 2 & 4 (0-indexed: 1, 3, 5, 7...)
            if (includeSnare && (beatIdx % 4 == 1 || beatIdx % 4 == 3)) {
                addSnareHit(output, samplePos, sampleRate, rng)
            }
            beatIdx++
            samplePos = beatIdx * beatSamples
        }

        // Trigger Hi-hat on every 1/8 beat
        if (includeHiHat) {
            var eighthIdx = 0
            var eighthPos = 0
            while (eighthPos < totalSamples) {
                addHiHatHit(output, eighthPos, sampleRate, rng)
                eighthIdx++
                eighthPos = eighthIdx * eighthSamples
            }
        }

        return normalizePeak(output, targetPeak = 0.9)
    }

    private fun addKickHit(buffer: DoubleArray, startSample: Int, sampleRate: Int) {
        val kickSamples = (0.16 * sampleRate).toInt()
        val end = min(buffer.size, startSample + kickSamples)
        for (i in startSample until end) {
            val localT = (i - startSample).toDouble() / sampleRate
            val freqSweep = 48.0 + 115.0 * exp(-32.0 * localT)
            val amp = exp(-16.0 * localT)
            buffer[i] += sin(2.0 * PI * freqSweep * localT) * amp * 0.9
        }
    }

    private fun addSnareHit(buffer: DoubleArray, startSample: Int, sampleRate: Int, rng: Random) {
        val snareSamples = (0.18 * sampleRate).toInt()
        val end = min(buffer.size, startSample + snareSamples)
        for (i in startSample until end) {
            val localT = (i - startSample).toDouble() / sampleRate
            val tone = sin(2.0 * PI * 185.0 * localT) * exp(-25.0 * localT) * 0.4
            val noise = (rng.nextDouble() * 2.0 - 1.0) * exp(-18.0 * localT) * 0.65
            buffer[i] += tone + noise
        }
    }

    private fun addHiHatHit(buffer: DoubleArray, startSample: Int, sampleRate: Int, rng: Random) {
        val hatSamples = (0.055 * sampleRate).toInt()
        val end = min(buffer.size, startSample + hatSamples)
        var prevNoise = 0.0
        for (i in startSample until end) {
            val localT = (i - startSample).toDouble() / sampleRate
            val white = rng.nextDouble() * 2.0 - 1.0
            val highPass = (white - prevNoise) * 0.5
            prevNoise = white
            val amp = exp(-75.0 * localT) * 0.35
            buffer[i] += highPass * amp
        }
    }

    /**
     * 4. Schroeder Reverb:
     *    4 parallel Comb Filters + 2 series Allpass Filters.
     */
    fun applyReverb(
        audio: DoubleArray,
        roomSize: Double = 0.5,
        damping: Double = 0.5
    ): DoubleArray {
        if (audio.isEmpty()) return audio

        val clampedRoom = roomSize.coerceIn(0.0, 1.0)
        val clampedDamp = damping.coerceIn(0.0, 1.0)

        val combDelays = intArrayOf(1557, 1617, 1491, 1422)
        val combFeedback = 0.70 + 0.25 * clampedRoom
        val damp1 = clampedDamp * 0.5
        val damp2 = 1.0 - damp1

        val combOutputs = DoubleArray(audio.size)

        for (delay in combDelays) {
            val buffer = DoubleArray(delay)
            var bufIdx = 0
            var filterStore = 0.0

            for (i in audio.indices) {
                val delayed = buffer[bufIdx]
                filterStore = delayed * damp2 + filterStore * damp1
                buffer[bufIdx] = audio[i] + filterStore * combFeedback
                bufIdx = (bufIdx + 1) % delay
                combOutputs[i] += delayed * 0.25
            }
        }

        // 2 Allpass filters in series
        val allpassDelays = intArrayOf(225, 556)
        val allpassFeedback = 0.5
        var current = combOutputs

        for (delay in allpassDelays) {
            val buffer = DoubleArray(delay)
            val next = DoubleArray(audio.size)
            var bufIdx = 0

            for (i in current.indices) {
                val inputSample = current[i]
                val bufOut = buffer[bufIdx]
                next[i] = -inputSample + bufOut
                buffer[bufIdx] = inputSample + bufOut * allpassFeedback
                bufIdx = (bufIdx + 1) % delay
            }
            current = next
        }

        val wetMix = 0.28
        val dryMix = 0.72
        val mixed = DoubleArray(audio.size)
        for (i in audio.indices) {
            mixed[i] = dryMix * audio[i] + wetMix * current[i]
        }

        return normalizeIfExceeds(mixed, limit = 1.0)
    }

    /**
     * 5. Soft-knee Compressor.
     */
    fun applyCompressor(
        audio: DoubleArray,
        threshold: Double = 0.5,
        ratio: Double = 4.0
    ): DoubleArray {
        if (audio.isEmpty()) return audio

        val safeThreshold = threshold.coerceIn(0.05, 0.99)
        val safeRatio = ratio.coerceAtLeast(1.0)
        val kneeWidth = 0.12
        val halfKnee = kneeWidth / 2.0

        val attackCoeff = exp(-1.0 / (0.005 * DEFAULT_SAMPLE_RATE))
        val releaseCoeff = exp(-1.0 / (0.080 * DEFAULT_SAMPLE_RATE))

        val output = DoubleArray(audio.size)
        var env = 0.0

        for (i in audio.indices) {
            val absSample = abs(audio[i])
            env = if (absSample > env) {
                attackCoeff * env + (1.0 - attackCoeff) * absSample
            } else {
                releaseCoeff * env + (1.0 - releaseCoeff) * absSample
            }

            val gain = if (env <= 1e-9) {
                1.0
            } else if (env < safeThreshold - halfKnee) {
                1.0
            } else if (env > safeThreshold + halfKnee) {
                val compressedLevel = safeThreshold + (env - safeThreshold) / safeRatio
                compressedLevel / env
            } else {
                // Soft-knee quadratic transition
                val overshoot = env - (safeThreshold - halfKnee)
                val targetLevel = env + ((1.0 / safeRatio) - 1.0) * (overshoot * overshoot) / (2.0 * kneeWidth)
                targetLevel / env
            }

            output[i] = audio[i] * gain
        }

        return normalizeIfExceeds(output, limit = 1.0)
    }

    /**
     * 6. Mix tracks (sum) and normalize peak to -1 dB.
     */
    fun mixTracks(tracks: List<DoubleArray>): DoubleArray {
        if (tracks.isEmpty()) return DoubleArray(0)
        val maxLen = tracks.maxOf { it.size }
        if (maxLen == 0) return DoubleArray(0)

        val summed = DoubleArray(maxLen)
        for (track in tracks) {
            for (i in track.indices) {
                summed[i] += track[i]
            }
        }

        val targetMinusOneDb = 10.0.pow(-1.0 / 20.0) // ~0.89125
        return normalizePeak(summed, targetPeak = targetMinusOneDb)
    }

    /**
     * 7. Encode DoubleArray to MP3 320 kbps via MediaCodec (MIMETYPE_AUDIO_MPEG),
     *    falling back to WAV if MediaCodec MP3 encoder is unavailable on device.
     */
    fun saveAsMp3(
        context: Context,
        audio: DoubleArray,
        fileName: String,
        bitrate: Int = 320000
    ): File {
        val baseName = fileName.trim().ifEmpty { "music_${System.currentTimeMillis()}" }
            .removeSuffix(".mp3")
            .removeSuffix(".wav")
        val targetDir = resolveOutputDirectory(context)
        val mp3File = File(targetDir, "$baseName.mp3")
        val pcmBytes = doubleArrayToPcm16(audio)

        var codec: MediaCodec? = null
        return try {
            val format = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_MPEG,
                DEFAULT_SAMPLE_RATE,
                1
            ).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }

            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_MPEG)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputOffset = 0
            var isInputDone = false
            var isOutputDone = false

            FileOutputStream(mp3File).use { fos ->
                while (!isOutputDone) {
                    if (!isInputDone) {
                        val inIdx = codec.dequeueInputBuffer(10000)
                        if (inIdx >= 0) {
                            val inputBuffer = codec.getInputBuffer(inIdx)
                            if (inputBuffer != null) {
                                inputBuffer.clear()
                                if (inputOffset >= pcmBytes.size) {
                                    codec.queueInputBuffer(
                                        inIdx,
                                        0,
                                        0,
                                        0L,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    isInputDone = true
                                } else {
                                    val chunkSize = min(inputBuffer.remaining(), pcmBytes.size - inputOffset)
                                    inputBuffer.put(pcmBytes, inputOffset, chunkSize)
                                    val ptsUs = (inputOffset.toLong() / 2L) * 1_000_000L / DEFAULT_SAMPLE_RATE
                                    inputOffset += chunkSize
                                    codec.queueInputBuffer(inIdx, 0, chunkSize, ptsUs, 0)
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10000)
                    if (outIdx >= 0) {
                        val outBuffer = codec.getOutputBuffer(outIdx)
                        if (outBuffer != null && bufferInfo.size > 0 &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            val encoded = ByteArray(bufferInfo.size)
                            outBuffer.position(bufferInfo.offset)
                            outBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            outBuffer.get(encoded)
                            fos.write(encoded)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            isOutputDone = true
                        }
                    }
                }
            }

            if (mp3File.exists() && mp3File.length() > 0L) {
                mp3File
            } else {
                mp3File.delete()
                saveAsWav(context, audio, "$baseName.wav")
            }
        } catch (t: Throwable) {
            Log.w(TAG, "MediaCodec MP3 encoding unavailable (${t.message}), fallback to WAV")
            if (mp3File.exists()) mp3File.delete()
            saveAsWav(context, audio, "$baseName.wav")
        } finally {
            try {
                codec?.stop()
            } catch (_: Throwable) {
            }
            try {
                codec?.release()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * 8. Save DoubleArray as 16-bit mono RIFF WAV file.
     */
    fun saveAsWav(
        context: Context,
        audio: DoubleArray,
        fileName: String
    ): File {
        val baseName = fileName.trim().ifEmpty { "music_${System.currentTimeMillis()}" }
            .removeSuffix(".wav")
            .removeSuffix(".mp3")
        val targetDir = resolveOutputDirectory(context)
        val wavFile = File(targetDir, "$baseName.wav")
        val pcmBytes = doubleArrayToPcm16(audio)
        writeWavFile(wavFile, pcmBytes, DEFAULT_SAMPLE_RATE, 1, 16)
        return wavFile
    }

    /**
     * 9. Concatenate multiple .wav / .mp3 files into one .wav file.
     */
    fun mergeAudioFiles(
        context: Context,
        inputFiles: List<File>,
        outputFileName: String
    ): File {
        val cleanName = outputFileName.trim().ifEmpty { "merged_${System.currentTimeMillis()}.wav" }
        val wavName = cleanName.removeSuffix(".mp3").removeSuffix(".wav") + ".wav"
        val targetDir = resolveOutputDirectory(context)
        val outFile = File(targetDir, wavName)

        val pcmStream = ByteArrayOutputStream()
        for (file in inputFiles) {
            if (!file.exists() || !file.canRead()) continue
            val pcm = if (file.extension.equals("mp3", ignoreCase = true)) {
                decodeAudioFileToPcm(file)
            } else {
                extractWavPcm(file)
            }
            if (pcm.isNotEmpty()) {
                pcmStream.write(pcm)
            }
        }

        writeWavFile(outFile, pcmStream.toByteArray(), DEFAULT_SAMPLE_RATE, 1, 16)
        return outFile
    }

    /**
     * 10. Play audio file using Intent.ACTION_VIEW + FileProvider URI.
     */
    fun playAudio(context: Context, file: File) {
        if (!file.exists()) {
            Log.w(TAG, "Audio file does not exist: ${file.absolutePath}")
            return
        }

        val mimeType = when (file.extension.lowercase()) {
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            else -> "audio/*"
        }

        val uri: Uri = try {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (_: Throwable) {
            Uri.fromFile(file)
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(intent)
        } catch (t: Throwable) {
            Log.e(TAG, "Gagal membuka pemutar audio: ${t.message}", t)
            throw t
        }
    }

    /**
     * 11. Generate full song from SongSection list:
     *     Synthesizes each section (FM Piano + FM Bass + Rhythm), applies Reverb & Compressor,
     *     mixes, saves temporary section files, merges them, and outputs final file (MP3 or WAV).
     */
    fun generateFullSong(
        context: Context,
        sections: List<SongSection>,
        outputFileName: String
    ): File {
        require(sections.isNotEmpty()) { "Daftar section lagu tidak boleh kosong." }

        val tempFiles = mutableListOf<File>()
        try {
            sections.forEachIndexed { idx, section ->
                val sectionSamples = ((section.durationMs.coerceAtLeast(100) / 1000.0) * DEFAULT_SAMPLE_RATE).toInt()
                val tracks = mutableListOf<DoubleArray>()

                if (section.pianoNotes.isNotEmpty()) {
                    val pianoTrack = renderNoteSequence(section.pianoNotes, sectionSamples) { freq, durMs ->
                        generateFMPiano(freq, durMs, DEFAULT_SAMPLE_RATE)
                    }
                    tracks.add(pianoTrack)
                }

                if (section.bassNotes.isNotEmpty()) {
                    val bassTrack = renderNoteSequence(section.bassNotes, sectionSamples) { freq, durMs ->
                        generateFMBass(freq, durMs, DEFAULT_SAMPLE_RATE)
                    }
                    tracks.add(bassTrack)
                }

                if (!section.rhythm.equals("none", ignoreCase = true) && section.rhythm.isNotBlank()) {
                    val rhythmTrack = generateRhythmPattern(
                        durationMs = section.durationMs.coerceAtLeast(100),
                        bpm = section.bpm,
                        rhythmType = section.rhythm,
                        sampleRate = DEFAULT_SAMPLE_RATE
                    )
                    tracks.add(rhythmTrack)
                }

                val rawMix = if (tracks.isNotEmpty()) {
                    mixTracks(tracks)
                } else {
                    DoubleArray(sectionSamples)
                }

                val withReverb = applyReverb(rawMix, roomSize = 0.5, damping = 0.5)
                val mastered = applyCompressor(withReverb, threshold = 0.5, ratio = 4.0)

                val tempFile = File(context.cacheDir, "tmp_section_${idx}_${System.currentTimeMillis()}.wav")
                writeWavFile(tempFile, doubleArrayToPcm16(mastered), DEFAULT_SAMPLE_RATE, 1, 16)
                tempFiles.add(tempFile)
            }

            val wantsMp3 = outputFileName.trim().endsWith(".mp3", ignoreCase = true)
            return if (wantsMp3) {
                val mergedWavTemp = File(context.cacheDir, "tmp_merged_${System.currentTimeMillis()}.wav")
                val combinedPcm = ByteArrayOutputStream()
                for (tf in tempFiles) {
                    combinedPcm.write(extractWavPcm(tf))
                }
                val pcmBytes = combinedPcm.toByteArray()
                val mergedAudio = pcm16ToDoubleArray(pcmBytes)
                if (mergedWavTemp.exists()) mergedWavTemp.delete()
                saveAsMp3(context, mergedAudio, outputFileName)
            } else {
                mergeAudioFiles(context, tempFiles, outputFileName)
            }
        } finally {
            for (tf in tempFiles) {
                try {
                    if (tf.exists()) tf.delete()
                } catch (_: Throwable) {
                }
            }
        }
    }

    // --- Internal DSP & I/O Helpers ---

    private fun renderNoteSequence(
        notes: List<Pair<Double, Int>>,
        targetSamples: Int,
        synthesizer: (Double, Int) -> DoubleArray
    ): DoubleArray {
        val output = DoubleArray(targetSamples)
        var cursor = 0
        for ((freq, durMs) in notes) {
            if (cursor >= targetSamples) break
            val safeDur = durMs.coerceAtLeast(10)
            val noteSamples = synthesizer(freq, safeDur)
            val copyLen = min(noteSamples.size, targetSamples - cursor)
            for (i in 0 until copyLen) {
                output[cursor + i] += noteSamples[i]
            }
            cursor += copyLen
        }
        return normalizeIfExceeds(output, limit = 1.0)
    }

    private fun computeAdsrEnvelope(
        sampleIndex: Int,
        totalSamples: Int,
        attackSamples: Int,
        decaySamples: Int,
        sustainLevel: Double,
        releaseSamples: Int
    ): Double {
        val safeRelease = min(releaseSamples, totalSamples / 2).coerceAtLeast(1)
        val releaseStart = (totalSamples - safeRelease).coerceAtLeast(0)

        if (sampleIndex >= releaseStart) {
            val releaseProgress = (sampleIndex - releaseStart).toDouble() / safeRelease
            val preReleaseLevel = if (releaseStart < attackSamples) {
                releaseStart.toDouble() / attackSamples
            } else if (releaseStart < attackSamples + decaySamples) {
                val decayProg = (releaseStart - attackSamples).toDouble() / decaySamples
                1.0 - (1.0 - sustainLevel) * decayProg
            } else {
                sustainLevel
            }
            return (preReleaseLevel * (1.0 - releaseProgress)).coerceIn(0.0, 1.0)
        }

        if (sampleIndex < attackSamples) {
            return (sampleIndex.toDouble() / attackSamples).coerceIn(0.0, 1.0)
        }

        val decayIdx = sampleIndex - attackSamples
        if (decayIdx < decaySamples) {
            val decayProg = decayIdx.toDouble() / decaySamples
            return (1.0 - (1.0 - sustainLevel) * decayProg).coerceIn(0.0, 1.0)
        }

        return sustainLevel
    }

    private fun normalizePeak(audio: DoubleArray, targetPeak: Double): DoubleArray {
        if (audio.isEmpty()) return audio
        var maxAbs = 0.0
        for (sample in audio) {
            val a = abs(sample)
            if (a > maxAbs) maxAbs = a
        }
        if (maxAbs <= 1e-9) return audio

        val scale = targetPeak / maxAbs
        val result = DoubleArray(audio.size)
        for (i in audio.indices) {
            result[i] = (audio[i] * scale).coerceIn(-1.0, 1.0)
        }
        return result
    }

    private fun normalizeIfExceeds(audio: DoubleArray, limit: Double): DoubleArray {
        var maxAbs = 0.0
        for (sample in audio) {
            val a = abs(sample)
            if (a > maxAbs) maxAbs = a
        }
        if (maxAbs <= limit) return audio
        return normalizePeak(audio, limit)
    }

    private fun doubleArrayToPcm16(audio: DoubleArray): ByteArray {
        val buffer = ByteBuffer.allocate(audio.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in audio) {
            val clamped = sample.coerceIn(-1.0, 1.0)
            val pcmVal = (clamped * 32767.0).toInt().toShort()
            buffer.putShort(pcmVal)
        }
        return buffer.array()
    }

    private fun pcm16ToDoubleArray(pcmBytes: ByteArray): DoubleArray {
        val sampleCount = pcmBytes.size / 2
        val result = DoubleArray(sampleCount)
        val buffer = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            result[i] = buffer.short.toDouble() / 32768.0
        }
        return result
    }

    private fun writeWavFile(
        file: File,
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val dataSize = pcmData.size
        val chunkSize = 36 + dataSize

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(chunkSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // Subchunk1Size for PCM
            putShort(1.toShort()) // AudioFormat = 1 (PCM)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }

        FileOutputStream(file).use { fos ->
            fos.write(header.array())
            fos.write(pcmData)
        }
    }

    private fun extractWavPcm(wavFile: File): ByteArray {
        val bytes = wavFile.readBytes()
        if (bytes.size <= 44) return ByteArray(0)
        // Find "data" chunk offset safely
        for (i in 12 until bytes.size - 8) {
            if (bytes[i] == 'd'.code.toByte() &&
                bytes[i + 1] == 'a'.code.toByte() &&
                bytes[i + 2] == 't'.code.toByte() &&
                bytes[i + 3] == 'a'.code.toByte()
            ) {
                val start = i + 8
                return if (start < bytes.size) bytes.copyOfRange(start, bytes.size) else ByteArray(0)
            }
        }
        return bytes.copyOfRange(44, bytes.size)
    }

    private fun decodeAudioFileToPcm(file: File): ByteArray {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val pcmOut = ByteArrayOutputStream()
        try {
            extractor.setDataSource(file.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            if (trackIndex < 0 || format == null) return ByteArray(0)
            extractor.selectTrack(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return ByteArray(0)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var isEos = false
            var isOutDone = false
            while (!isOutDone) {
                if (!isEos) {
                    val inIdx = codec.dequeueInputBuffer(10000)
                    if (inIdx >= 0) {
                        val inputBuf = codec.getInputBuffer(inIdx)
                        if (inputBuf != null) {
                            val sampleSize = extractor.readSampleData(inputBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                isEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        val chunk = ByteArray(bufferInfo.size)
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        outBuf.get(chunk)
                        pcmOut.write(chunk)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        isOutDone = true
                    }
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Gagal decode file audio ${file.name}: ${t.message}")
        } finally {
            try {
                codec?.stop()
            } catch (_: Throwable) {
            }
            try {
                codec?.release()
            } catch (_: Throwable) {
            }
            try {
                extractor.release()
            } catch (_: Throwable) {
            }
        }
        return pcmOut.toByteArray()
    }

    private fun resolveOutputDirectory(context: Context): File {
        val candidates = listOfNotNull(
            File("/sdcard/Download"),
            runCatching { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) }.getOrNull(),
            File(context.filesDir, "music")
        )

        for (dir in candidates) {
            try {
                if (!dir.exists()) {
                    dir.mkdirs()
                }
                if (dir.exists() && dir.isDirectory && dir.canWrite()) {
                    val probe = File(dir, ".write_test_${System.nanoTime()}")
                    if (probe.createNewFile()) {
                        probe.delete()
                        return dir
                    }
                }
            } catch (_: Throwable) {
                // Try next fallback directory
            }
        }
        return File(context.filesDir, "music").apply { mkdirs() }
    }
}
