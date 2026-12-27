package immersivequests.screen

import net.minecraft.client.gui.components.AbstractWidget

/**
 * The panel on the right of a page with categories, such as the settings or the team, inside its margins, in screen coordinates.
 * [scroll] is how far it is scrolled, in pixels.
 */
class CategoryPanel(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val scroll: Int,
    private val tablet: Tablet,
    private val scrollToTop: () -> Unit = {},
) {
    /** Where the content starts: above [y] once the panel is scrolled. */
    val top get() = y - scroll

    /**
     * Adds a widget to the page, drawn with the fade-in like the rest of the tablet.
     * A widget not wholly inside the panel is hidden, so it can be neither seen nor clicked over the rest of the tablet.
     */
    fun <T : AbstractWidget> add(widget: T): T {
        if (!shows(widget.y, widget.height)) widget.visible = false
        return tablet.add(widget)
    }

    /** Adds a widget that stays when it is only partly inside the panel. It must cut itself at the panel's edges. */
    fun <T : AbstractWidget> addCut(widget: T): T {
        if (widget.y >= y + height || widget.y + widget.height <= y) widget.visible = false
        return tablet.add(widget)
    }

    /** Fills the panel again, from its top: for a section that now shows something else. */
    fun restart() {
        scrollToTop()
        tablet.rebuild()
    }

    fun shows(widgetY: Int, widgetHeight: Int) = widgetY >= y && widgetY + widgetHeight <= y + height

    companion object {
        /** One step per wheel notch, until the end of the content reaches the bottom of the panel. */
        fun scrolled(scroll: Int, direction: Int, contentHeight: Int, height: Int) =
            (scroll + direction * QuestInterfaceScreen.TEXT_STEP).coerceIn(0, maxOf(0, contentHeight - height))
    }
}
