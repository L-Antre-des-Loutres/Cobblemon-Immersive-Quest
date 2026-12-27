package immersivequests.screen

import com.mojang.blaze3d.vertex.VertexConsumer
import immersivequests.ImmersiveQuests
import immersivequests.model.Emblem
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.sounds.SoundManager
import org.joml.Matrix4f
import kotlin.math.floor

/**
 * Where the leader draws, each pixel of the emblem enlarged. [press] and [drag] get the pixel under the mouse;
 * while dragging, it can be outside the emblem. The outline under the mouse is as wide as the [brush].
 */
class EmblemCanvas(
    x: Int,
    y: Int,
    private val drawing: EmblemDrawing,
    private val brush: () -> Int,
    private val press: (Int, Int) -> Unit,
    private val drag: (Int, Int) -> Unit,
) : AbstractWidget(x, y, SIZE, SIZE, ImmersiveQuests.message("interface.team_emblem")) {

    override fun renderWidget(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        // Sent all at once: with GuiGraphics.fill, a thousand squares one by one would be slow
        val squares = graphics.bufferSource().getBuffer(RenderType.gui())
        val pose = graphics.pose().last().pose()
        for (row in 0 until Emblem.SIZE) for (column in 0 until Emblem.SIZE) {
            val color = drawing.pixel(column, row)
            squares.square(pose, column, row, if (color != Emblem.TRANSPARENT) color else if ((column + row) % 2 == 0) CHECKER_LIGHT else CHECKER_DARK)
        }
        graphics.flush()
        if (isHovered) {
            val columns = shown(EmblemDrawing.brush(pixelAt(mouseX.toDouble() - x), brush()))
            val rows = shown(EmblemDrawing.brush(pixelAt(mouseY.toDouble() - y), brush()))
            graphics.renderOutline(
                x + columns.first * SCALE - 1,
                y + rows.first * SCALE - 1,
                columns.count() * SCALE + 2,
                rows.count() * SCALE + 2,
                QuestInterfaceScreen.TEXT,
            )
        }
    }

    /** Without what is outside the emblem. */
    private fun shown(brush: IntRange) = maxOf(brush.first, 0)..minOf(brush.last, Emblem.SIZE - 1)

    private fun VertexConsumer.square(pose: Matrix4f, column: Int, row: Int, color: Int) {
        val left = (x + column * SCALE).toFloat()
        val top = (y + row * SCALE).toFloat()
        addVertex(pose, left, top, 0f).setColor(color)
        addVertex(pose, left, top + SCALE, 0f).setColor(color)
        addVertex(pose, left + SCALE, top + SCALE, 0f).setColor(color)
        addVertex(pose, left + SCALE, top, 0f).setColor(color)
    }

    override fun onClick(mouseX: Double, mouseY: Double) = press(pixelAt(mouseX - x), pixelAt(mouseY - y))

    override fun onDrag(mouseX: Double, mouseY: Double, dragX: Double, dragY: Double) = drag(pixelAt(mouseX - x), pixelAt(mouseY - y))

    // A sound for each stroke would be too much
    override fun playDownSound(sounds: SoundManager) {}

    override fun updateWidgetNarration(narration: NarrationElementOutput) = defaultButtonNarrationText(narration)

    companion object {
        private const val SCALE = 4
        const val SIZE = Emblem.SIZE * SCALE

        // Where nothing is drawn, as in most drawing programs
        private const val CHECKER_LIGHT = 0xFFB4B4B4.toInt()
        private const val CHECKER_DARK = 0xFF969696.toInt()

        internal fun pixelAt(distance: Double) = floor(distance / SCALE).toInt()
    }
}
