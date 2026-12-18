package immersivequests.screen

import net.minecraft.client.gui.components.AbstractWidget

/** What a page needs from the tablet around it. */
interface Tablet {
    /** Where the tablet's images start on the screen: image pixel (x, y) is at (left + x, top + y). */
    val left: Int
    val top: Int

    /** Adds a widget to the page, drawn with the fade-in. */
    fun <T : AbstractWidget> add(widget: T): T

    /** Removes the page's widgets and asks it for new ones. */
    fun rebuild()
}
