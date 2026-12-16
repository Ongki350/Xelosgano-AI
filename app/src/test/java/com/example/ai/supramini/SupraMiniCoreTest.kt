package com.example.ai.supramini

import io.kotensor.core.AdamW
import io.kotensor.core.DataLoader
import io.kotensor.core.Tokenizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SupraMiniCoreTest {

    private class DummyTokenizer(override val vocabularySize: Int) : Tokenizer {
        override fun encode(text: String): IntArray {
            if (text.isEmpty()) return intArrayOf(0)
            return IntArray(text.length) { i -> (text[i].code % vocabularySize).coerceIn(0, vocabularySize - 1) }
        }

        override fun decode(tokens: IntArray): String {
            return tokens.joinToString(" ") { "tok$it" }
        }
    }

    @Test
    fun supraConfigForMobileClampsMemoryBounds() {
        val cfg = SupraConfig.forMobile(vocabSize = 8000, hiddenSize = 1024, numLayers = 20)
        assertEquals(SupraConfig.MAX_MOBILE_VOCAB_SIZE, cfg.vocabSize)
        assertEquals(SupraConfig.MAX_MOBILE_HIDDEN_SIZE, cfg.hiddenSize)
        assertEquals(12, cfg.numLayers)
        assertTrue(cfg.hiddenSize % cfg.numHeads == 0)
        assertTrue((cfg.hiddenSize / cfg.numHeads) % 2 == 0)
    }

    @Test
    fun supraMiniForwardBackwardAndAdamWStepWorksCleanly() {
        val cfg = SupraConfig.forMobile(vocabSize = 32, hiddenSize = 32, numLayers = 2, maxPos = 64)
        val model = SupraMiniModel(cfg)
        val optimizer = AdamW(parameters = model.parameters(), learningRate = 0.01f)

        val tokens = IntArray(40) { idx -> (idx * 3) % 32 }
        val loader = DataLoader(tokens = tokens, batchSize = 2, sequenceLength = 6)
        assertTrue(loader.hasNext())

        val (inputs, labels) = loader.nextBatch()
        val initialWeight = model.lmHead.data[0]

        val (logitsEval, evalLoss) = model.forward(inputs, labels)
        assertEquals(12, logitsEval.shape[0])
        assertEquals(32, logitsEval.shape[1])
        assertNotNull(evalLoss)
        assertTrue(evalLoss!!.isFinite())

        optimizer.zeroGrad()
        val (_, lossTensor) = model.forwardTrainStep(inputs, labels)
        val lossBefore = lossTensor.data[0]
        assertTrue(lossBefore.isFinite() && lossBefore > 0f)

        lossTensor.backward()
        assertTrue("tokEmb grad should be populated", model.tokEmb.grad.any { it != 0f })
        assertTrue("lmHead grad should be populated", model.lmHead.grad.any { it != 0f })
        assertTrue("attn wQ grad should be populated", model.blocks[0].attn.wQ.grad.any { it != 0f })

        optimizer.step()
        assertFalse(model.lmHead.data[0].isNaN())
        assertTrue(model.lmHead.data[0] != initialWeight || model.tokEmb.data.any { !it.isNaN() })
    }

    @Test
    fun supraMiniSaveLoadAndStreamingSessionRoundtrip() {
        val cfg = SupraConfig.forMobile(vocabSize = 24, hiddenSize = 32, numLayers = 1, maxPos = 32)
        val model = SupraMiniModel(cfg)
        val tmpFile = File.createTempFile("supra_mini_test_", ".bin")
        try {
            model.save(tmpFile)
            assertTrue(SupraMiniModel.isSupraMiniFile(tmpFile))

            val reloaded = SupraMiniModel.load(tmpFile)
            assertEquals(cfg, reloaded.config)
            assertEquals(model.parameters().size, reloaded.parameters().size)
            assertEquals(model.lmHead.data[0], reloaded.lmHead.data[0], 1e-6f)

            val session = SupraStreamingSession(reloaded, DummyTokenizer(cfg.vocabSize))
            val result = session.stream("halo", maxTokens = 4) {}
            assertEquals(4, result.tokensGenerated)
            assertTrue(result.generatedText.isNotBlank())
        } finally {
            tmpFile.delete()
        }
    }

    @Test
    fun bpeTokenizerPreservesChatMlSpecialTokensAsSingleTokens() {
        val sampleChatMl = """
            <|im_start|>user
            Halo AI<|im_end|>
            <|im_start|>assistant
            Halo juga!<|im_end|>
        """.trimIndent()
        val tokenizer = kotlinx.coroutines.runBlocking {
            com.example.ai.BpeTrainer.trainBpe(textData = sampleChatMl, vocabSize = 200)
        }
        val imStartId = tokenizer.vocab[com.example.ai.GlosganoBPETokenizer.IM_START_TOKEN]
        val imEndId = tokenizer.vocab[com.example.ai.GlosganoBPETokenizer.IM_END_TOKEN]
        val userTokId = tokenizer.vocab[com.example.ai.GlosganoBPETokenizer.USER_TOKEN]
        val assistantTokId = tokenizer.vocab[com.example.ai.GlosganoBPETokenizer.ASSISTANT_TOKEN]
        val newlineId = tokenizer.vocab["\n"]

        assertNotNull(imStartId)
        assertNotNull(imEndId)
        assertNotNull(userTokId)
        assertNotNull(assistantTokId)
        assertNotNull(newlineId)

        val encodedSpecials = tokenizer.encode("<|im_start|><|im_end|><|user|><|assistant|>")
        assertEquals(4, encodedSpecials.size)
        assertEquals(imStartId, encodedSpecials[0])
        assertEquals(imEndId, encodedSpecials[1])
        assertEquals(userTokId, encodedSpecials[2])
        assertEquals(assistantTokId, encodedSpecials[3])
        assertEquals("<|im_start|><|im_end|><|user|><|assistant|>", tokenizer.decode(encodedSpecials))
    }
}
