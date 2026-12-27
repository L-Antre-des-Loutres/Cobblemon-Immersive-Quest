package immersivequests.screen

import immersivequests.screen.QuestInterfaceScreen.Companion.COLUMN_HEIGHT
import immersivequests.screen.QuestInterfaceScreen.Companion.COLUMN_TOP
import immersivequests.screen.QuestInterfaceScreen.Companion.FADED_TEXT
import immersivequests.screen.QuestInterfaceScreen.Companion.PADDING
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

/**
 * A list of categories on the left and the selected category's panel on the right, as on the settings and team pages.
 * It knows only the categories' titles: what goes in the panel is up to each page.
 */
class CategoryFrame(private val list: RowColumn, private val area: Column) {
    /** The index of the selected category. */
    var selected = 0
        private set

    /** How far the list is scrolled, in pixels. */
    var listScroll = 0
        private set

    private var panelScroll = 0

    fun panel(tablet: Tablet) = CategoryPanel(
        tablet.left + area.x + PADDING,
        tablet.top + COLUMN_TOP + PADDING,
        area.width - 2 * PADDING,
        COLUMN_HEIGHT - 2 * PADDING,
        panelScroll,
        tablet,
        scrollToTop = { panelScroll = 0 },
    )

    /** Adds one row per title. Choosing one starts its panel at the top, then calls [chosen]. */
    fun addRows(tablet: Tablet, titles: List<Component>, chosen: () -> Unit = {}) {
        titles.forEachIndexed { index, title ->
            list.row(tablet, index, titles.size, listScroll, title, index == selected, locked = false) {
                selected = index
                panelScroll = 0
                chosen()
            }
        }
    }

    /** Draws the list's arrows, then [draw] cut at the panel's edges. */
    fun render(graphics: GuiGraphics, tablet: Tablet, count: Int, draw: (CategoryPanel) -> Unit) {
        list.arrows(graphics, tablet, count, listScroll)
        val panel = panel(tablet)
        graphics.enableScissor(panel.x, panel.y, panel.x + panel.width, panel.y + panel.height)
        draw(panel)
        graphics.disableScissor()
    }

    /** Writes [message] faded at the top of the panel, for a page with nothing to show. */
    fun renderEmpty(graphics: GuiGraphics, tablet: Tablet, message: Component) {
        val panel = panel(tablet)
        graphics.drawWordWrap(Minecraft.getInstance().font, message, panel.x, panel.y, panel.width, FADED_TEXT)
    }

    /**
     * The wheel turned at [tabletX]: scrolls the list of [count] categories, or the panel, using the selected category's
     * [contentHeight], or null when there is none. Returns whether something scrolled.
     */
    fun scrolled(tablet: Tablet, tabletX: Double, direction: Int, count: Int, contentHeight: (CategoryPanel) -> Int?): Boolean {
        when {
            list.contains(tabletX) -> listScroll = Rows.scrolled(listScroll, direction, count)
            area.contains(tabletX) -> {
                val panel = panel(tablet)
                val height = contentHeight(panel) ?: return false
                panelScroll = CategoryPanel.scrolled(panelScroll, direction, height, panel.height)
            }
            else -> return false
        }
        return true
    }
}
