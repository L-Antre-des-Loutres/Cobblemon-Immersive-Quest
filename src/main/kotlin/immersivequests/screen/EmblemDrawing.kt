package immersivequests.screen

import immersivequests.model.Emblem
import immersivequests.model.Emblem.Companion.SIZE
import immersivequests.model.Emblem.Companion.TRANSPARENT
import kotlin.math.abs

/** An emblem being drawn, before it is sent to the server. Colours are ARGB: opaque, or [TRANSPARENT] to erase. */
class EmblemDrawing {
    private var pixels = IntArray(Emblem.PIXELS)

    /** The drawing before each change, the oldest first. */
    private val before = ArrayDeque<IntArray>()

    fun pixel(x: Int, y: Int): Int = pixels[y * SIZE + x]

    /** Starts again from this emblem, or from nothing. Cannot be undone. */
    fun load(emblem: Emblem?) {
        pixels = emblem?.pixels?.toIntArray() ?: IntArray(Emblem.PIXELS)
        before.clear()
    }

    /** What the drawing gives the team: null when nothing is drawn. */
    fun emblem(): Emblem? = Emblem(pixels.toList()).takeUnless { it.isEmpty }

    val isEmpty: Boolean get() = pixels.all { it == TRANSPARENT }

    /** Whether this is what the drawing shows, null being an empty one. */
    fun matches(emblem: Emblem?): Boolean = pixels.indices.all { pixels[it] == (emblem?.pixels?.get(it) ?: TRANSPARENT) }

    /** To call before each change, such as a whole stroke: [undo] comes back here. */
    fun remember() {
        before += pixels.copyOf()
        if (before.size > MAX_UNDO) before.removeFirst()
    }

    /** Takes back the last change that really changed something. */
    fun undo() {
        while (true) {
            val last = before.removeLastOrNull() ?: return
            if (last.contentEquals(pixels)) continue
            pixels = last
            return
        }
    }

    /**
     * From a pixel to another, both included, so a fast mouse leaves no holes. What is outside the emblem is left out.
     * [size] is how wide the line is, see [brush]. [mirror] also draws the other side.
     */
    fun line(fromX: Int, fromY: Int, toX: Int, toY: Int, color: Int, mirror: Boolean, size: Int = 1) {
        val steps = maxOf(abs(toX - fromX), abs(toY - fromY))
        for (step in 0..steps) {
            val x = if (steps == 0) fromX else fromX + Math.round((toX - fromX) * step / steps.toFloat())
            val y = if (steps == 0) fromY else fromY + Math.round((toY - fromY) * step / steps.toFloat())
            for (brushY in brush(y, size)) for (brushX in brush(x, size)) {
                set(brushX, brushY, color)
                if (mirror) set(SIZE - 1 - brushX, brushY, color)
            }
        }
    }

    private fun set(x: Int, y: Int, color: Int) {
        if (isInside(x, y)) pixels[y * SIZE + x] = color
    }

    /** Colours the pixel and all those of the same colour that touch it, by their sides. */
    fun fill(x: Int, y: Int, color: Int, mirror: Boolean) {
        fill(x, y, color)
        if (mirror) fill(SIZE - 1 - x, y, color)
    }

    private fun fill(startX: Int, startY: Int, color: Int) {
        val replaced = pixel(startX, startY)
        if (replaced == color) return
        val left = ArrayDeque(listOf(startX to startY))
        while (left.isNotEmpty()) {
            val (x, y) = left.removeLast()
            if (!isInside(x, y) || pixel(x, y) != replaced) continue
            set(x, y, color)
            left += listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1)
        }
    }

    fun clear() = pixels.fill(TRANSPARENT)

    companion object {
        private const val MAX_UNDO = 50

        /** The columns or rows a square brush of this [size] covers. An even one goes one pixel further right and down. */
        fun brush(at: Int, size: Int): IntRange = (at - (size - 1) / 2).let { it until it + size }

        fun isInside(x: Int, y: Int) = x in 0 until SIZE && y in 0 until SIZE
    }
}
