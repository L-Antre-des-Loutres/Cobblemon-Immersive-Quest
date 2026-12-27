package immersivequests.screen

import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation

/** One page of the tablet, such as the quests or the settings. The tablet draws its border, title and menu buttons around it. */
interface TabletPage {
    /** Shown in the title bar. */
    val title: Component
    /** Drawn first, behind [image]. */
    val background: ResourceLocation
    /** The image of the page with its current tab, 544x224 like the tablet. */
    val image: ResourceLocation

    /** The player comes to this page with a menu button. */
    fun opened() {}

    /** Adds the page's widgets through the tablet. Called again each time the tablet is rebuilt. */
    fun addWidgets()

    /** Draws what is not a widget, over the widgets, already faded in. */
    fun render(graphics: GuiGraphics)

    /** The wheel turned over the columns, at [tabletX] in the tablet's images. Returns whether something scrolled. */
    fun scrolled(tabletX: Double, direction: Int): Boolean
}
