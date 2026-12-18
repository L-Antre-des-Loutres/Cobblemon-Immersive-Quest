package immersivequests.screen

import com.mojang.blaze3d.systems.RenderSystem
import immersivequests.ImmersiveQuests
import immersivequests.screen.QuestInterfaceScreen.Companion.COLUMN_TOP
import immersivequests.screen.QuestInterfaceScreen.Companion.PADDING
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

/** A column of the tablet, from [x] in its images. */
open class Column(val x: Int, val width: Int) {
    fun contains(tabletX: Double) = tabletX >= x && tabletX < x + width
}

/**
 * A column holding a list of rows, such as chapters, quests or setting categories.
 * Its images are in textures/gui/[folder] and their names end with [list].
 */
class RowColumn(x: Int, width: Int, private val list: String, private val folder: String) : Column(x, width) {
    /** Adds the row at [index] of [count], hidden if scrolled out of view. Clicking it calls [select], then rebuilds the tablet. */
    fun row(
        tablet: Tablet,
        index: Int,
        count: Int,
        scroll: Int,
        title: Component,
        selected: Boolean,
        locked: Boolean,
        completed: Boolean = false,
        checkmark: Boolean = false,
        select: () -> Unit,
    ): QuestRow {
        val y = index * Rows.HEIGHT - scroll
        val row = QuestRow(tablet.left + x, tablet.top + COLUMN_TOP + y, width, list, folder, title, selected, completed, checkmark) {
            select()
            tablet.rebuild()
        }
        row.active = !locked
        row.visible = Rows.isVisible(y, count, scroll)
        return tablet.add(row)
    }

    /** Take the place of the first or last row when the list continues there. */
    fun arrows(graphics: GuiGraphics, tablet: Tablet, count: Int, scroll: Int) {
        if (scroll > 0) graphics.arrow(tablet, "up", 0)
        if (Rows.continuesBelow(count, scroll)) graphics.arrow(tablet, "down", Rows.LAST)
    }

    private fun GuiGraphics.arrow(tablet: Tablet, direction: String, y: Int) {
        val texture = ImmersiveQuests.id("textures/gui/$folder/row_scroll_${direction}_$list.png")
        // Skips the sides of the image, which would cover the rounded corners of the panel
        val shownWidth = width - 2 * PADDING
        RenderSystem.enableBlend()
        blit(texture, tablet.left + x + PADDING, tablet.top + COLUMN_TOP + y, PADDING.toFloat(), 0f, shownWidth, Rows.HEIGHT, width, Rows.HEIGHT)
        RenderSystem.disableBlend()
    }
}
