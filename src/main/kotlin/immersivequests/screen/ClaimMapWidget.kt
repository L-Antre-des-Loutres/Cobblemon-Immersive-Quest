package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.model.Claim
import immersivequests.model.ClaimMap
import immersivequests.model.TeamInfo
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.sounds.SoundManager
import net.minecraft.network.chat.Component
import org.joml.Vector2i
import kotlin.math.floor

/**
 * The chunks around the player, the north at the top, one square each in the colour of who claims it.
 * The chunks of the player's team have a white outline, and the player's chunk, [here], a dot. The one under the mouse says whose it is.
 * With [free], clicking a chunk of the team calls it.
 */
class ClaimMapWidget(
    x: Int,
    y: Int,
    private val map: ClaimMap,
    private val here: Claim,
    private val team: TeamInfo,
    private val free: ((Claim) -> Unit)?,
) : AbstractWidget(x, y, WIDTH, HEIGHT, ImmersiveQuests.message("interface.team_claims")) {
    private val chunks = ClaimMap.chunks(map.center)
    // The team's own chunks come from the team, which the server sends first when they change
    private val mine = team.claims.toSet()
    private val others = map.owners.filter { it.id != team.id }.flatMap { owner -> owner.chunks.map { it to owner } }.toMap()

    override fun renderWidget(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        chunks.forEachIndexed { index, chunk ->
            val left = x + index % COLUMNS * STEP
            val top = y + index / COLUMNS * STEP
            graphics.fill(left, top, left + SQUARE, top + SQUARE, color(chunk))
            if (chunk in mine) graphics.renderOutline(left, top, SQUARE, SQUARE, QuestInterfaceScreen.TEXT)
            if (chunk == here) {
                // Black around the white, to be seen on every colour
                graphics.fill(left + 2, top + 2, left + SQUARE - 2, top + SQUARE - 2, OPAQUE)
                graphics.fill(left + 3, top + 3, left + SQUARE - 3, top + SQUARE - 3, QuestInterfaceScreen.TEXT)
            }
        }

        val index = if (isHovered) indexAt(mouseX.toDouble() - x, mouseY.toDouble() - y) else null
        if (index != null) showTooltip(index)
    }

    // The game would place it above the whole map, over the text and the button there
    private fun showTooltip(index: Int) {
        val middle = x + index % COLUMNS * STEP + SQUARE / 2
        val top = y + index / COLUMNS * STEP
        Minecraft.getInstance().screen?.setTooltipForNextRenderPass(
            Tooltip.create(describe(chunks[index])),
            { screenWidth, _, _, _, width, height -> above(middle, top, width, height, screenWidth) },
            true,
        )
    }

    private fun color(chunk: Claim): Int {
        val other = others[chunk]
        return when {
            chunk in mine -> team.color?.let { it or OPAQUE } ?: QuestInterfaceScreen.COMPLETED_TEXT
            other != null -> other.color?.let { it or OPAQUE } ?: QuestInterfaceScreen.LOCKED_TEXT
            else -> FREE
        }
    }

    private fun describe(chunk: Claim): Component {
        val other = others[chunk]
        val owner = when {
            chunk in mine -> teamName(team.name, team.color)
            other != null -> teamName(other.name, other.color)
            else -> ImmersiveQuests.message("team.wilderness")
        }
        val text = Component.empty().append(owner).append("\n").append(ImmersiveQuests.message("interface.team_map_position", chunk.blockX, chunk.blockZ))
        if (canFree(chunk)) text.append("\n").append(ImmersiveQuests.message("interface.team_map_free"))
        return text
    }

    private fun canFree(chunk: Claim) = free != null && chunk in mine

    private fun chunkAt(mouseX: Double, mouseY: Double) = indexAt(mouseX - x, mouseY - y)?.let(chunks::get)

    // The other chunks do nothing, so they make no sound either
    override fun clicked(mouseX: Double, mouseY: Double) = super.clicked(mouseX, mouseY) && chunkAt(mouseX, mouseY)?.let(::canFree) == true

    override fun onClick(mouseX: Double, mouseY: Double) {
        chunkAt(mouseX, mouseY)?.let { free?.invoke(it) }
    }

    override fun playDownSound(sounds: SoundManager) = sounds.play(QuestInterfaceScreen.pokedexSound("click_short"))

    override fun updateWidgetNarration(narration: NarrationElementOutput) = defaultButtonNarrationText(narration)

    companion object {
        private const val COLUMNS = 2 * ClaimMap.RADIUS_X + 1
        private const val ROWS = 2 * ClaimMap.RADIUS_Z + 1
        private const val SQUARE = 10
        private const val STEP = SQUARE + 1
        const val WIDTH = COLUMNS * STEP - 1
        const val HEIGHT = ROWS * STEP - 1

        private const val OPAQUE = 0xFF000000.toInt()
        private const val FREE = 0x40000000

        // The frame of a tooltip goes this far around its text
        private const val TOOLTIP_FRAME = 4

        /** Where to write a tooltip so its frame ends just above a square, centred on [middle] but never out of the screen. */
        internal fun above(middle: Int, top: Int, width: Int, height: Int, screenWidth: Int) = Vector2i(
            (middle - width / 2).coerceAtMost(screenWidth - width - TOOLTIP_FRAME).coerceAtLeast(TOOLTIP_FRAME),
            (top - height - TOOLTIP_FRAME).coerceAtLeast(TOOLTIP_FRAME),
        )

        /** Which chunk of the map is at this place in it, from its top left corner. Null outside. The space after a square belongs to it. */
        internal fun indexAt(x: Double, y: Double): Int? {
            val column = floor(x / STEP).toInt()
            val row = floor(y / STEP).toInt()
            return if (column in 0 until COLUMNS && row in 0 until ROWS) row * COLUMNS + column else null
        }
    }
}
