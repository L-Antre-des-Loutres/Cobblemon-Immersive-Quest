package immersivequests.screen

import com.mojang.blaze3d.systems.RenderSystem
import immersivequests.ImmersiveQuests
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.sounds.SoundManager
import net.minecraft.network.chat.Component

/**
 * A button in the panel of the team page, drawn with the images of the rows of its list.
 * With [confirm], the first click only writes that text on it, and the second one presses it. It starts over when the page is rebuilt.
 */
class TeamButton(x: Int, y: Int, label: Component, private val confirm: Component? = null, private val press: () -> Unit) :
    AbstractButton(x, y, width(label, confirm), HEIGHT, label) {

    override fun onPress() {
        if (confirm == null || message == confirm) press() else message = confirm
    }

    override fun renderWidget(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        graphics.teamRow(if (isHoveredOrFocused) "hovered" else "selected", x, y, width)
        renderScrollingString(graphics, Minecraft.getInstance().font, message, x + MARGIN, y, x + width - MARGIN, y + height, QuestInterfaceScreen.TEXT)
    }

    override fun playDownSound(sounds: SoundManager) = sounds.play(QuestInterfaceScreen.pokedexSound("click_short"))

    override fun updateWidgetNarration(narration: NarrationElementOutput) = defaultButtonNarrationText(narration)

    companion object {
        const val HEIGHT = 14
        private const val MARGIN = 6

        /** Room for the longer of its two texts, so it does not move under the mouse. */
        fun width(label: Component, confirm: Component? = null): Int {
            val font = Minecraft.getInstance().font
            return (maxOf(font.width(label), confirm?.let(font::width) ?: 0) + 2 * MARGIN).coerceAtMost(ROW_WIDTH)
        }
    }
}

/** The width of the images of the rows of the team page. */
internal const val ROW_WIDTH = 111

/** Draws a row image of the team page, "hovered" or "selected", shortened in the middle to [width] to keep its rounded corners. */
internal fun GuiGraphics.teamRow(state: String, x: Int, y: Int, width: Int) {
    val texture = ImmersiveQuests.id("textures/gui/tablet_team_menu/row_${state}_chapter.png")
    val left = width / 2
    val right = width - left
    // Needed for the fade-in
    RenderSystem.enableBlend()
    blit(texture, x, y, 0f, 0f, left, TeamButton.HEIGHT, ROW_WIDTH, TeamButton.HEIGHT)
    blit(texture, x + left, y, (ROW_WIDTH - right).toFloat(), 0f, right, TeamButton.HEIGHT, ROW_WIDTH, TeamButton.HEIGHT)
    RenderSystem.disableBlend()
}
