package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LightingPreset
import com.example.model.WeatherPreset
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight animated Weather & Atmospheric Particle overlay for the 3D viewport:
 * - Falling rain streaks for RAIN weather
 * - Drifting snow flakes for SNOW weather
 * - Glowing golden fireflies for NIGHT / SUNSET lighting
 * - Soft floating dust motes for DAY / INDOOR lighting
 */
@Composable
fun WeatherParticleOverlay(
    weather: WeatherPreset,
    lighting: LightingPreset,
    timeSec: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        when (weather) {
            WeatherPreset.RAIN -> {
                val count = 42
                for (i in 0 until count) {
                    val seed = i * 37.17f
                    val xNorm = ((seed * 0.137f) % 1f + 1f) % 1f
                    val speed = 1.6f + (i % 5) * 0.25f
                    val yNorm = ((seed * 0.293f + timeSec * speed) % 1f + 1f) % 1f
                    val sx = xNorm * w
                    val sy = yNorm * h
                    drawLine(
                        color = Color(0x88BFDFFF),
                        start = Offset(sx, sy),
                        end = Offset(sx - 8f, sy + 28f),
                        strokeWidth = 2f,
                        cap = StrokeCap.Round
                    )
                }
            }
            WeatherPreset.SNOW -> {
                val count = 36
                for (i in 0 until count) {
                    val seed = i * 19.31f
                    val baseX = ((seed * 0.173f) % 1f + 1f) % 1f
                    val sway = sin(timeSec * (1.2f + (i % 3) * 0.3f) + seed) * 0.03f
                    val speed = 0.20f + (i % 4) * 0.06f
                    val yNorm = ((seed * 0.41f + timeSec * speed) % 1f + 1f) % 1f
                    val r = 2.5f + (i % 3) * 1.6f
                    drawCircle(
                        color = Color(0xCCF8FAFC),
                        radius = r,
                        center = Offset((baseX + sway) * w, yNorm * h)
                    )
                }
            }
            else -> {
                val isNight = lighting == LightingPreset.NIGHT
                val isSunset = lighting == LightingPreset.SUNSET
                val count = if (isNight || isSunset) 22 else 14
                val tint = when {
                    isNight -> Color(0xAAFFE66D)
                    isSunset -> Color(0x66FFD166)
                    else -> Color(0x33FFFFFF)
                }
                for (i in 0 until count) {
                    val seed = i * 29.7f
                    val x = ((((seed * 0.19f) + sin(timeSec * 0.45f + seed) * 0.05f) % 1f) + 1f) % 1f * w
                    val y = ((((seed * 0.31f) + cos(timeSec * 0.38f + seed * 0.7f) * 0.05f) % 1f) + 1f) % 1f * h
                    val pulse = 0.45f + 0.55f * (0.5f + 0.5f * sin(timeSec * 2.4f + seed))
                    drawCircle(
                        color = tint.copy(alpha = tint.alpha * pulse),
                        radius = if (isNight) 3.5f + (i % 2) * 1.5f else 2.2f,
                        center = Offset(x, y)
                    )
                }
            }
        }
    }
}

/**
 * Toggleable 9:16 Reels / YouTube Shorts Safe-Zone guide overlay so burned-in
 * captions never collide with platform action buttons or top/bottom UI chrome.
 */
@Composable
fun ShortsSafeZoneOverlay(modifier: Modifier = Modifier) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val left = size.width * 0.06f
            val right = size.width * 0.84f
            val top = size.height * 0.11f
            val bottom = size.height * 0.78f
            val guideColor = Color(0xAAFFE600)

            drawLine(guideColor, Offset(left, top), Offset(right, top), strokeWidth = 2f, pathEffect = dash)
            drawLine(guideColor, Offset(left, bottom), Offset(right, bottom), strokeWidth = 2f, pathEffect = dash)
            drawLine(guideColor, Offset(left, top), Offset(left, bottom), strokeWidth = 2f, pathEffect = dash)
            drawLine(guideColor, Offset(right, top), Offset(right, bottom), strokeWidth = 2f, pathEffect = dash)
        }
        Text(
            text = "SAFE ZONE",
            color = Color(0xAAFFE600),
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 10.dp, top = 36.dp)
                .border(1.dp, Color(0x66FFE600), RoundedCornerShape(4.dp))
                .padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}
