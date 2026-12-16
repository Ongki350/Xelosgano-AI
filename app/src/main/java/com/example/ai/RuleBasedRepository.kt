package com.example.ai

import android.content.Context
import java.io.File

object RuleBasedRepository {
    @Volatile
    var isRuleBasedLoaded: Boolean = false
        private set

    @Volatile
    var entries: List<RuleBasedEntry> = emptyList()
        private set

    fun load(context: Context, file: File): Boolean {
        if (!file.exists() || !RuleBasedAiHelper.isRuleBasedFile(file)) {
            free()
            return false
        }
        val parsed = RuleBasedAiHelper.loadRuleBased(file)
        if (parsed.isEmpty()) {
            free()
            return false
        }
        entries = parsed
        isRuleBasedLoaded = true
        return true
    }

    fun free() {
        isRuleBasedLoaded = false
        entries = emptyList()
    }
}
