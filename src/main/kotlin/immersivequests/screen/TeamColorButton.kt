package immersivequests.screen

import immersivequests.model.Team
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.sounds.SoundManager
import net.minecraft.network.chat.Component

/** A square of one [color], RGB, to give it to the team. The team's current colour, and the one under the mouse, have an outline. */
class TeamColorButton(x: Int, y: Int, private val color: Int, private val selected: Boolean, private val press: () -> Unit) :
    AbstractButton(x, y, SIZE, SIZE, Component.literal(Team.formatColor(color))) {

    override fun onPress() = press()

    override fun renderWidget(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        graphics.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, OPAQUE or color)
        if (selected) graphics.renderOutline(x, y, SIZE, SIZE, QuestInterfaceScreen.TEXT)
        else if (isHoveredOrFocused) graphics.renderOutline(x, y, SIZE, SIZE, QuestInterfaceScreen.FADED_TEXT)
    }

    override fun playDownSound(sounds: SoundManager) = sounds.play(QuestInterfaceScreen.pokedexSound("click_short"))

    override fun updateWidgetNarration(narration: NarrationElementOutput) = defaultButtonNarrationText(narration)

    companion object {
        const val SIZE = 12
        private const val OPAQUE = 0xFF000000.toInt()
    }
}
