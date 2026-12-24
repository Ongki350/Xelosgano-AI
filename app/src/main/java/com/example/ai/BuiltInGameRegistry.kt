package com.example.ai

data class BuiltInGame(
    val id: String,
    val name: String,
    val description: String,
    val assetPath: String
)

object BuiltInGameRegistry {
    const val BLOCK_WORLD_ID = "block_world"

    val games: List<BuiltInGame> = listOf(
        BuiltInGame(
            id = BLOCK_WORLD_ID,
            name = "Block World (Steve)",
            description = "Game 3D mirip Minecraft di mana AI mengontrol Steve secara otonom.",
            assetPath = "games/block_world/"
        )
    )

    fun findById(id: String): BuiltInGame? {
        return games.firstOrNull { it.id == id }
    }
}
