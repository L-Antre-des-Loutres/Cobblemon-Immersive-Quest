package immersivequests.screen

import immersivequests.TestMinecraft
import immersivequests.model.Emblem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class EmblemDrawingTest {
    private val red = 0xFFFF0000.toInt()
    private val blue = 0xFF0000FF.toInt()
    private val drawing = EmblemDrawing()

    private fun drawn() = (0 until Emblem.SIZE).flatMap { y -> (0 until Emblem.SIZE).map { it to y } }.filter { (x, y) -> drawing.pixel(x, y) != Emblem.TRANSPARENT }

    @Test
    fun `a fast stroke has no holes and stops at the edges`() {
        drawing.line(29, 5, 35, 5, red, mirror = false)
        assertEquals(listOf(29 to 5, 30 to 5, 31 to 5), drawn())

        drawing.clear()
        drawing.line(2, 10, 5, 4, red, mirror = false)
        assertEquals((4..10).toList(), drawn().map { it.second })
    }

    @Test
    fun `a wider pencil draws squares, cut at the edges and mirrored`() {
        assertEquals(listOf(5..5, 5..6, 4..6, 4..7), (1..4).map { EmblemDrawing.brush(5, it) })

        drawing.line(10, 10, 10, 10, red, mirror = false, size = 3)
        assertEquals((9..11).flatMap { y -> (9..11).map { it to y } }, drawn())

        drawing.clear()
        drawing.line(0, 0, 0, 0, red, mirror = true, size = 4)
        assertEquals((0..2).flatMap { y -> listOf(0, 1, 2, 29, 30, 31).map { it to y } }, drawn())

        drawing.line(0, 0, 0, 0, Emblem.TRANSPARENT, mirror = true, size = 4)
        assertTrue(drawing.isEmpty)
    }

    @Test
    fun `symmetry draws and fills both sides`() {
        drawing.line(0, 0, 1, 0, red, mirror = true)
        assertEquals(listOf(0 to 0, 1 to 0, 30 to 0, 31 to 0), drawn())

        drawing.fill(0, 0, blue, mirror = true)
        assertEquals(setOf(blue), drawn().map { (x, y) -> drawing.pixel(x, y) }.toSet())
    }

    @Test
    fun `fill stops at another colour, corners included`() {
        // A diagonal cuts off the corner
        drawing.line(0, 3, 3, 0, red, mirror = false)
        drawing.fill(0, 0, blue, mirror = false)

        assertEquals(6, drawn().count { (x, y) -> drawing.pixel(x, y) == blue })
        assertEquals(4, drawn().count { (x, y) -> drawing.pixel(x, y) == red })
    }

    @Test
    fun `fill can colour everything`() {
        drawing.fill(16, 16, red, mirror = true)

        assertEquals(Emblem.PIXELS, drawn().size)
    }

    @Test
    fun `undo takes back one change at a time and skips those that changed nothing`() {
        drawing.remember()
        drawing.line(0, 0, 0, 0, red, mirror = false)
        drawing.remember()
        drawing.line(5, 5, 5, 5, red, mirror = false)
        drawing.remember()
        drawing.line(5, 5, 5, 5, red, mirror = false)

        drawing.undo()
        assertEquals(listOf(0 to 0), drawn())
        drawing.undo()
        assertTrue(drawing.isEmpty)
        drawing.undo()
        assertTrue(drawing.isEmpty)
    }

    @Test
    fun `the drawing becomes the team's emblem, or none when it is empty`() {
        assertNull(drawing.emblem())
        assertTrue(drawing.matches(null))

        drawing.line(3, 4, 3, 4, red, mirror = false)
        val emblem = drawing.emblem()!!
        assertEquals(red, emblem.pixel(3, 4))
        // The server keeps it as it is
        assertEquals(emblem, Emblem.of(emblem.pixels))
        assertTrue(drawing.matches(emblem))
        assertFalse(drawing.matches(null))

        val other = EmblemDrawing().apply { load(emblem) }
        assertTrue(other.matches(emblem))
        other.undo()
        assertTrue(other.matches(emblem))
    }

    @Test
    fun `the mouse finds its pixel, also outside the canvas`() {
        assertEquals(listOf(-1, 0, 0, 1, 31, 32), listOf(-0.5, 0.0, 3.9, 4.0, 127.9, 128.0).map(EmblemCanvas::pixelAt))
    }

    @Test
    fun `the palette has 40 different colours`() {
        assertEquals(40, EmblemSection.PALETTE.distinct().size)
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun start() = TestMinecraft.start()
    }
}
