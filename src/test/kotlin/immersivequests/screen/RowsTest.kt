package immersivequests.screen

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RowsTest {
    @Test
    fun `scrollTo puts the line near the middle`() {
        assertEquals(56, Rows.scrollTo(10, 20))
    }

    @Test
    fun `scrollTo stays at the top for early lines`() {
        assertEquals(0, Rows.scrollTo(2, 20))
    }

    @Test
    fun `scrollTo leaves no space below the last line`() {
        assertEquals(112, Rows.scrollTo(19, 20))
    }

    @Test
    fun `one notch scrolls one row`() {
        assertEquals(14, Rows.scrolled(0, 1, 20))
        assertEquals(0, Rows.scrolled(14, -1, 20))
        assertEquals(0, Rows.scrolled(0, -1, 20))
    }

    @Test
    fun `the last line can reach the top`() {
        assertEquals(252, Rows.scrolled(252, 1, 20))
    }

    @Test
    fun `short lists do not scroll`() {
        assertEquals(0, Rows.scrolled(0, 1, 1))
        assertEquals(0, Rows.scrolled(0, 1, 0))
    }

    @Test
    fun `a list continues below only past the last row`() {
        assertFalse(Rows.continuesBelow(12, 0))
        assertTrue(Rows.continuesBelow(13, 0))
        assertFalse(Rows.continuesBelow(13, 14))
    }

    @Test
    fun `rows behind an arrow are hidden`() {
        assertFalse(Rows.isVisible(0, 20, 14))
        assertTrue(Rows.isVisible(14, 20, 14))
        assertFalse(Rows.isVisible(154, 20, 0))
        assertTrue(Rows.isVisible(140, 20, 0))
        assertTrue(Rows.isVisible(154, 12, 0))
    }
}
