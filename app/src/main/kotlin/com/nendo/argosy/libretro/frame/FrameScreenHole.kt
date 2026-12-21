package com.nendo.argosy.libretro.frame

/**
 * Finds the screen in an imported frame: the see-through window the artwork was drawn around.
 *
 * Overlay packs made for RetroArch put the TV wherever the art needs it, often off-centre with
 * the console beside it, and ship no coordinates. The window is the one place the artwork is
 * see-through, so it is read from the alpha channel instead.
 */
object FrameScreenHole {

    private const val SEE_THROUGH_BELOW = 128
    private const val MIN_AREA_FRACTION = 0.1f

    /**
     * Grows the see-through run under the centre of the image out to opaque pixels, then measures
     * it again through its own middle so a window that is off-centre is still measured square on.
     *
     * Returns null when the centre is opaque, when the window reaches an edge of the image (a
     * see-through border is not a screen), or when it covers under a tenth of the image.
     */
    fun find(width: Int, height: Int, alphaAt: (x: Int, y: Int) -> Int): FrameRegistry.ScreenRect? {
        if (width < 3 || height < 3) return null
        val seeThrough = { x: Int, y: Int -> alphaAt(x, y) < SEE_THROUGH_BELOW }
        if (!seeThrough(width / 2, height / 2)) return null

        val (roughTop, roughBottom) = run(height, height / 2) { y -> seeThrough(width / 2, y) }
        val middleY = (roughTop + roughBottom) / 2
        val (left, right) = run(width, width / 2) { x -> seeThrough(x, middleY) }
        val middleX = (left + right) / 2
        if (!seeThrough(middleX, height / 2)) return null
        val (top, bottom) = run(height, height / 2) { y -> seeThrough(middleX, y) }

        if (left == 0 || top == 0 || right == width - 1 || bottom == height - 1) return null
        val holeWidth = right - left + 1
        val holeHeight = bottom - top + 1
        if (holeWidth.toFloat() * holeHeight < MIN_AREA_FRACTION * width * height) return null

        return FrameRegistry.ScreenRect(
            left = left.toFloat() / width,
            top = top.toFloat() / height,
            right = (right + 1).toFloat() / width,
            bottom = (bottom + 1).toFloat() / height
        )
    }

    private fun run(length: Int, start: Int, inside: (Int) -> Boolean): Pair<Int, Int> {
        var low = start.coerceIn(0, length - 1)
        while (low > 0 && inside(low - 1)) low--
        var high = start.coerceIn(0, length - 1)
        while (high < length - 1 && inside(high + 1)) high++
        return low to high
    }

    fun encode(rect: FrameRegistry.ScreenRect?): String =
        rect?.let { "${it.left} ${it.top} ${it.right} ${it.bottom}" } ?: NONE

    fun decode(text: String): FrameRegistry.ScreenRect? {
        val parts = text.trim().split(' ').mapNotNull { it.toFloatOrNull() }
        if (parts.size != 4) return null
        return FrameRegistry.ScreenRect(parts[0], parts[1], parts[2], parts[3])
    }

    const val NONE = "none"
}
