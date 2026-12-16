package com.example.ai.gamestudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipInputStream

class GameProjectZipperTest {

    @Test
    fun zipDirectory_compressesRecursivelyWithRelativeEntryPaths() {
        val tempRoot = Files.createTempDirectory("zipper_test").toFile()
        try {
            val projectDir = File(tempRoot, "GameTembak").apply { mkdirs() }
            File(projectDir, "index.html").writeText("<html><body>Game</body></html>", Charsets.UTF_8)
            val assetsDir = File(projectDir, "assets").apply { mkdirs() }
            File(assetsDir, "readme.txt").writeText("sprite-data", Charsets.UTF_8)
            val scriptsDir = File(projectDir, "scripts").apply { mkdirs() }
            File(scriptsDir, "player.js").writeText("const hp = 100;", Charsets.UTF_8)

            val outputZip = File(tempRoot, "GameTembak_export.zip")
            val result = GameProjectZipper.zipDirectory(projectDir, outputZip)

            assertNotNull(result)
            assertTrue(outputZip.exists())

            val entries = linkedMapOf<String, String>()
            ZipInputStream(outputZip.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            assertEquals(
                setOf("index.html", "assets/readme.txt", "scripts/player.js"),
                entries.keys
            )
            assertEquals("<html><body>Game</body></html>", entries["index.html"])
            assertEquals("sprite-data", entries["assets/readme.txt"])
            assertEquals("const hp = 100;", entries["scripts/player.js"])
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun zipDirectory_returnsNullWhenMissingOrEmpty() {
        val tempRoot = Files.createTempDirectory("zipper_empty_test").toFile()
        try {
            val emptyDir = File(tempRoot, "EmptyGame").apply { mkdirs() }
            val outZip = File(tempRoot, "EmptyGame_export.zip")

            assertNull(GameProjectZipper.zipDirectory(emptyDir, outZip))
            assertNull(GameProjectZipper.zipDirectory(File(tempRoot, "NonExistent"), outZip))
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
