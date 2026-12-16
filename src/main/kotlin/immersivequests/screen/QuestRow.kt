package immersivequests.screen

import com.mojang.blaze3d.systems.RenderSystem
import immersivequests.ImmersiveQuests
import immersivequests.screen.QuestInterfaceScreen.Companion.drawIcon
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
    private val list: String,
    title: Component,
    private val selected: Boolean,
    private val completed: Boolean,
    private val select: () -> Unit,
) : AbstractButton(x, y, width, HEIGHT, title) {
    override fun onPress() = select()

    override fun renderWidget(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        if (selected) graphics.highlight("selected")
        else if (active && isHoveredOrFocused) graphics.highlight("hovered")

        // Long titles scroll sideways; short ones stay on the left
        val font = Minecraft.getInstance().font
        val start = x + MARGIN
        val iconStart = x + width - MARGIN - QuestInterfaceScreen.ICON_WIDTH
        val end = if (completed) iconStart - ICON_GAP else x + width - MARGIN
        val color = when {
            !active -> LOCKED_TEXT
            completed -> COMPLETED_TEXT
            else -> TEXT
        }
        renderScrollingString(graphics, font, message, start + font.width(message) / 2, start, y, end, y + height, color)

        if (completed) graphics.drawIcon(QuestInterfaceScreen.CHECKMARK, iconStart, y)
    }

    private fun GuiGraphics.highlight(state: String) {
        val texture = ImmersiveQuests.id("textures/gui/tablet_quest_menu/row_${state}_$list.png")
        // Needed for the fade-in
        RenderSystem.enableBlend()
        // The images are 1 pixel wider than the row on each side
        blit(texture, x - 1, y, 0f, 0f, width + 2, height, width + 2, height)
        RenderSystem.disableBlend()
    }

    override fun playDownSound(sounds: SoundManager) = sounds.play(QuestInterfaceScreen.pokedexSound("click_short"))

    override fun updateWidgetNarration(narration: NarrationElementOutput) = defaultButtonNarrationText(narration)

    companion object {
        const val HEIGHT = 14
        private const val MARGIN = 5
        private const val ICON_GAP = 3

        private const val TEXT = 0xFFFFFFFF.toInt()
        private const val LOCKED_TEXT = 0xFFC0C0C0.toInt()
        // The green of the checkmark
        private const val COMPLETED_TEXT = 0xFF55F450.toInt()
    }
}
