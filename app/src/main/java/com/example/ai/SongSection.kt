package com.example.ai

data class SongSection(
    val name: String,
    val pianoNotes: List<Pair<Double, Int>>, // frequency, durationMs
    val bassNotes: List<Pair<Double, Int>>,
    val rhythm: String, // "none" | "kick" | "snare" | "basic"
    val bpm: Int,
    val durationMs: Int
)
