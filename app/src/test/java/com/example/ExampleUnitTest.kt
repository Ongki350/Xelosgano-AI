package com.example.ai

import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun webSource_and_webSearchResult_creation() {
        val sources = listOf(
            WebSource(title = "DuckDuckGo", url = "https://duckduckgo.com"),
            WebSource(title = "Android Dev", url = "https://developer.android.com")
        )
        val result = WebSearchResult(
            contextText = "Sample search context",
            sources = sources
        )

        assertEquals("Sample search context", result.contextText)
        assertEquals(2, result.sources.size)
        assertEquals("DuckDuckGo", result.sources[0].title)
        assertEquals("https://duckduckgo.com", result.sources[0].url)
    }
}
