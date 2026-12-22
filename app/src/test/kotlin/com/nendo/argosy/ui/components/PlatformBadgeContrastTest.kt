package com.nendo.argosy.ui.components

import androidx.compose.ui.graphics.Color
import com.nendo.argosy.ui.theme.contrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformBadgeContrastTest {

    private val dark = Color(0xFF050507)

    @Test
    fun `a light accent gets dark text`() {
        assertEquals(dark, readableBadgeText(Color(0xFFE8957F), dark))
    }

    @Test
    fun `a deep accent keeps white text`() {
        assertEquals(Color.White, readableBadgeText(Color(0xFF283593), dark))
    }

    @Test
    fun `every accent reaches WCAG AA`() {
        val steps = (0..255 step 15)
        for (r in steps) for (g in steps) for (b in steps) {
            val fill = Color(red = r / 255f, green = g / 255f, blue = b / 255f)
            val ratio = contrastRatio(readableBadgeText(fill, dark), fill)
            assertTrue("$fill gives $ratio", ratio >= 4.5f)
        }
    }
}
