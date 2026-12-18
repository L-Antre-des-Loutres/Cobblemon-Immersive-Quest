package immersivequests.screen

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.sounds.SoundManager
import net.minecraft.network.chat.Component

/**
 * A button of the tablet's menu: Quests, Teams or Settings. Its image is part of the images of the tabs.
 * [label] is written on it, or shown on hover when [tooltip] is true, for an icon.
 */
class MenuButton(
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    label: Component,
    tooltip: Boolean = false,
    private val press: () -> Unit = {},
) : AbstractButton(x, y, width, height, if (tooltip) Component.empty() else label) {
    init {
        if (tooltip) setTooltip(Tooltip.create(label))
    }

    override fun onPress() = press()

    override fun renderWidget(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        // Centred, or scrolling sideways when a translation is too long
        renderScrollingString(graphics, Minecraft.getInstance().font, message, x + MARGIN, y, x + width - MARGIN, y + height, QuestInterfaceScreen.TEXT)
    }

    override fun playDownSound(sounds: SoundManager) = sounds.play(QuestInterfaceScreen.pokedexSound("click_short"))

    override fun updateWidgetNarration(narration: NarrationElementOutput) = defaultButtonNarrationText(narration)

    companion object {
        private const val MARGIN = 2
    }
}
