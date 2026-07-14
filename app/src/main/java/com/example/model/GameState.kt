package com.example.model

enum class GameScreenState {
    START,
    PLAYING,
    PAUSED,
    GAME_OVER
}

data class GameState(
    val ballX: Float = 500f,
    val ballY: Float = 800f,
    val ballVx: Float = 0f,
    val ballVy: Float = 0f,
    val playerPaddleX: Float = 500f,
    val aiPaddleX: Float = 500f,
    val playerScore: Int = 0,
    val aiScore: Int = 0,
    val hitCount: Int = 0,
    val speedMultiplier: Float = 1.0f,
    val screenState: GameScreenState = GameScreenState.START,
    val difficulty: GameDifficulty = GameDifficulty.MEDIUM,
    val winner: String? = null,
    val particles: List<Particle> = emptyList()
)
