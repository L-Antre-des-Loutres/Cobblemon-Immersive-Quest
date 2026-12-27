package immersivequests.screen

import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

/**
 * A section of the team page, shown as a row in its list, such as My team or Invitations.
 * When selected, it fills the panel on the right: the page draws nothing else there.
 * Separate from settings categories, so team-specific needs can be added here without touching the settings.
 */
interface TeamSection {
    /** Its row in the list. */
    val title: Component

    /** The player opens it, from the list or by coming back to the page: the moment to ask the server for something. */
    fun opened() {}

    /** How tall its content is, so the panel can scroll when it is taller than [CategoryPanel.height]. */
    fun height(panel: CategoryPanel): Int = 0

    /**
     * Adds the section's widgets, placed from [CategoryPanel.top].
     * Called each time the page is rebuilt while it is selected, also after each wheel notch.
     */
    fun addWidgets(panel: CategoryPanel) {}

    /** Draws what is not a widget, from [CategoryPanel.top], every frame while it is selected. Cut at the panel's edges. */
    fun render(graphics: GuiGraphics, panel: CategoryPanel) {}
}
