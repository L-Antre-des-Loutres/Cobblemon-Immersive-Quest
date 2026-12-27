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
 * A button in the panel of the team page or of a settings category, drawn with the images of the [rows] of its list.
 * With [confirm], the first click only writes that text on it, and the second one presses it. It starts over when the page is rebuilt.
 * While [chosen], such as the tool in use, it stays lit as under the mouse.
 */
class TeamButton(
    x: Int,
    y: Int,
    label: Component,
    private val confirm: Component? = null,
    private val chosen: () -> Boolean = { false },
    private val rows: RowStyle = RowStyle.TEAM,
    private val press: () -> Unit,
) : AbstractButton(x, y, width(label, confirm), HEIGHT, label) {

    override fun onPress() {
        if (confirm == null || message == confirm) press() else message = confirm
    }

    override fun renderWidget(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        rows.draw(graphics, if (chosen() || isHoveredOrFocused) "hovered" else "selected", x, y, width)
        renderScrollingString(graphics, Minecraft.getInstance().font, message, x + MIN_MARGIN, y, x + width - MIN_MARGIN, y + height, QuestInterfaceScreen.TEXT)
    }

    override fun playDownSound(sounds: SoundManager) = sounds.play(QuestInterfaceScreen.pokedexSound("click_short"))

    override fun updateWidgetNarration(narration: NarrationElementOutput) = defaultButtonNarrationText(narration)

    companion object {
        const val HEIGHT = 14
        private const val MARGIN = 6
        /** For a button made narrower than its text asks: the text scrolls sideways if it does not fit in this. */
        private const val MIN_MARGIN = 4

        /** Room for the longer of its two texts, so it does not move under the mouse. */
        fun width(label: Component, confirm: Component? = null): Int {
            val font = Minecraft.getInstance().font
            return (maxOf(font.width(label), confirm?.let(font::width) ?: 0) + 2 * MARGIN).coerceAtMost(ROW_WIDTH)
        }
    }
}

/** The width of a text box, and of the widest button. */
internal const val ROW_WIDTH = 111

/** The images of the rows of a page's list, [imageWidth] wide, also used for the buttons and text boxes of its panel. */
enum class RowStyle(private val folder: String, private val imageWidth: Int) {
    TEAM("tablet_team_menu", 111),
    SETTINGS("tablet_settings_menu", 82);

    /** Draws the image for this [state], "hovered" or "selected", shortened or stretched in the middle to [width] to keep its rounded corners. */
    fun draw(graphics: GuiGraphics, state: String, x: Int, y: Int, width: Int) {
        val texture = ImmersiveQuests.id("textures/gui/$folder/row_${state}_chapter.png")
        val left = minOf(width, imageWidth) / 2
        val right = minOf(width, imageWidth) - left
        val middle = width - left - right
        // Needed for the fade-in
        RenderSystem.enableBlend()
        graphics.blit(texture, x, y, 0f, 0f, left, TeamButton.HEIGHT, imageWidth, TeamButton.HEIGHT)
        if (middle > 0) graphics.blit(texture, x + left, y, middle, TeamButton.HEIGHT, left.toFloat(), 0f, 1, TeamButton.HEIGHT, imageWidth, TeamButton.HEIGHT)
        graphics.blit(texture, x + left + middle, y, (imageWidth - right).toFloat(), 0f, right, TeamButton.HEIGHT, imageWidth, TeamButton.HEIGHT)
        RenderSystem.disableBlend()
    }
}
