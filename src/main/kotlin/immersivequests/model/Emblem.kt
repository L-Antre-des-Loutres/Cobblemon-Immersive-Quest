package immersivequests.model

/**
 * A team's 32x32 pixel art, drawn by its leader. [pixels] are ARGB colours, row by row from the top left.
 * Each pixel is either fully opaque or [TRANSPARENT]. A team without one shows its leader's head.
 */
data class Emblem(val pixels: List<Int>) {
    init {
        require(pixels.size == PIXELS) { "An emblem has $PIXELS pixels, not ${pixels.size}" }
    }

    fun pixel(x: Int, y: Int): Int = pixels[y * SIZE + x]

    /** Nothing to see: the team shows its leader's head instead. */
    val isEmpty: Boolean get() = pixels.all { it == TRANSPARENT }

    companion object {
        const val SIZE = 32
        const val PIXELS = SIZE * SIZE
        const val TRANSPARENT = 0

        /** Pixels at least half opaque become fully opaque, the others transparent. Null if there are not [PIXELS] pixels. */
        fun of(pixels: List<Int>): Emblem? =
            if (pixels.size != PIXELS) null
            else Emblem(pixels.map { if (it ushr 24 < 0x80) TRANSPARENT else it or (0xFF shl 24) })
    }
}
