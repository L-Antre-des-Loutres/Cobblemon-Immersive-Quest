package immersivequests.screen

import immersivequests.ImmersiveQuests
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.sounds.SoundManager

/** Abandons the selected side quest, after a second click to confirm. Text only until it has its own image. */
class AbandonButton(
    right: Int,
    y: Int,
    confirming: Boolean,
    private val press: () -> Unit,
) : AbstractButton(0, 0, 0, HEIGHT, ImmersiveQuests.message(if (confirming) "interface.abandon_confirm" else "interface.abandon")) {
    init {
        // As wide as its text, ending at [right]
        width = Minecraft.getInstance().font.width(message) + 2 * MARGIN
        x = right - width
        this.y = y
    }

    override fun onPress() = press()

    override fun renderWidget(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        val color = if (isHoveredOrFocused) QuestInterfaceScreen.TEXT else QuestInterfaceScreen.FADED_TEXT
        renderScrollingString(graphics, Minecraft.getInstance().font, message, x + MARGIN, y, x + width - MARGIN, y + height, color)
    }

    override fun playDownSound(sounds: SoundManager) = sounds.play(QuestInterfaceScreen.pokedexSound("click_short"))

    override fun updateWidgetNarration(narration: NarrationElementOutput) = defaultButtonNarrationText(narration)

    companion object {
        const val HEIGHT = 15
        private const val MARGIN = 2

        /** Room for the longer of its two texts, so the title does not move when it changes. */
        fun maxWidth(): Int {
            val font = Minecraft.getInstance().font
            return listOf("interface.abandon", "interface.abandon_confirm").maxOf { font.width(ImmersiveQuests.message(it)) } + 2 * MARGIN
        }
    }
}
