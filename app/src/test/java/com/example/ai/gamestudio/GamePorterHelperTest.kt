package com.example.ai.gamestudio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GamePorterHelperTest {

    @Test
    fun analyzePcCode_detectsKeyboardAndDesktopDisplayAndClarifiesBuildTools() {
        val gdscriptCode = """
            extends CharacterBody2D
            var speed = 250
            func _physics_process(delta):
                if Input.is_action_pressed("ui_right"):
                    position.x += speed * delta
                DisplayServer.window_set_size(Vector2i(1920, 1080))
        """.trimIndent()

        val htmlAnalysis = GamePorterHelper.analyzePcCode(gdscriptCode, GamePorterHelper.PLATFORM_HTML5_CANVAS)
        assertTrue(htmlAnalysis.contains("GDScript"))
        assertTrue(htmlAnalysis.contains("touch", ignoreCase = true))
        assertTrue(htmlAnalysis.contains("Cordova", ignoreCase = true))
        assertTrue(htmlAnalysis.contains(".exe", ignoreCase = true))

        val godotAnalysis = GamePorterHelper.analyzePcCode(gdscriptCode, GamePorterHelper.PLATFORM_GODOT_MOBILE)
        assertTrue(godotAnalysis.contains("Godot Export", ignoreCase = true))
        assertTrue(godotAnalysis.contains("TouchScreenButton", ignoreCase = true))
    }

    @Test
    fun convertToAndroidTemplate_generatesHtml5AndGodotTemplates() {
        val pythonSample = """
            import pygame
            speed = 8
            score = 0
            # jump mechanic
        """.trimIndent()

        val htmlTemplate = GamePorterHelper.convertToAndroidTemplate(pythonSample, "SpaceRunner")
        assertTrue(htmlTemplate.contains("[FILE] index.html"))
        assertTrue(htmlTemplate.contains("[FILE] game.js"))
        assertTrue(htmlTemplate.contains("SpaceRunner"))
        assertTrue(htmlTemplate.contains("touchstart"))

        val godotTemplate = GamePorterHelper.convertToAndroidTemplate(
            pythonSample,
            "SpaceRunner",
            GamePorterHelper.PLATFORM_GODOT_MOBILE
        )
        assertTrue(godotTemplate.contains("[FILE] game_main.gd"))
        assertTrue(godotTemplate.contains("InputEventScreenTouch"))
        assertTrue(godotTemplate.contains("Godot Export"))
    }

    @Test
    fun generatePortingChecklist_returnsKeyPortingTasks() {
        val listHtml = GamePorterHelper.generatePortingChecklist()
        assertFalse(listHtml.isEmpty())
        assertTrue(listHtml.any { it.contains("WebP", ignoreCase = true) })
        assertTrue(listHtml.any { it.contains("touchscreen", ignoreCase = true) })
        assertTrue(listHtml.any { it.contains("Cordova", ignoreCase = true) })

        val listGodot = GamePorterHelper.generatePortingChecklist(GamePorterHelper.PLATFORM_GODOT_MOBILE)
        assertTrue(listGodot.any { it.contains("Godot Export", ignoreCase = true) })
    }
}
