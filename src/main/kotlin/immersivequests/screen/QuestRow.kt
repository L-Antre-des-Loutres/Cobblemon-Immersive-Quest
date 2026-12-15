package immersivequests.screen

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.sounds.SoundManager
import net.minecraft.network.chat.Component

class QuestRow(
    x: Int,
    y: Int,
    width: Int,
    title: Component,
    private val selected: Boolean,
    private val select: () -> Unit,
) : AbstractButton(x, y, width, HEIGHT, title) {
    override fun onPress() = select()

    override fun renderWidget(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        if (selected) graphics.fill(x, y, x + width, y + height, SELECTED)
        else if (isHoveredOrFocused) graphics.fill(x, y, x + width, y + height, HOVERED)

        // Long titles scroll sideways; short ones stay on the left
        val font = Minecraft.getInstance().font
        val start = x + MARGIN
        renderScrollingString(graphics, font, message, start + font.width(message) / 2, start, y, x + width - MARGIN, y + height, TEXT)
    }

    override fun playDownSound(sounds: SoundManager) = sounds.play(QuestInterfaceScreen.pokedexSound("click_short"))

    override fun updateWidgetNarration(narration: NarrationElementOutput) = defaultButtonNarrationText(narration)

    companion object {
        const val HEIGHT = 14
        private const val MARGIN = 5

        private const val SELECTED = 0xFF56BFD0.toInt()
        private const val HOVERED = 0x5056BFD0
        private const val TEXT = 0xFFFFFFFF.toInt()
    }
}
