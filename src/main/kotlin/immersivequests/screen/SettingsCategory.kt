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

    /** Adds the category's widgets, such as buttons or sliders. Called each time the page is rebuilt while it is selected. */
    fun addWidgets(panel: SettingsPanel) {}

    /** Draws what is not a widget, such as labels, every frame while it is selected. */
    fun render(graphics: GuiGraphics, panel: SettingsPanel) {}
}

/** The panel on the right of the settings page, inside its margins, in screen coordinates. */
class SettingsPanel(val x: Int, val y: Int, val width: Int, val height: Int, private val tablet: Tablet) {
    /** Adds a widget to the page, drawn with the fade-in like the rest of the tablet. */
    fun <T : AbstractWidget> add(widget: T): T = tablet.add(widget)
}
