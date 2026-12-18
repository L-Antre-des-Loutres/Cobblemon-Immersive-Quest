package immersivequests.screen

import net.minecraft.client.gui.GuiGraphics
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

/** The panel of a settings category. The same panel as the team page's, under the name settings code uses. */
typealias SettingsPanel = CategoryPanel
