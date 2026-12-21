package com.nendo.argosy.libretro.frame

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameScreenHoleTest {

    private val tolerance = 0.0001f

    private fun frame(width: Int, height: Int, hole: (Int, Int) -> Boolean): (Int, Int) -> Int =
        { x, y -> if (hole(x, y)) 30 else 255 }

    @Test
    fun `an off-centre window is measured to its own edges`() {
        val alpha = frame(192, 108) { x, y -> x in 29..146 && y in 3..91 }
        val rect = requireNotNull(FrameScreenHole.find(192, 108, alpha))
        assertEquals(29f / 192, rect.left, tolerance)
        assertEquals(3f / 108, rect.top, tolerance)
        assertEquals(147f / 192, rect.right, tolerance)
        assertEquals(92f / 108, rect.bottom, tolerance)
    }

    @Test
    fun `a window whose middle is below the image centre is measured through its own middle`() {
        val alpha = frame(200, 100) { x, y -> x in 40..160 && y in 45..95 || x in 98..102 && y in 30..45 }
        val rect = FrameScreenHole.find(200, 100, alpha)!!
        assertEquals(40f / 200, rect.left, tolerance)
        assertEquals(161f / 200, rect.right, tolerance)
    }

    @Test
    fun `an opaque centre is not a screen`() {
        assertNull(FrameScreenHole.find(100, 100, frame(100, 100) { x, _ -> x < 10 }))
    }

    @Test
    fun `a see-through region that reaches an edge is not a screen`() {
        assertNull(FrameScreenHole.find(100, 100, frame(100, 100) { x, _ -> x in 20..99 }))
    }

    @Test
    fun `a pinhole is not a screen`() {
        assertNull(FrameScreenHole.find(100, 100, frame(100, 100) { x, y -> x in 48..52 && y in 48..52 }))
    }

    @Test
    fun `a measurement survives being written down and read back`() {
        val rect = FrameRegistry.ScreenRect(0.153f, 0.03f, 0.764f, 0.844f)
        assertEquals(rect, FrameScreenHole.decode(FrameScreenHole.encode(rect)))
        assertNull(FrameScreenHole.decode(FrameScreenHole.encode(null)))
    }
}
