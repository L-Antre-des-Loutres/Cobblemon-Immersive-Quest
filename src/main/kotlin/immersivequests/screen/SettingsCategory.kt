package immersivequests.screen

import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.network.chat.Component

/**
 * A group of settings, shown as a row in the list of its tab. Register it in [SettingsCategories].
 * When selected, it fills the panel on the right: the page draws nothing else there.
 */
interface SettingsCategory {
    /** Its row in the list. */
    val title: Component

    /** How tall its content is, so the panel can scroll when it is taller than [SettingsPanel.height]. */
    fun height(panel: SettingsPanel): Int = 0

    /**
     * Adds the category's widgets, such as buttons or sliders, placed from [SettingsPanel.top].
     * Called each time the page is rebuilt while it is selected, also after each wheel notch.
     */
    fun addWidgets(panel: SettingsPanel) {}

    /** Draws what is not a widget, such as labels, from [SettingsPanel.top], every frame while it is selected. Cut at the panel's edges. */
    fun render(graphics: GuiGraphics, panel: SettingsPanel) {}
}

/** The panel on the right of the settings page, inside its margins, in screen coordinates. [scroll] is how far it is scrolled, in pixels. */
class SettingsPanel(val x: Int, val y: Int, val width: Int, val height: Int, val scroll: Int, private val tablet: Tablet) {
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

    fun shows(widgetY: Int, widgetHeight: Int) = widgetY >= y && widgetY + widgetHeight <= y + height

    companion object {
        /** One step per wheel notch, until the end of the content reaches the bottom of the panel. */
        fun scrolled(scroll: Int, direction: Int, contentHeight: Int, height: Int) =
            (scroll + direction * QuestInterfaceScreen.TEXT_STEP).coerceIn(0, maxOf(0, contentHeight - height))
    }
}
