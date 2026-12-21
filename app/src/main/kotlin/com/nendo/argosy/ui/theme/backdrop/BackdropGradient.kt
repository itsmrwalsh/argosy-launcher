package com.nendo.argosy.ui.theme.backdrop

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.nendo.argosy.data.preferences.BackdropPreset
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val Tokens = ComponentDefaults.BackdropGradient
private const val FULL_CIRCLE_DEGREES = 360f
private const val PERCENT = 100f

/**
 * The colors a gradient [preset] runs through from the top left corner to the bottom right, mixed
 * into [base] by [strength] percent. Null for a preset that is not a gradient.
 */
fun backdropGradientColors(
    preset: BackdropPreset,
    accentHue: Float,
    base: Color,
    isDark: Boolean,
    strength: Int
): List<Color>? {
    val hues = gradientHues(preset, accentHue) ?: return null
    val saturation = if (preset == BackdropPreset.GRAPHITE) 0f else Tokens.saturation
    val lightness = if (isDark) Tokens.lightnessDark else Tokens.lightnessLight
    val floor = Tokens.strengthFloorRatio
    val mix = floor + (1f - floor) * (strength / PERCENT).coerceIn(0f, 1f)
    val start = hues.first()
    val sweep = shortestHueSweep(start, hues.last())
    return Tokens.stops.mapIndexed { index, stop ->
        val hue = (start + sweep * stop).mod(FULL_CIRCLE_DEGREES)
        lerp(base, Color.hsl(hue, saturation, lightness[index]), mix)
    }
}

private fun gradientHues(preset: BackdropPreset, accentHue: Float): List<Float>? = when (preset) {
    BackdropPreset.ACCENT -> listOf(accentHue, accentHue + Tokens.accentHueShift)
    BackdropPreset.MIDNIGHT -> Tokens.midnightHues
    BackdropPreset.OCEAN -> Tokens.oceanHues
    BackdropPreset.EMERALD -> Tokens.emeraldHues
    BackdropPreset.VIOLET -> Tokens.violetHues
    BackdropPreset.CRIMSON -> Tokens.crimsonHues
    BackdropPreset.SUNSET -> Tokens.sunsetHues
    BackdropPreset.GRAPHITE -> listOf(0f, 0f)
    else -> null
}

private fun shortestHueSweep(from: Float, to: Float): Float {
    val half = FULL_CIRCLE_DEGREES / 2f
    return (to - from + half).mod(FULL_CIRCLE_DEGREES) - half
}

fun Modifier.backdropGradient(colors: List<Color>): Modifier = drawWithCache {
    val brush = Brush.linearGradient(
        colorStops = Tokens.stops.zip(colors).toTypedArray(),
        start = Offset.Zero,
        end = Offset(size.width, size.height)
    )
    onDrawBehind { drawRect(brush) }
}
