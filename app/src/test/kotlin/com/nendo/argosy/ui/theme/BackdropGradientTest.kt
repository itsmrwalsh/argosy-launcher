package com.nendo.argosy.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.nendo.argosy.data.preferences.BackdropPreset
import com.nendo.argosy.ui.theme.backdrop.BackdropConfig
import com.nendo.argosy.ui.theme.backdrop.backdropGradientColors
import com.nendo.argosy.ui.theme.backdrop.drawsLattice
import com.nendo.argosy.ui.theme.backdrop.hidesGameArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackdropGradientTest {

    private val gradients = listOf(
        BackdropPreset.ACCENT, BackdropPreset.MIDNIGHT, BackdropPreset.OCEAN, BackdropPreset.EMERALD,
        BackdropPreset.VIOLET, BackdropPreset.CRIMSON, BackdropPreset.SUNSET, BackdropPreset.GRAPHITE
    )

    private fun colors(preset: BackdropPreset, isDark: Boolean, strength: Int = 100, hue: Float = 350f) =
        backdropGradientColors(preset, hue, if (isDark) Color.Black else Color.White, isDark, strength)

    @Test
    fun onlyGradientPresetsHaveColors() {
        BackdropPreset.entries.forEach { preset ->
            assertEquals(preset.name, preset in gradients, colors(preset, isDark = true) != null)
        }
        assertNull(colors(BackdropPreset.PLAIN, isDark = true))
    }

    @Test
    fun everyGradientLeavesTextReadable() {
        gradients.forEach { preset ->
            colors(preset, isDark = true)!!.forEach {
                assertTrue(preset.name, contrast(Color.White, it) >= READABLE_CONTRAST)
            }
            colors(preset, isDark = false)!!.forEach {
                assertTrue(preset.name, contrast(Color.Black, it) >= READABLE_CONTRAST)
            }
        }
    }

    @Test
    fun strengthMixesTheGradientIntoTheCanvas() {
        val faint = colors(BackdropPreset.OCEAN, isDark = true, strength = 10)!!.first()
        val full = colors(BackdropPreset.OCEAN, isDark = true, strength = 100)!!.first()
        assertTrue(full.luminance() > faint.luminance())
        assertTrue(faint.luminance() > 0f)
    }

    @Test
    fun accentGradientFollowsTheAccent() {
        assertNotEquals(
            colors(BackdropPreset.ACCENT, isDark = true, hue = 10f),
            colors(BackdropPreset.ACCENT, isDark = true, hue = 200f)
        )
    }

    @Test
    fun plainAndGradientsHaveNoLattice() {
        (gradients + BackdropPreset.PLAIN).forEach { assertFalse(it.name, it.drawsLattice) }
    }

    @Test
    fun gameArtIsHiddenOnlyBehindADrawnBackdrop() {
        assertTrue(BackdropConfig(enabled = true, replacesGameArt = true).hidesGameArt)
        assertFalse(BackdropConfig(enabled = false, replacesGameArt = true).hidesGameArt)
        assertFalse(BackdropConfig(enabled = true, replacesGameArt = false).hidesGameArt)
    }

    private fun contrast(a: Color, b: Color): Float {
        val high = maxOf(a.luminance(), b.luminance())
        val low = minOf(a.luminance(), b.luminance())
        return (high + 0.05f) / (low + 0.05f)
    }

    private companion object {
        const val READABLE_CONTRAST = 7f
    }
}
