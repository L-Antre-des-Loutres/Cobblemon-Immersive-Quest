package immersivequests.screen

import immersivequests.TestMinecraft
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.network.chat.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class CategoryFrameTest {
    private class FakeTablet : Tablet {
        val widgets = mutableListOf<AbstractWidget>()
        var rebuilt = 0
        override val left = 0
        override val top = 0
        override fun <T : AbstractWidget> add(widget: T): T = widget.also { widgets += it }
        override fun rebuild() {
            rebuilt++
        }
    }

    private val tablet = FakeTablet()
    private val frame = CategoryFrame(RowColumn(91, 80, "chapter", "folder"), Column(175, 278))

    @Test
    fun `the list scrolls one row per notch`() {
        assertTrue(frame.scrolled(tablet, 100.0, 1, 20) { null })
        assertEquals(14, frame.listScroll)
        assertEquals(0, frame.panel(tablet).scroll)
    }

    @Test
    fun `the panel scrolls the selected category`() {
        assertTrue(frame.scrolled(tablet, 300.0, 1, 1) { 300 })
        assertEquals(18, frame.panel(tablet).scroll)
        assertEquals(0, frame.listScroll)
    }

    @Test
    fun `an empty panel does not scroll`() {
        assertFalse(frame.scrolled(tablet, 300.0, 1, 0) { null })
    }

    @Test
    fun `nothing scrolls between the columns`() {
        assertFalse(frame.scrolled(tablet, 173.0, 1, 20) { 300 })
    }

    @Test
    fun `the panel is inside the margins of its column`() {
        val panel = frame.panel(tablet)
        assertEquals(180, panel.x)
        assertEquals(42, panel.y)
        assertEquals(268, panel.width)
        assertEquals(159, panel.height)
    }

    @Test
    fun `choosing a category starts its panel at the top`() {
        frame.scrolled(tablet, 300.0, 1, 2) { 300 }
        frame.addRows(tablet, listOf(Component.literal("Sound"), Component.literal("Display")))

        (tablet.widgets[1] as QuestRow).onPress()

        assertEquals(1, frame.selected)
        assertEquals(0, frame.panel(tablet).scroll)
        assertEquals(1, tablet.rebuilt)
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun start() = TestMinecraft.start()
    }
}
