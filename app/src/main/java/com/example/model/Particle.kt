package com.example.model

import androidx.compose.ui.graphics.Color

data class Particle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val color: Color,
    val size: Float,
    val life: Float = 1.0f,
    val decay: Float = 0.05f
) {
    fun update(): Particle {
        return copy(
            x = x + vx,
            y = y + vy,
            life = (life - decay).coerceAtLeast(0f)
        )
    }
}
