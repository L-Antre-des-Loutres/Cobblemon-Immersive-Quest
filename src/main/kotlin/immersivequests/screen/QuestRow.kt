package immersivequests.screen

import com.mojang.blaze3d.systems.RenderSystem
import immersivequests.ImmersiveQuests
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.sounds.SoundManager
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation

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
        if (selected) graphics.highlight(SELECTED)
        else if (isHoveredOrFocused) graphics.highlight(HOVERED)

        // Long titles scroll sideways; short ones stay on the left
        val font = Minecraft.getInstance().font
        val start = x + MARGIN
        renderScrollingString(graphics, font, message, start + font.width(message) / 2, start, y, x + width - MARGIN, y + height, TEXT)
    }

    private fun GuiGraphics.highlight(sprite: ResourceLocation) {
        // Needed for the fade-in
        RenderSystem.enableBlend()
        // The images are 1 pixel wider than the row on each side
        blitSprite(sprite, x - 1, y, width + 2, height)
        RenderSystem.disableBlend()
    }

    override fun playDownSound(sounds: SoundManager) = sounds.play(QuestInterfaceScreen.pokedexSound("click_short"))

    override fun updateWidgetNarration(narration: NarrationElementOutput) = defaultButtonNarrationText(narration)

    companion object {
        const val HEIGHT = 14
        private const val MARGIN = 5

        private val SELECTED = ImmersiveQuests.id("row_selected")
        private val HOVERED = ImmersiveQuests.id("row_hovered")
        private const val TEXT = 0xFFFFFFFF.toInt()
    }
}
