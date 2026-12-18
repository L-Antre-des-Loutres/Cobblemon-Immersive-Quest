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
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.Style
import net.minecraft.util.StringDecomposer

class QuestRow(
    x: Int,
    y: Int,
    width: Int,
    private val list: String,
    /** Where the images are, under textures/gui. */
    private val folder: String,
    title: Component,
    private val selected: Boolean,
    private val completed: Boolean,
    private val checkmark: Boolean,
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
        val icon = rowIcon(!active, checkmark)
        val end = if (icon != null) iconStart - ICON_GAP else x + width - MARGIN
        val color = when {
            !active -> QuestInterfaceScreen.LOCKED_TEXT
            completed -> QuestInterfaceScreen.COMPLETED_TEXT
            else -> QuestInterfaceScreen.TEXT
        }
        // Green and gray show the state of the quest, so they replace the creator's own colors
        val title = if (color == QuestInterfaceScreen.TEXT) message else message.recolored(color)
        renderScrollingString(graphics, font, title, start + font.width(title) / 2, start, y, end, y + height, color)

        if (icon != null) graphics.drawIcon(icon, iconStart, y)
    }

    private fun GuiGraphics.highlight(state: String) {
        val texture = ImmersiveQuests.id("textures/gui/$folder/row_${state}_$list.png")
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
    }
}

/** The icon at the right of a row: a lock while it cannot be chosen, else a checkmark if asked. */
internal fun rowIcon(locked: Boolean, checkmark: Boolean) = when {
    locked -> Icons.LOCKED
    checkmark -> Icons.CHECKMARK
    else -> null
}

/** The same text in a single [color], keeping other styles such as bold. Also replaces colors written with the § sign. */
internal fun Component.recolored(color: Int): MutableComponent {
    val text = Component.empty()
    StringDecomposer.iterateFormatted(this, Style.EMPTY) { _, style, character ->
        text.append(Component.literal(Character.toString(character)).withStyle(style.withColor(color and 0xFFFFFF)))
        true
    }
    return text
}
