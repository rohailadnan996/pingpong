package com.example.model

enum class GameDifficulty(
    val displayName: String,
    val aiSpeed: Float,
    val paddleWidth: Float,
    val speedIncreasePer5Hits: Float
) {
    EASY("Easy", 4.5f, 220f, 0.08f),
    MEDIUM("Medium", 7.0f, 170f, 0.12f),
    HARD("Hard", 10.0f, 130f, 0.16f)
}
