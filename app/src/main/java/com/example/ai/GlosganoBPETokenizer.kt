package com.example.ai

import io.kotensor.core.Tokenizer

/**
 * Tokenizer Byte-Pair Encoding (BPE) kustom level kata/sub-kata untuk Kotensor.
 * Menggantikan SimpleTokenizer (character-level) agar keluaran model berupa kata/sub-kata utuh.
 */
class GlosganoBPETokenizer(
    val vocab: Map<String, Int>,
    val merges: List<Pair<String, String>>
) : Tokenizer {

    companion object {
        const val UNK_TOKEN = "<unk>"
        const val IM_START_TOKEN = "<|im_start|>"
        const val IM_END_TOKEN = "<|im_end|>"
        const val USER_TOKEN = "<|user|>"
        const val ASSISTANT_TOKEN = "<|assistant|>"
        const val SYSTEM_TOKEN = "<|system|>"
        const val SPACE_PREFIX = 'Ġ'

        val SPECIAL_TOKENS = listOf(
            IM_START_TOKEN,
            IM_END_TOKEN,
            USER_TOKEN,
            ASSISTANT_TOKEN,
            SYSTEM_TOKEN,
            UNK_TOKEN,
            "\n"
        )

        private val SPECIAL_SPLIT_REGEX = Regex(
            """(<\|im_start\|>|<\|im_end\|>|<\|user\|>|<\|assistant\|>|<\|system\|>|<unk>|\n)"""
        )
        private val PRE_TOKEN_REGEX = Regex(
            """ ?[^\s\p{P}]+| ?\p{P}+| +"""
        )

        /**
         * Memecah teks menjadi token awal dengan mempertahankan special token (seperti <|user|>)
         * serta menandai spasi awal kata memakai karakter 'Ġ'.
         */
        fun preTokenize(text: String): List<String> {
            if (text.isEmpty()) return emptyList()
            val result = ArrayList<String>()
            var lastEnd = 0

            for (match in SPECIAL_SPLIT_REGEX.findAll(text)) {
                if (match.range.first > lastEnd) {
                    val segment = text.substring(lastEnd, match.range.first)
                    appendRegularPreTokens(segment, result)
                }
                result.add(match.value)
                lastEnd = match.range.last + 1
            }

            if (lastEnd < text.length) {
                appendRegularPreTokens(text.substring(lastEnd), result)
            }
            return result
        }

        private fun appendRegularPreTokens(segment: String, out: MutableList<String>) {
            val normalized = segment.replace("\r\n", "\n").replace('\r', ' ').replace('\t', ' ')
            for (match in PRE_TOKEN_REGEX.findAll(normalized)) {
                val raw = match.value
                if (raw.isNotEmpty()) {
                    out.add(raw.replace(' ', SPACE_PREFIX))
                }
            }
        }
    }

    private val idToToken: Map<Int, String> = vocab.entries.associate { (tok, id) -> id to tok }
    private val mergeRanks: Map<Pair<String, String>, Int> =
        merges.withIndex().associate { (index, pair) -> pair to index }
    private val specialSet: Set<String> = SPECIAL_TOKENS.toSet()
    private val unkId: Int = vocab[UNK_TOKEN] ?: 0
    private val bpeCache = HashMap<String, List<String>>()

    override val vocabularySize: Int
        get() = vocab.size

    override fun encode(text: String): IntArray {
        if (text.isEmpty()) return IntArray(0)
        val preTokens = preTokenize(text)
        val tokenIds = ArrayList<Int>(preTokens.size * 2)

        for (preToken in preTokens) {
            if (specialSet.contains(preToken)) {
                tokenIds.add(vocab[preToken] ?: unkId)
                continue
            }

            val bpePieces = applyBpe(preToken)
            for (piece in bpePieces) {
                val directId = vocab[piece]
                if (directId != null) {
                    tokenIds.add(directId)
                } else {
                    // Fallback per karakter jika simbol gabungan belum ada di vocab
                    for (ch in piece) {
                        tokenIds.add(vocab[ch.toString()] ?: unkId)
                    }
                }
            }
        }
        return tokenIds.toIntArray()
    }

    /**
     * Meng-encode teks sambil memastikan seluruh ID token berada di rentang [0, maxVocabSize - 1]
     * agar kompatibel dengan konfigurasi SupraConfig.vocabSize untuk RAM perangkat mobile.
     */
    fun encodeBounded(text: String, maxVocabSize: Int): IntArray {
        val raw = encode(text)
        if (raw.isEmpty() || maxVocabSize <= 0) return raw
        val safeUnk = unkId.coerceIn(0, maxVocabSize - 1)
        for (i in raw.indices) {
            val id = raw[i]
            if (id < 0 || id >= maxVocabSize) {
                raw[i] = safeUnk
            }
        }
        return raw
    }

    override fun decode(tokens: IntArray): String {
        if (tokens.isEmpty()) return ""
        val sb = StringBuilder()
        for (id in tokens) {
            val tokenStr = idToToken[id] ?: continue
            if (tokenStr == UNK_TOKEN) continue
            sb.append(tokenStr)
        }
        return sb.toString()
            .replace(SPACE_PREFIX, ' ')
            .replace('▁', ' ')
    }

    private fun applyBpe(word: String): List<String> {
        bpeCache[word]?.let { return it }
        if (word.length <= 1) {
            val single = listOf(word)
            bpeCache[word] = single
            return single
        }

        var symbols = word.map { it.toString() }.toMutableList()

        while (symbols.size >= 2) {
            var bestPair: Pair<String, String>? = null
            var bestRank = Int.MAX_VALUE

            for (i in 0 until symbols.size - 1) {
                val pair = Pair(symbols[i], symbols[i + 1])
                val rank = mergeRanks[pair]
                if (rank != null && rank < bestRank) {
                    bestRank = rank
                    bestPair = pair
                }
            }

            if (bestPair == null) break

            val mergedFirst = bestPair.first
            val mergedSecond = bestPair.second
            val mergedToken = mergedFirst + mergedSecond
            val nextSymbols = ArrayList<String>(symbols.size)

            var i = 0
            while (i < symbols.size) {
                if (i < symbols.size - 1 &&
                    symbols[i] == mergedFirst &&
                    symbols[i + 1] == mergedSecond
                ) {
                    nextSymbols.add(mergedToken)
                    i += 2
                } else {
                    nextSymbols.add(symbols[i])
                    i += 1
                }
            }
            symbols = nextSymbols
        }

        if (bpeCache.size < 4096) {
            bpeCache[word] = symbols
        }
        return symbols
    }
}
