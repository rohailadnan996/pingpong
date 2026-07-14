package com.example.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.*
import com.example.viewmodel.GameViewModel
import kotlinx.coroutines.delay
import kotlin.math.min

@Composable
fun PongGameApp(
    viewModel: GameViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.gameState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current

    // Trigger lightweight vibration on paddle/wall collisions
    LaunchedEffect(state.hitCount) {
        if (state.hitCount > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    // Trigger medium vibration on scoring events
    LaunchedEffect(state.playerScore, state.aiScore) {
        if (state.playerScore > 0 || state.aiScore > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    // Main Game Ticker Loop
    LaunchedEffect(state.screenState) {
        if (state.screenState == GameScreenState.PLAYING) {
            while (true) {
                viewModel.gameTick()
                delay(16) // ~60fps logic
            }
        } else {
            // Even when not playing, run physics tick slowly to let existing particles fade out
            while (state.particles.isNotEmpty()) {
                viewModel.gameTick()
                delay(16)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF07090E))
    ) {
        // 1. Immersive Game Canvas
        PongCanvas(
            state = state,
            viewModel = viewModel,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Immersive HUD / Overlay Elements
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Corner Pause/Menu Button (only visible when playing)
            if (state.screenState == GameScreenState.PLAYING) {
                IconButton(
                    onClick = { viewModel.pauseGame() },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .background(Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                ) {
                    Icon(
                        imageVector = Icons.Default.Pause,
                        contentDescription = "Pause Game",
                        tint = Color.White
                    )
                }

                // Small HUD showing current speed multiplier
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp)
                        .background(Color(0x2210E2FA), RoundedCornerShape(8.dp))
                        .border(1.dp, Color(0x6610E2FA), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF10E2FA))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "SPEED: ${String.format("%.1fx", state.speedMultiplier)}",
                        color = Color(0xFF10E2FA),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            // Start Menu Overlay
            if (state.screenState == GameScreenState.START) {
                StartMenuOverlay(
                    selectedDifficulty = state.difficulty,
                    onDifficultySelect = { viewModel.setDifficulty(it) },
                    onStartClick = { viewModel.startGame() }
                )
            }

            // Pause Overlay
            if (state.screenState == GameScreenState.PAUSED) {
                PauseOverlay(
                    onResume = { viewModel.pauseGame() },
                    onQuit = { viewModel.resetToStart() }
                )
            }

            // Game Over Overlay
            if (state.screenState == GameScreenState.GAME_OVER) {
                GameOverOverlay(
                    winner = state.winner ?: "Unknown",
                    playerScore = state.playerScore,
                    aiScore = state.aiScore,
                    onRestart = { viewModel.startGame() },
                    onQuit = { viewModel.resetToStart() }
                )
            }
        }
    }
}

@Composable
fun PongCanvas(
    state: GameState,
    viewModel: GameViewModel,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(state.screenState) {
                // If we are playing, track slide/drag anywhere on screen for immediate paddle tracking
                if (state.screenState == GameScreenState.PLAYING) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val scale = viewModel.logicalWidth / size.width.toFloat()
                            viewModel.setPlayerPaddleX(offset.x * scale)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val scale = viewModel.logicalWidth / size.width.toFloat()
                            viewModel.movePlayerPaddleBy(dragAmount.x * scale)
                        }
                    )
                }
            }
    ) {
        val scaleX = size.width / viewModel.logicalWidth
        val scaleY = size.height / viewModel.logicalHeight

        // 1. Draw Space Cyberpunk Background Gradient
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF121829), Color(0xFF07090E)),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = size.width.coerceAtLeast(size.height) * 0.9f
            )
        )

        // 2. Draw Stadium Style Scores (Giant Background Texts)
        // AI Score (Top)
        val aiScoreText = state.aiScore.toString()
        val aiScoreLayout = textMeasurer.measure(
            text = aiScoreText,
            style = TextStyle(
                fontSize = 130.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFFFA10A5).copy(alpha = 0.07f)
            )
        )
        drawText(
            textLayoutResult = aiScoreLayout,
            topLeft = Offset(
                x = (size.width - aiScoreLayout.size.width) / 2f,
                y = 380f * scaleY - aiScoreLayout.size.height / 2f
            )
        )

        // Player Score (Bottom)
        val playerScoreText = state.playerScore.toString()
        val playerScoreLayout = textMeasurer.measure(
            text = playerScoreText,
            style = TextStyle(
                fontSize = 130.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF10FA72).copy(alpha = 0.07f)
            )
        )
        drawText(
            textLayoutResult = playerScoreLayout,
            topLeft = Offset(
                x = (size.width - playerScoreLayout.size.width) / 2f,
                y = 1220f * scaleY - playerScoreLayout.size.height / 2f
            )
        )

        // 3. Draw Dashed Court Divider
        val centerY = viewModel.logicalHeight / 2f * scaleY
        val dashWidth = 24f * scaleX
        val dashGap = 16f * scaleX
        val dashHeight = 4f * scaleY
        
        var currentX = 10f * scaleX
        while (currentX < size.width) {
            drawRoundRect(
                color = Color(0xFF10E2FA).copy(alpha = 0.25f),
                topLeft = Offset(currentX, centerY - dashHeight / 2f),
                size = Size(dashWidth, dashHeight),
                cornerRadius = CornerRadius(2f, 2f)
            )
            currentX += dashWidth + dashGap
        }

        // 4. Draw AI Paddle (Top, Neon Pink)
        val aiPaddleWidth = state.difficulty.paddleWidth * scaleX
        val aiPaddleHeight = viewModel.paddleHeight * scaleY
        val aiPaddleLeft = state.aiPaddleX * scaleX - aiPaddleWidth / 2f
        val aiPaddleTop = viewModel.aiPaddleY * scaleY - aiPaddleHeight / 2f

        // Paddle glow layer
        drawRoundRect(
            color = Color(0xFFFA10A5).copy(alpha = 0.35f),
            topLeft = Offset(aiPaddleLeft - 6f, aiPaddleTop - 4f),
            size = Size(aiPaddleWidth + 12f, aiPaddleHeight + 8f),
            cornerRadius = CornerRadius(aiPaddleHeight, aiPaddleHeight)
        )
        // Core paddle
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFF69D4), Color(0xFFFA10A5)),
                start = Offset(aiPaddleLeft, aiPaddleTop),
                end = Offset(aiPaddleLeft + aiPaddleWidth, aiPaddleTop + aiPaddleHeight)
            ),
            topLeft = Offset(aiPaddleLeft, aiPaddleTop),
            size = Size(aiPaddleWidth, aiPaddleHeight),
            cornerRadius = CornerRadius(aiPaddleHeight, aiPaddleHeight)
        )

        // 5. Draw Player Paddle (Bottom, Neon Green)
        val playerPaddleWidth = state.difficulty.paddleWidth * scaleX
        val playerPaddleHeight = viewModel.paddleHeight * scaleY
        val playerPaddleLeft = state.playerPaddleX * scaleX - playerPaddleWidth / 2f
        val playerPaddleTop = viewModel.playerPaddleY * scaleY - playerPaddleHeight / 2f

        // Paddle glow layer
        drawRoundRect(
            color = Color(0xFF10FA72).copy(alpha = 0.35f),
            topLeft = Offset(playerPaddleLeft - 6f, playerPaddleTop - 4f),
            size = Size(playerPaddleWidth + 12f, playerPaddleHeight + 8f),
            cornerRadius = CornerRadius(playerPaddleHeight, playerPaddleHeight)
        )
        // Core paddle
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF88FFB9), Color(0xFF10FA72)),
                start = Offset(playerPaddleLeft, playerPaddleTop),
                end = Offset(playerPaddleLeft + playerPaddleWidth, playerPaddleTop + playerPaddleHeight)
            ),
            topLeft = Offset(playerPaddleLeft, playerPaddleTop),
            size = Size(playerPaddleWidth, playerPaddleHeight),
            cornerRadius = CornerRadius(playerPaddleHeight, playerPaddleHeight)
        )

        // 6. Draw Ball (Luminous Neon Gold / Yellow with Glow)
        if (state.screenState == GameScreenState.PLAYING) {
            val ballRadiusPx = viewModel.ballRadius * scaleX
            val ballCenterX = state.ballX * scaleX
            val ballCenterY = state.ballY * scaleY

            // Outer Glow
            drawCircle(
                color = Color(0xFFF7FA10).copy(alpha = 0.3f),
                radius = ballRadiusPx + 12f,
                center = Offset(ballCenterX, ballCenterY)
            )
            // Core Ball
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFFF7FA10)),
                    center = Offset(ballCenterX - ballRadiusPx * 0.2f, ballCenterY - ballRadiusPx * 0.2f),
                    radius = ballRadiusPx
                ),
                radius = ballRadiusPx,
                center = Offset(ballCenterX, ballCenterY)
            )
        }

        // 7. Draw Visual Particles (Spark Sparks)
        state.particles.forEach { particle ->
            val sizePx = particle.size * scaleX
            drawCircle(
                color = particle.color.copy(alpha = particle.life),
                radius = sizePx / 2f,
                center = Offset(particle.x * scaleX, particle.y * scaleY)
            )
        }
    }
}

@Composable
fun StartMenuOverlay(
    selectedDifficulty: GameDifficulty,
    onDifficultySelect: (GameDifficulty) -> Unit,
    onStartClick: () -> Unit
) {
    // Pulse animation for start button
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scalePulse by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEC07090E)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .padding(32.dp)
                .fillMaxWidth()
        ) {
            // Retro Title Card
            Text(
                text = "PONG",
                color = Color(0xFF10E2FA),
                fontSize = 58.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center
            )
            Text(
                text = "ARCADE",
                color = Color(0xFFFA10A5),
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 40.dp)
            )

            // Instructions Box
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF121724), RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFF222C42), RoundedCornerShape(16.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "HOW TO PLAY",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(text = "🕹️", fontSize = 16.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Slide finger at bottom to slide paddle",
                        color = Color.LightGray,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(text = "⚡", fontSize = 16.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Speed climbs slightly every 5 paddle hits",
                        color = Color.LightGray,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(text = "🏆", fontSize = 16.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "First player to 10 points wins!",
                        color = Color.LightGray,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(36.dp))

            // Difficulty Setting Title
            Text(
                text = "SELECT DIFFICULTY",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            // Custom Styled Difficulty Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 44.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                GameDifficulty.entries.forEach { diff ->
                    val isSelected = selectedDifficulty == diff
                    val chipColor = when (diff) {
                        GameDifficulty.EASY -> Color(0xFF10FA72)
                        GameDifficulty.MEDIUM -> Color(0xFF10E2FA)
                        GameDifficulty.HARD -> Color(0xFFFA10A5)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) chipColor else Color(0xFF121724))
                            .border(1.dp, if (isSelected) chipColor else Color(0xFF222C42), RoundedCornerShape(12.dp))
                            .clickable { onDifficultySelect(diff) }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = diff.displayName.uppercase(),
                            color = if (isSelected) Color.Black else Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Start Game Pulsing FAB
            Button(
                onClick = onStartClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF10E2FA)
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 16.dp)
                    .animateContentSize()
                    .scale(scalePulse),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.Black
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "START MATCH",
                        color = Color.Black,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
fun PauseOverlay(
    onResume: () -> Unit,
    onQuit: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD407090E)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(32.dp)
                .background(Color(0xFF121724), RoundedCornerShape(24.dp))
                .border(2.dp, Color(0xFF10E2FA).copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                .padding(32.dp)
                .fillMaxWidth(0.85f)
        ) {
            Icon(
                imageVector = Icons.Default.Pause,
                contentDescription = null,
                tint = Color(0xFF10E2FA),
                modifier = Modifier.size(64.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "MATCH PAUSED",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = onResume,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF10E2FA)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "RESUME GAME",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onQuit,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "QUIT MATCH",
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
fun GameOverOverlay(
    winner: String,
    playerScore: Int,
    aiScore: Int,
    onRestart: () -> Unit,
    onQuit: () -> Unit
) {
    val isPlayerWinner = winner == "Player"
    val bannerColor = if (isPlayerWinner) Color(0xFF10FA72) else Color(0xFFFA10A5)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEC07090E)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(32.dp)
                .background(Color(0xFF121724), RoundedCornerShape(24.dp))
                .border(2.dp, bannerColor.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                .padding(32.dp)
                .fillMaxWidth(0.85f)
        ) {
            // Big Retro Trophy Emoji
            Text(
                text = if (isPlayerWinner) "🏆" else "👾",
                fontSize = 64.sp,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            Text(
                text = if (isPlayerWinner) "VICTORY!" else "DEFEAT",
                color = bannerColor,
                fontSize = 32.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center
            )

            Text(
                text = if (isPlayerWinner) "You conquered the AI!" else "The AI outperformed you.",
                color = Color.LightGray,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp, bottom = 28.dp)
            )

            // Score Summary Panel
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF07090E), RoundedCornerShape(16.dp))
                    .padding(vertical = 16.dp, horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "YOU",
                        color = Color.LightGray,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = playerScore.toString(),
                        color = Color(0xFF10FA72),
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Text(
                    text = ":",
                    color = Color.White.copy(alpha = 0.3f),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "AI",
                        color = Color.LightGray,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = aiScore.toString(),
                        color = Color(0xFFFA10A5),
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = onRestart,
                colors = ButtonDefaults.buttonColors(
                    containerColor = bannerColor
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = Color.Black
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "PLAY AGAIN",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onQuit,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "BACK TO MENU",
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
