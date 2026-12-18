package immersivequests.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EmblemTest {
    @Test
    fun `each pixel becomes fully opaque or transparent`() {
        val emblem = Emblem.of(List(Emblem.PIXELS) { 0x80112233.toInt() }.toMutableList().apply { this[1] = 0x7F445566 })!!

        assertEquals(0xFF112233.toInt(), emblem.pixel(0, 0))
        assertEquals(Emblem.TRANSPARENT, emblem.pixel(1, 0))
        assertFalse(emblem.isEmpty)
    }

    @Test
    fun `pixels go row by row`() {
        val emblem = Emblem.of(List(Emblem.PIXELS) { (0xFF shl 24) or it })!!

        assertEquals((0xFF shl 24) or (Emblem.SIZE + 2), emblem.pixel(2, 1))
    }

    @Test
    fun `an emblem has 32x32 pixels`() {
        assertNull(Emblem.of(List(Emblem.PIXELS - 1) { -1 }))
        assertTrue(Emblem.of(List(Emblem.PIXELS) { Emblem.TRANSPARENT })!!.isEmpty)
    }
}
