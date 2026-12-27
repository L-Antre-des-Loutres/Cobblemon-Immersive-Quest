package immersivequests.screen

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.EditBox
import net.minecraft.network.chat.Component

/**
 * A box to type in, in the panel of the team page or of a settings category, drawn with the image of the [rows] of its list. Enter calls [submit].
 * Add the same one again when the page is rebuilt, so what was typed stays and the player can go on typing.
 */
class TeamTextBox(label: Component, maxLength: Int, private val submit: () -> Unit, private val rows: RowStyle = RowStyle.TEAM) :
    EditBox(Minecraft.getInstance().font, 0, 0, ROW_WIDTH, TeamButton.HEIGHT, label) {
    init {
        isBordered = false
        setMaxLength(maxLength)
        setHint(label)
    }

    // Without the game's border, the text would touch the edges of the image
    override fun getInnerWidth() = width - 2 * MARGIN_X

    override fun onClick(mouseX: Double, mouseY: Double) = super.onClick(mouseX - MARGIN_X, mouseY)

    override fun renderWidget(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        rows.draw(graphics, "selected", x, y, width)
        graphics.pose().pushPose()
        graphics.pose().translate(MARGIN_X.toFloat(), MARGIN_Y.toFloat(), 0f)
        super.renderWidget(graphics, mouseX, mouseY, delta)
        graphics.pose().popPose()
    }

    override fun keyPressed(key: Int, scanCode: Int, modifiers: Int): Boolean {
        if (canConsumeInput() && (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER)) {
            submit()
            return true
        }
        return super.keyPressed(key, scanCode, modifiers)
    }

    private companion object {
        const val MARGIN_X = 5
        const val MARGIN_Y = 3
    }
}
