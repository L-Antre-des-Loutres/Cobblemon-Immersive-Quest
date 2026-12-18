package immersivequests.screen

import net.minecraft.client.gui.components.AbstractWidget
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CategoryPanelTest {
    private object NoTablet : Tablet {
        override val left = 0
        override val top = 0
        override fun <T : AbstractWidget> add(widget: T) = widget
        override fun rebuild() {}
    }

    private fun panel(scroll: Int = 0) = CategoryPanel(180, 42, 268, 159, scroll, NoTablet)

    @Test
    fun `one notch scrolls one step`() {
        assertEquals(18, CategoryPanel.scrolled(0, 1, 300, 159))
        assertEquals(0, CategoryPanel.scrolled(18, -1, 300, 159))
        assertEquals(0, CategoryPanel.scrolled(0, -1, 300, 159))
    }

    @Test
    fun `the end of the content stops at the bottom of the panel`() {
        assertEquals(141, CategoryPanel.scrolled(126, 1, 300, 159))
    }

    @Test
    fun `content that fits does not scroll`() {
        assertEquals(0, CategoryPanel.scrolled(0, 1, 100, 159))
        assertEquals(0, CategoryPanel.scrolled(0, 1, 0, 159))
    }

    @Test
    fun `content starts higher as the panel scrolls`() {
        assertEquals(42, panel().top)
        assertEquals(6, panel(36).top)
    }

    @Test
    fun `only widgets wholly inside the panel are shown`() {
        val panel = panel()
        assertTrue(panel.shows(42, 20))
        assertTrue(panel.shows(181, 20))
        assertFalse(panel.shows(41, 20))
        assertFalse(panel.shows(182, 20))
    }
}
