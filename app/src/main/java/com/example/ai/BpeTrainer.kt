package com.example.ai

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.io.StringReader

/**
 * Pelatih Byte-Pair Encoding (BPE) hemat memori menggunakan teknik streaming/chunking per baris
 * dan struktur data primitif tanpa alokasi objek di dalam loop merge.
 */
object BpeTrainer {
    private const val BPE_MODEL_FILE_NAME = "bpe_model.json"
    private const val MIN_VOCAB_SIZE = 128
    private const val MAX_VOCAB_SIZE = 8192
    private const val PROGRESS_LINE_INTERVAL = 1000
    private const val PROGRESS_TOKEN_INTERVAL = 50
    private const val BUFFER_SIZE = 32 * 1024

    private const val BASE_CHAR_SET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789.,!?;:'\"()-_/\\@#\$%^&*+=<>[]{}|~`Ġ"

    fun getBpeModelFile(context: Context): File {
        val dir = File(context.applicationContext.filesDir, "kotensor")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return File(dir, BPE_MODEL_FILE_NAME)
    }

    /**
     * Melatih BPE tokenizer secara streaming dari daftar file teks/JSON (tanpa File.readText()).
     */
    suspend fun trainBpe(
        context: Context,
        files: List<File>,
        vocabSize: Int,
        onProgress: (String) -> Unit = {}
    ): GlosganoBPETokenizer = withContext(Dispatchers.Default) {
        val wordFreqMap = HashMap<String, Int>(4096)
        val specialSet = GlosganoBPETokenizer.SPECIAL_TOKENS.toSet()
        var totalLines = 0L

        try {
            for (file in files) {
                if (!file.exists() || file.length() == 0L) continue
                if (file.name.endsWith(".json", ignoreCase = true)) {
                    streamChatJsonFileIntoFreqMap(
                        file = file,
                        specialSet = specialSet,
                        wordFreqMap = wordFreqMap
                    ) { linesDelta ->
                        totalLines += linesDelta
                        if (totalLines % PROGRESS_LINE_INTERVAL == 0L) {
                            onProgress("Membaca dataset BPE: $totalLines baris...")
                        }
                    }
                } else {
                    BufferedReader(
                        InputStreamReader(BufferedInputStream(FileInputStream(file), BUFFER_SIZE), Charsets.UTF_8),
                        BUFFER_SIZE
                    ).use { reader ->
                        var line: String? = reader.readLine()
                        while (line != null) {
                            totalLines++
                            processLineIntoFreqMap(line, specialSet, wordFreqMap)
                            if (totalLines % PROGRESS_LINE_INTERVAL == 0L) {
                                onProgress("Membaca dataset BPE: $totalLines baris...")
                            }
                            line = reader.readLine()
                        }
                    }
                }
            }

            if (wordFreqMap.isEmpty()) {
                throw IllegalStateException("Dataset kosong atau tidak memiliki kata yang dapat diproses untuk BPE.")
            }

            onProgress("Menjalankan BPE merge (total $totalLines baris, ${wordFreqMap.size} kata unik)...")
            val tokenizer = runBpeMergesFromFreqMap(
                wordFreqMap = wordFreqMap,
                vocabSize = vocabSize,
                onProgress = onProgress
            )
            wordFreqMap.clear()

            saveBpeTokenizer(context, tokenizer)
            onProgress("Tokenizer BPE siap (${tokenizer.vocabularySize} token).")
            tokenizer
        } catch (e: OutOfMemoryError) {
            wordFreqMap.clear()
            System.gc()
            throw IllegalStateException(
                "Memori tidak cukup. Kurangi ukuran dataset atau Vocab Size.",
                e
            )
        }
    }

    /**
     * Melatih aturan merge BPE pada textData dengan chunking per baris via BufferedReader.
     */
    suspend fun trainBpe(
        textData: String,
        vocabSize: Int,
        onProgress: (String) -> Unit = {}
    ): GlosganoBPETokenizer = withContext(Dispatchers.Default) {
        val wordFreqMap = HashMap<String, Int>(4096)
        val specialSet = GlosganoBPETokenizer.SPECIAL_TOKENS.toSet()
        var totalLines = 0L

        try {
            BufferedReader(StringReader(textData), BUFFER_SIZE).use { reader ->
                var line: String? = reader.readLine()
                while (line != null) {
                    totalLines++
                    processLineIntoFreqMap(line, specialSet, wordFreqMap)
                    if (totalLines % PROGRESS_LINE_INTERVAL == 0L) {
                        onProgress("Membaca dataset BPE: $totalLines baris...")
                    }
                    line = reader.readLine()
                }
            }

            val tokenizer = runBpeMergesFromFreqMap(
                wordFreqMap = wordFreqMap,
                vocabSize = vocabSize,
                onProgress = onProgress
            )
            wordFreqMap.clear()
            tokenizer
        } catch (e: OutOfMemoryError) {
            wordFreqMap.clear()
            System.gc()
            throw IllegalStateException(
                "Memori tidak cukup. Kurangi ukuran dataset atau Vocab Size.",
                e
            )
        }
    }

    /**
     * Melatih BPE tokenizer dari string lalu menyimpannya ke context.filesDir/kotensor/bpe_model.json.
     */
    suspend fun trainBpe(
        context: Context,
        textData: String,
        vocabSize: Int,
        onProgress: (String) -> Unit = {}
    ): GlosganoBPETokenizer {
        val tokenizer = trainBpe(textData = textData, vocabSize = vocabSize, onProgress = onProgress)
        saveBpeTokenizer(context, tokenizer)
        return tokenizer
    }

    private fun processLineIntoFreqMap(
        line: String,
        specialSet: Set<String>,
        wordFreqMap: HashMap<String, Int>
    ) {
        if (line.isBlank()) return
        val preTokens = GlosganoBPETokenizer.preTokenize(line)
        for (tok in preTokens) {
            if (tok.isEmpty() || specialSet.contains(tok)) continue
            wordFreqMap[tok] = (wordFreqMap[tok] ?: 0) + 1
        }
    }

    private fun streamChatJsonFileIntoFreqMap(
        file: File,
        specialSet: Set<String>,
        wordFreqMap: HashMap<String, Int>,
        onLineChunk: (Int) -> Unit
    ) {
        try {
            JsonReader(
                BufferedReader(
                    InputStreamReader(BufferedInputStream(FileInputStream(file), BUFFER_SIZE), Charsets.UTF_8),
                    BUFFER_SIZE
                )
            ).use { jsonReader ->
                jsonReader.isLenient = true
                readJsonElementForBpe(jsonReader, specialSet, wordFreqMap, onLineChunk)
            }
        } catch (_: Throwable) {
            // Fallback streaming per baris bila format JSON bukan array standar
            BufferedReader(
                InputStreamReader(BufferedInputStream(FileInputStream(file), BUFFER_SIZE), Charsets.UTF_8),
                BUFFER_SIZE
            ).use { reader ->
                var line: String? = reader.readLine()
                while (line != null) {
                    processLineIntoFreqMap(line, specialSet, wordFreqMap)
                    onLineChunk(1)
                    line = reader.readLine()
                }
            }
        }
    }

    private fun readJsonElementForBpe(
        reader: JsonReader,
        specialSet: Set<String>,
        wordFreqMap: HashMap<String, Int>,
        onLineChunk: (Int) -> Unit
    ) {
        when (reader.peek()) {
            JsonToken.BEGIN_ARRAY -> {
                reader.beginArray()
                while (reader.hasNext()) {
                    readJsonElementForBpe(reader, specialSet, wordFreqMap, onLineChunk)
                }
                reader.endArray()
            }
            JsonToken.BEGIN_OBJECT -> {
                reader.beginObject()
                while (reader.hasNext()) {
                    val key = reader.nextName()
                    if (key == "content" && reader.peek() == JsonToken.STRING) {
                        val content = reader.nextString()
                        processLineIntoFreqMap(content, specialSet, wordFreqMap)
                        onLineChunk(1)
                    } else {
                        readJsonElementForBpe(reader, specialSet, wordFreqMap, onLineChunk)
                    }
                }
                reader.endObject()
            }
            else -> reader.skipValue()
        }
    }

    private suspend fun runBpeMergesFromFreqMap(
        wordFreqMap: HashMap<String, Int>,
        vocabSize: Int,
        onProgress: (String) -> Unit
    ): GlosganoBPETokenizer {
        val targetVocabSize = vocabSize.coerceIn(MIN_VOCAB_SIZE, MAX_VOCAB_SIZE)
        val vocab = LinkedHashMap<String, Int>(targetVocabSize + 128)
        val idToToken = ArrayList<String>(targetVocabSize + 128)

        fun getOrAddTokenId(token: String): Int {
            val existing = vocab[token]
            if (existing != null) return existing
            val newId = vocab.size
            vocab[token] = newId
            idToToken.add(token)
            return newId
        }

        for (special in GlosganoBPETokenizer.SPECIAL_TOKENS) {
            getOrAddTokenId(special)
        }
        getOrAddTokenId(GlosganoBPETokenizer.SPACE_PREFIX.toString())
        for (ch in BASE_CHAR_SET) {
            getOrAddTokenId(ch.toString())
        }

        // Konversi HashMap<String, Int> ke array primitif IntArray per kata agar hemat RAM & bebas GC
        val maxWords = wordFreqMap.size
        val wordTokens = arrayOfNulls<IntArray>(maxWords)
        val wordLens = IntArray(maxWords)
        val wordFreqs = IntArray(maxWords)
        var activeWordCount = 0

        val iterator = wordFreqMap.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val word = entry.key
            val freq = entry.value
            val len = word.length
            if (len >= 2) {
                val ids = IntArray(len)
                for (i in 0 until len) {
                    ids[i] = getOrAddTokenId(word[i].toString())
                }
                wordTokens[activeWordCount] = ids
                wordLens[activeWordCount] = len
                wordFreqs[activeWordCount] = freq
                activeWordCount++
            } else if (len == 1) {
                getOrAddTokenId(word)
            }
            iterator.remove()
        }

        val merges = ArrayList<Pair<String, String>>((targetVocabSize - vocab.size).coerceAtLeast(16))
        val pairCounts = PairCountTable()
        var iteration = 0

        try {
            while (vocab.size < targetVocabSize && activeWordCount > 0) {
                if (!currentCoroutineContext().isActive) {
                    onProgress("Pelatihan tokenizer dibatalkan, menyimpan ${vocab.size} token sementara...")
                    break
                }

                // Pastikan peta frekuensi lama dibersihkan sebelum iterasi baru (mencegah memory leak)
                pairCounts.clear()

                for (w in 0 until activeWordCount) {
                    val symbols = wordTokens[w] ?: continue
                    val len = wordLens[w]
                    if (len < 2) continue
                    val freq = wordFreqs[w]
                    for (i in 0 until len - 1) {
                        pairCounts.increment(packPair(symbols[i], symbols[i + 1]), freq)
                    }
                }

                val bestKey = pairCounts.findBestPair()
                val bestCount = pairCounts.bestCount
                if (bestKey == 0L || bestCount <= 0) {
                    break
                }

                val firstId = unpackLeft(bestKey)
                val secondId = unpackRight(bestKey)
                val firstStr = idToToken[firstId]
                val secondStr = idToToken[secondId]
                val mergedStr = firstStr + secondStr

                merges.add(Pair(firstStr, secondStr))
                val mergedId = getOrAddTokenId(mergedStr)

                // Merge in-place dan padatkan kata yang sudah menjadi 1 token agar iterasi makin cepat
                var w = 0
                while (w < activeWordCount) {
                    val symbols = wordTokens[w]
                    if (symbols == null) {
                        activeWordCount--
                        if (w < activeWordCount) {
                            wordTokens[w] = wordTokens[activeWordCount]
                            wordLens[w] = wordLens[activeWordCount]
                            wordFreqs[w] = wordFreqs[activeWordCount]
                            wordTokens[activeWordCount] = null
                        }
                        continue
                    }

                    val len = wordLens[w]
                    var readPos = 0
                    var writePos = 0
                    while (readPos < len) {
                        if (readPos < len - 1 &&
                            symbols[readPos] == firstId &&
                            symbols[readPos + 1] == secondId
                        ) {
                            symbols[writePos++] = mergedId
                            readPos += 2
                        } else {
                            if (writePos != readPos) {
                                symbols[writePos] = symbols[readPos]
                            }
                            writePos++
                            readPos++
                        }
                    }

                    if (writePos < 2) {
                        activeWordCount--
                        if (w < activeWordCount) {
                            wordTokens[w] = wordTokens[activeWordCount]
                            wordLens[w] = wordLens[activeWordCount]
                            wordFreqs[w] = wordFreqs[activeWordCount]
                        }
                        wordTokens[activeWordCount] = null
                    } else {
                        wordLens[w] = writePos
                        w++
                    }
                }

                iteration++
                if (iteration % PROGRESS_TOKEN_INTERVAL == 0 || vocab.size >= targetVocabSize) {
                    onProgress("Melatih Tokenizer... ${vocab.size}/$targetVocabSize token")
                }
            }
        } catch (_: OutOfMemoryError) {
            pairCounts.release()
            System.gc()
            onProgress("Memori hampir penuh, menyimpan hasil sementara (${vocab.size} token)...")
        } finally {
            pairCounts.release()
            for (i in wordTokens.indices) {
                wordTokens[i] = null
            }
        }

        return GlosganoBPETokenizer(vocab = vocab, merges = merges)
    }

    private fun packPair(leftId: Int, rightId: Int): Long {
        return ((leftId.toLong() + 1L) shl 32) or ((rightId.toLong() + 1L) and 0xFFFFFFFFL)
    }

    private fun unpackLeft(key: Long): Int {
        return ((key ushr 32) - 1L).toInt()
    }

    private fun unpackRight(key: Long): Int {
        return ((key and 0xFFFFFFFFL) - 1L).toInt()
    }

    /**
     * Tabel hash primitif open-addressing (Long -> Int) yang dapat dipakai ulang antar iterasi
     * tanpa alokasi objek Pair/String/Integer sehingga bebas GC lag dan hemat memori.
     */
    private class PairCountTable(initialCapacity: Int = 16384) {
        private var capacity = Integer.highestOneBit((initialCapacity - 1).coerceAtLeast(16)) shl 1
        private var mask = capacity - 1
        private var keys = LongArray(capacity)
        private var counts = IntArray(capacity)
        private var size = 0
        private var threshold = (capacity * 0.65).toInt()

        var bestCount: Int = 0
            private set

        fun clear() {
            if (size > 0 && capacity > 0) {
                keys.fill(0L)
                counts.fill(0)
                size = 0
            }
            bestCount = 0
        }

        fun release() {
            keys = LongArray(0)
            counts = IntArray(0)
            size = 0
            capacity = 0
            mask = 0
            threshold = 0
            bestCount = 0
        }

        fun increment(key: Long, delta: Int) {
            var slot = mix64(key) and mask
            while (true) {
                val existing = keys[slot]
                if (existing == 0L) {
                    keys[slot] = key
                    counts[slot] = delta
                    size++
                    if (size >= threshold) {
                        rehash()
                    }
                    return
                } else if (existing == key) {
                    counts[slot] += delta
                    return
                }
                slot = (slot + 1) and mask
            }
        }

        fun findBestPair(): Long {
            var bestKey = 0L
            var maxCount = 0
            val k = keys
            val c = counts
            for (i in k.indices) {
                val key = k[i]
                if (key != 0L) {
                    val cnt = c[i]
                    if (cnt > maxCount) {
                        maxCount = cnt
                        bestKey = key
                    }
                }
            }
            bestCount = maxCount
            return bestKey
        }

        private fun rehash() {
            val newCap = capacity shl 1
            val newMask = newCap - 1
            val newKeys = LongArray(newCap)
            val newCounts = IntArray(newCap)
            for (i in keys.indices) {
                val key = keys[i]
                if (key != 0L) {
                    var slot = mix64(key) and newMask
                    while (newKeys[slot] != 0L) {
                        slot = (slot + 1) and newMask
                    }
                    newKeys[slot] = key
                    newCounts[slot] = counts[i]
                }
            }
            keys = newKeys
            counts = newCounts
            capacity = newCap
            mask = newMask
            threshold = (newCap * 0.65).toInt()
        }

        private fun mix64(z: Long): Int {
            var x = z xor (z ushr 32)
            x *= 0x517cc1b727220a95L
            x = x xor (x ushr 29)
            return (x xor (x ushr 16)).toInt()
        }
    }

    fun saveBpeTokenizer(context: Context, tokenizer: GlosganoBPETokenizer): File {
        val outFile = getBpeModelFile(context)
        val tempFile = File(outFile.parentFile, "${outFile.name}.tmp")

        val vocabJson = JSONObject()
        for ((token, id) in tokenizer.vocab) {
            vocabJson.put(token, id)
        }

        val mergesJson = JSONArray()
        for ((left, right) in tokenizer.merges) {
            val pairArray = JSONArray()
            pairArray.put(left)
            pairArray.put(right)
            mergesJson.put(pairArray)
        }

        val root = JSONObject().apply {
            put("version", 1)
            put("vocab_size", tokenizer.vocabularySize)
            put("vocab", vocabJson)
            put("merges", mergesJson)
        }

        try {
            tempFile.writeText(root.toString(), Charsets.UTF_8)
            if (outFile.exists()) outFile.delete()
            if (!tempFile.renameTo(outFile)) {
                tempFile.copyTo(outFile, overwrite = true)
                tempFile.delete()
            }
        } catch (t: Throwable) {
            if (tempFile.exists()) tempFile.delete()
            throw t
        }
        return outFile
    }

    fun loadBpeTokenizer(context: Context): GlosganoBPETokenizer? {
        val file = getBpeModelFile(context)
        if (!file.exists() || file.length() == 0L) return null

        return try {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val vocabObj = root.optJSONObject("vocab") ?: return null
            val vocab = LinkedHashMap<String, Int>(vocabObj.length())
            val keys = vocabObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                vocab[key] = vocabObj.getInt(key)
            }
            if (vocab.isEmpty()) return null

            val mergesArr = root.optJSONArray("merges") ?: JSONArray()
            val merges = ArrayList<Pair<String, String>>(mergesArr.length())
            for (i in 0 until mergesArr.length()) {
                val pairArr = mergesArr.optJSONArray(i) ?: continue
                if (pairArr.length() >= 2) {
                    merges.add(Pair(pairArr.getString(0), pairArr.getString(1)))
                }
            }

            GlosganoBPETokenizer(vocab = vocab, merges = merges)
        } catch (_: Throwable) {
            null
        }
    }
}
