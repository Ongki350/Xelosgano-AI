package com.example.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class GameAgentHelperTest {

    @Test
    fun parseAiResponseToFileEdit_parsesMultipleBlocksAndFences() {
        val aiOutput = """
            [EDIT] index.html
            [LINE] 3
            [ACTION] REPLACE
            [CONTENT]
            ```html
            <canvas id="gameCanvas" width="400" height="500"></canvas>
            ```

            [EDIT] game.js
            [LINE] 2
            [ACTION] INSERT
            [CONTENT]
            const speed = 10;

            [EDIT] game.js
            [LINE] 5
            [ACTION] DELETE
            [CONTENT]
        """.trimIndent()

        val edits = GameAgentHelper.parseAiResponseToFileEdit(aiOutput)
        assertEquals(3, edits.size)

        assertEquals("index.html", edits[0].fileName)
        assertEquals(3, edits[0].lineNumber)
        assertEquals("REPLACE", edits[0].operation)
        assertEquals("""<canvas id="gameCanvas" width="400" height="500"></canvas>""", edits[0].newContent)

        assertEquals("game.js", edits[1].fileName)
        assertEquals(2, edits[1].lineNumber)
        assertEquals("INSERT", edits[1].operation)
        assertEquals("const speed = 10;", edits[1].newContent)

        assertEquals("game.js", edits[2].fileName)
        assertEquals(5, edits[2].lineNumber)
        assertEquals("DELETE", edits[2].operation)
    }

    @Test
    fun applyEditsToDirectory_appliesReplaceInsertDeletePreservingLineNumbers() {
        val tempDir = Files.createTempDirectory("game_studio_test").toFile()
        try {
            val htmlFile = File(tempDir, "index.html")
            val initialHtml = listOf(
                "<html>",
                "<body>",
                "<h1>Old Title</h1>",
                "<p>Footer</p>",
                "</body>",
                "</html>"
            ).joinToString("\n")
            htmlFile.writeText(initialHtml, Charsets.UTF_8)

            val edits = listOf(
                FileEdit(
                    fileName = "index.html",
                    lineNumber = 3,
                    newContent = "<canvas id=\"gameCanvas\"></canvas>",
                    operation = "REPLACE"
                ),
                FileEdit(
                    fileName = "index.html",
                    lineNumber = 4,
                    newContent = "",
                    operation = "DELETE"
                ),
                FileEdit(
                    fileName = "index.html",
                    lineNumber = 5,
                    newContent = "<script src=\"game.js\"></script>",
                    operation = "INSERT"
                )
            )

            val ok = GameAgentHelper.applyEditsToDirectory(tempDir, edits)
            assertTrue(ok)

            val updatedLines = htmlFile.readText(Charsets.UTF_8).split("\n")
            assertEquals(
                listOf(
                    "<html>",
                    "<body>",
                    "<canvas id=\"gameCanvas\"></canvas>",
                    "<script src=\"game.js\"></script>",
                    "</body>",
                    "</html>"
                ),
                updatedLines
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun applyEditsToDirectory_returnsFalseForEmptyEdits() {
        val tempDir = Files.createTempDirectory("game_studio_empty").toFile()
        try {
            assertFalse(GameAgentHelper.applyEditsToDirectory(tempDir, emptyList()))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun parseGeneratedNewGame_extractsHtmlAndJs() {
        val aiOutput = """
            [FILE] index.html
            <!DOCTYPE html>
            <html><body><canvas id="c"></canvas></body></html>
            [FILE] game.js
            const c = document.getElementById("c");
        """.trimIndent()

        val parsed = GameAgentHelper.parseGeneratedNewGame(aiOutput)
        assertTrue(parsed.indexHtml.contains("<canvas id=\"c\"></canvas>"))
        assertTrue(parsed.indexHtml.contains("<script src=\"game.js\"></script>"))
        assertTrue(parsed.gameJs.contains("document.getElementById(\"c\")"))
    }
}
