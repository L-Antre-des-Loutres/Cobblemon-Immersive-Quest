package immersivequests.screen

import immersivequests.screen.QuestInterfaceScreen.Companion.drawIcon
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.sounds.SoundManager
import net.minecraft.network.chat.Component

/** A box, [ticked] or not, with its text, in the panel of the team page. Without [press], it only shows. */
class TeamCheckBox(x: Int, y: Int, width: Int, label: Component, private val ticked: Boolean, private val press: (() -> Unit)?) :
    AbstractButton(x, y, width, HEIGHT, label) {
    init {
        active = press != null
    }

    override fun onPress() {
        press?.invoke()
    }

    override fun renderWidget(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        graphics.drawIcon(if (ticked) Icons.BOX_TICKED else Icons.BOX_UNTICKED, x, y)
        val font = Minecraft.getInstance().font
        val start = x + QuestInterfaceScreen.ICON_WIDTH + GAP
        val color = if (active && isHoveredOrFocused) QuestInterfaceScreen.TEXT else QuestInterfaceScreen.FADED_TEXT
        // On the left, or scrolling sideways when a translation is too long
        renderScrollingString(graphics, font, message, start + font.width(message) / 2, start, y, x + width, y + height, color)
    }

    override fun playDownSound(sounds: SoundManager) = sounds.play(QuestInterfaceScreen.pokedexSound("click_short"))

    override fun updateWidgetNarration(narration: NarrationElementOutput) = defaultButtonNarrationText(narration)

    companion object {
        const val HEIGHT = QuestInterfaceScreen.ICON_HEIGHT
        private const val GAP = 4
    }
}
