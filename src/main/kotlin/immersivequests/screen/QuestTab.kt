package immersivequests.screen

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.sounds.SoundManager
import net.minecraft.network.chat.Component

/** The name of a tab. Its background is part of the images of the screen. */
class QuestTab(
    x: Int,
    y: Int,
    title: Component,
    private val selected: Boolean,
    private val select: () -> Unit,
) : AbstractButton(x, y, WIDTH, HEIGHT, title) {
    init {
        active = !selected
    }

    override fun onPress() = select()

    override fun renderWidget(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        val color = if (selected || isHoveredOrFocused) QuestInterfaceScreen.TEXT else QuestInterfaceScreen.FADED_TEXT
        // Centred, or scrolling sideways when a translation is too long
        renderScrollingString(graphics, Minecraft.getInstance().font, message, x + MARGIN, y, x + width - MARGIN, y + height, color)
    }

    override fun playDownSound(sounds: SoundManager) = sounds.play(QuestInterfaceScreen.pokedexSound("click_short"))

    override fun updateWidgetNarration(narration: NarrationElementOutput) = defaultButtonNarrationText(narration)

    companion object {
        /** Adds one tab per title, side by side above the left list. Clicking one calls [select] with its index, then rebuilds the tablet. */
        fun addTabs(tablet: Tablet, titles: List<Component>, selected: Int, select: (Int) -> Unit) {
            val x = tablet.left + QuestInterfaceScreen.LEFT_LIST.x
            titles.forEachIndexed { index, title ->
                tablet.add(QuestTab(x + index * WIDTH, tablet.top + QuestInterfaceScreen.TABS_Y, title, index == selected) {
                    select(index)
                    tablet.rebuild()
                })
            }
        }

        const val WIDTH = 40
        private const val HEIGHT = 15
        private const val MARGIN = 2
    }
}
