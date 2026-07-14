package com.example.viewmodel

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import com.example.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.*
import kotlin.random.Random

class GameViewModel : ViewModel() {

    private val _gameState = MutableStateFlow(GameState())
    val gameState = _gameState.asStateFlow()

    // Fixed Logical Dimensions of the Pong Court
    val logicalWidth = 1000f
    val logicalHeight = 1600f

    // Constants
    val ballRadius = 14f
    val paddleHeight = 24f
    val playerPaddleY = 1600f - 80f // 1520f
    val aiPaddleY = 80f

    private val baseBallSpeed = 8.5f
    private val maxAngleSpeedX = 8.5f

    // Colors
    private val colorNeonGreen = Color(0xFF10FA72)
    private val colorNeonPink = Color(0xFFFA10A5)
    private val colorNeonBlue = Color(0xFF10E2FA)
    private val colorGold = Color(0xFFFFD700)

    fun setDifficulty(difficulty: GameDifficulty) {
        _gameState.update {
            it.copy(
                difficulty = difficulty,
                playerPaddleX = logicalWidth / 2f,
                aiPaddleX = logicalWidth / 2f
            )
        }
    }

    fun startGame() {
        val (vx, vy) = getInitialBallVelocity()
        _gameState.update {
            it.copy(
                screenState = GameScreenState.PLAYING,
                ballX = logicalWidth / 2f,
                ballY = logicalHeight / 2f,
                ballVx = vx,
                ballVy = vy,
                playerPaddleX = logicalWidth / 2f,
                aiPaddleX = logicalWidth / 2f,
                playerScore = 0,
                aiScore = 0,
                hitCount = 0,
                speedMultiplier = 1.0f,
                winner = null,
                particles = emptyList()
            )
        }
    }

    fun pauseGame() {
        _gameState.update {
            if (it.screenState == GameScreenState.PLAYING) {
                it.copy(screenState = GameScreenState.PAUSED)
            } else if (it.screenState == GameScreenState.PAUSED) {
                it.copy(screenState = GameScreenState.PLAYING)
            } else {
                it
            }
        }
    }

    fun resetToStart() {
        _gameState.update {
            GameState(difficulty = it.difficulty)
        }
    }

    fun movePlayerPaddleBy(amount: Float) {
        if (_gameState.value.screenState != GameScreenState.PLAYING) return
        
        _gameState.update {
            val paddleWidth = it.difficulty.paddleWidth
            val newX = (it.playerPaddleX + amount).coerceIn(paddleWidth / 2f, logicalWidth - paddleWidth / 2f)
            it.copy(playerPaddleX = newX)
        }
    }

    fun setPlayerPaddleX(x: Float) {
        if (_gameState.value.screenState != GameScreenState.PLAYING) return

        _gameState.update {
            val paddleWidth = it.difficulty.paddleWidth
            val newX = x.coerceIn(paddleWidth / 2f, logicalWidth - paddleWidth / 2f)
            it.copy(playerPaddleX = newX)
        }
    }

    fun gameTick() {
        val state = _gameState.value
        if (state.screenState != GameScreenState.PLAYING) {
            // Even when paused/gameover, let's update particles for visual fade-out
            if (state.particles.isNotEmpty()) {
                val updatedParticles = state.particles.map { it.update() }.filter { it.life > 0 }
                _gameState.update { it.copy(particles = updatedParticles) }
            }
            return
        }

        // 1. Update Particles
        val updatedParticles = state.particles.map { it.update() }.filter { it.life > 0 }.toMutableList()

        // 2. Predict next Ball positions using speedMultiplier
        val currentSpeedMultiplier = state.speedMultiplier
        var nextX = state.ballX + state.ballVx * currentSpeedMultiplier
        var nextY = state.ballY + state.ballVy * currentSpeedMultiplier

        var newVx = state.ballVx
        var newVy = state.ballVy
        var hitHappened = false
        var currentHitCount = state.hitCount
        var newSpeedMultiplier = currentSpeedMultiplier

        val paddleWidth = state.difficulty.paddleWidth

        // 3. Wall Collisions (Left & Right)
        if (nextX - ballRadius <= 0f) {
            nextX = ballRadius
            newVx = abs(state.ballVx) // Bounce right
            updatedParticles.addAll(createSparkParticles(0f, nextY, colorNeonBlue))
        } else if (nextX + ballRadius >= logicalWidth) {
            nextX = logicalWidth - ballRadius
            newVx = -abs(state.ballVx) // Bounce left
            updatedParticles.addAll(createSparkParticles(logicalWidth, nextY, colorNeonBlue))
        }

        // 4. Paddle Collisions
        // PLAYER Paddle (Bottom)
        val playerPaddleTop = playerPaddleY - paddleHeight / 2f
        val playerPaddleBottom = playerPaddleY + paddleHeight / 2f
        if (state.ballY <= playerPaddleTop && nextY >= playerPaddleTop) {
            // Ball crossed the paddle plane vertically
            if (nextX >= state.playerPaddleX - paddleWidth / 2f && nextX <= state.playerPaddleX + paddleWidth / 2f) {
                // Ball hits paddle
                nextY = playerPaddleTop - ballRadius
                
                // Calculate bounce angle depending on hit location
                val relativeHit = (nextX - state.playerPaddleX) / (paddleWidth / 2f)
                val angleRad = (relativeHit.coerceIn(-1.0f, 1.0f)) * (Math.PI / 4.0).toFloat() // up to 45 degree angle

                newVx = baseBallSpeed * sin(angleRad)
                newVy = -baseBallSpeed * cos(angleRad)
                hitHappened = true

                updatedParticles.addAll(createSparkParticles(nextX, playerPaddleTop, colorNeonGreen))
            }
        }

        // AI Paddle (Top)
        val aiPaddleTop = aiPaddleY - paddleHeight / 2f
        val aiPaddleBottom = aiPaddleY + paddleHeight / 2f
        if (state.ballY >= aiPaddleBottom && nextY <= aiPaddleBottom) {
            // Ball crossed the AI paddle plane vertically
            if (nextX >= state.aiPaddleX - paddleWidth / 2f && nextX <= state.aiPaddleX + paddleWidth / 2f) {
                // Ball hits paddle
                nextY = aiPaddleBottom + ballRadius

                val relativeHit = (nextX - state.aiPaddleX) / (paddleWidth / 2f)
                val angleRad = (relativeHit.coerceIn(-1.0f, 1.0f)) * (Math.PI / 4.0).toFloat()

                newVx = baseBallSpeed * sin(angleRad)
                newVy = baseBallSpeed * cos(angleRad)
                hitHappened = true

                updatedParticles.addAll(createSparkParticles(nextX, aiPaddleBottom, colorNeonPink))
            }
        }

        // 5. AI Paddle Tracking (Adjustable delay/speed to make it beatable)
        val diffX = state.ballX - state.aiPaddleX
        val aiBaseSpeed = state.difficulty.aiSpeed
        // Scale AI tracking speed with ball speed but slightly slower so it is beatable
        val aiMaxMove = aiBaseSpeed * (1.0f + (currentSpeedMultiplier - 1.0f) * 0.4f)
        val newAiPaddleX = (state.aiPaddleX + diffX.coerceIn(-aiMaxMove, aiMaxMove))
            .coerceIn(paddleWidth / 2f, logicalWidth - paddleWidth / 2f)

        // 6. Difficulty Speed Scaling (Every 5 hits, speed increases slightly)
        if (hitHappened) {
            currentHitCount++
            if (currentHitCount % 5 == 0) {
                newSpeedMultiplier = (currentSpeedMultiplier + state.difficulty.speedIncreasePer5Hits).coerceAtMost(2.5f)
                // Add special gold sparkles on speed increase
                updatedParticles.addAll(createSparkParticles(nextX, nextY, colorGold))
            }
        }

        // 7. Scoring Events (Passing the paddles)
        var newPlayerScore = state.playerScore
        var newAiScore = state.aiScore
        var finalScreenState = state.screenState
        var winner: String? = null

        if (nextY > logicalHeight) {
            // AI Scores! (Ball went off bottom)
            newAiScore++
            updatedParticles.addAll(createSparkParticles(state.ballX, logicalHeight - ballRadius, colorNeonPink))
            if (newAiScore >= 10) {
                finalScreenState = GameScreenState.GAME_OVER
                winner = "AI"
            } else {
                // Reset Ball
                nextX = logicalWidth / 2f
                nextY = logicalHeight / 2f
                val (vx, vy) = getInitialBallVelocity()
                newVx = vx
                newVy = vy
                currentHitCount = 0
                newSpeedMultiplier = 1.0f
            }
        } else if (nextY < 0f) {
            // Player Scores! (Ball went off top)
            newPlayerScore++
            updatedParticles.addAll(createSparkParticles(state.ballX, ballRadius, colorNeonGreen))
            if (newPlayerScore >= 10) {
                finalScreenState = GameScreenState.GAME_OVER
                winner = "Player"
            } else {
                // Reset Ball
                nextX = logicalWidth / 2f
                nextY = logicalHeight / 2f
                val (vx, vy) = getInitialBallVelocity()
                newVx = vx
                newVy = vy
                currentHitCount = 0
                newSpeedMultiplier = 1.0f
            }
        }

        // Update complete GameState
        _gameState.update {
            it.copy(
                ballX = nextX,
                ballY = nextY,
                ballVx = newVx,
                ballVy = newVy,
                aiPaddleX = newAiPaddleX,
                playerScore = newPlayerScore,
                aiScore = newAiScore,
                hitCount = currentHitCount,
                speedMultiplier = newSpeedMultiplier,
                screenState = finalScreenState,
                winner = winner,
                particles = updatedParticles
            )
        }
    }

    private fun getInitialBallVelocity(): Pair<Float, Float> {
        val vxSign = if (Random.nextBoolean()) 1f else -1f
        val vySign = if (Random.nextBoolean()) 1f else -1f
        
        // Random vx between 3.5f and 5.5f
        val vx = vxSign * (3.5f + Random.nextFloat() * 2.0f)
        // vy starts at 7.5f
        val vy = vySign * 7.5f
        return Pair(vx, vy)
    }

    private fun createSparkParticles(x: Float, y: Float, color: Color): List<Particle> {
        val list = mutableListOf<Particle>()
        for (i in 0 until 14) {
            val angle = Random.nextFloat() * 2f * Math.PI.toFloat()
            val speed = 2f + Random.nextFloat() * 5f
            val vx = cos(angle) * speed
            val vy = sin(angle) * speed
            val size = 4f + Random.nextFloat() * 6f
            val decay = 0.02f + Random.nextFloat() * 0.03f
            list.add(Particle(x, y, vx, vy, color, size, 1.0f, decay))
        }
        return list
    }
}
