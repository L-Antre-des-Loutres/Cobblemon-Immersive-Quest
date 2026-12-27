package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.fabric.ImmersiveQuestsFabricClient
import immersivequests.model.Emblem
import immersivequests.model.Team
import immersivequests.model.TeamInfo
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import java.util.UUID

/** The team's emblem. Its leader draws it here, and the other members see it. */
object EmblemSection : TeamSection {
    override val title: Component = ImmersiveQuests.message("interface.team_emblem")

    private enum class Tool { PENCIL, ERASER, FILL, PICK }

    // What the leader draws stays when they leave the page or close the tablet, until they leave the game
    private val drawing = EmblemDrawing()
    private var drawnFor: UUID? = null
    private var saved: Emblem? = null

    private var tool = Tool.PENCIL
    private var mirror = false
    /** How wide the pencil and the eraser are, in pixels of the emblem. */
    private var size = 1
    /** RGB. */
    private var color = 0x000000
    private var code: TeamTextBox? = null

    /** The last pixel of the stroke being drawn, or null when there is none. */
    private var stroke: Pair<Int, Int>? = null

    override fun addWidgets(panel: CategoryPanel) {
        val team = ImmersiveQuestsFabricClient.team ?: return
        if (!ImmersiveQuestsFabricClient.isLeader) return
        follow(team)

        panel.add(EmblemCanvas(panel.x, panel.top, drawing, ::brush, ::press, ::drag))
        val x = panel.x + TOOLS_X
        PALETTE.forEachIndexed { index, color ->
            val left = x + index % PALETTE_COLUMNS * COLOR_STEP
            panel.add(TeamColorButton(left, panel.top + index / PALETTE_COLUMNS * COLOR_STEP, color, { this.color == color }) { choose(color) })
        }
        addCode(panel, x + SAMPLE + GAP)

        tool(panel, 0, 0, "pencil", Tool.PENCIL)
        tool(panel, 1, 0, "eraser", Tool.ERASER)
        tool(panel, 0, 1, "fill", Tool.FILL)
        tool(panel, 1, 1, "pick", Tool.PICK)
        button(panel, 0, 2, "mirror", { mirror }) { mirror = !mirror }
        button(panel, 1, 2, "undo", { false }, drawing::undo)

        val save = panel.add(TeamButton(panel.x, panel.top + SAVE_Y, message("save")) { ImmersiveQuestsFabricClient.setTeamEmblem(drawing.emblem()) })
        panel.add(TeamButton(save.x + save.width + GAP, save.y, message("clear")) {
            drawing.remember()
            drawing.clear()
        })
        addSize(panel, save.y)
    }

    private fun brush() = if (tool == Tool.PENCIL || tool == Tool.ERASER) size else 1

    /** Each click goes to the next size, then back to the first. */
    private fun addSize(panel: CategoryPanel, y: Int) {
        fun label() = ImmersiveQuests.message("interface.team_emblem_size", size)
        lateinit var button: TeamButton
        button = TeamButton(0, y, label()) {
            size = size % MAX_SIZE + 1
            button.message = label()
        }
        button.x = panel.x + panel.width - button.width
        panel.add(button)
    }

    /** Shows the emblem of the team, unless the leader is drawing another one. */
    private fun follow(team: TeamInfo) {
        if (team.id != drawnFor || team.emblem != saved && drawing.matches(saved)) drawing.load(team.emblem)
        drawnFor = team.id
        saved = team.emblem
    }

    /** Always shows the colour in use. A code typed there is used as soon as it is complete. */
    private fun addCode(panel: CategoryPanel, x: Int) {
        val box = code ?: TeamTextBox(ImmersiveQuests.message("interface.team_color_code"), CODE_LENGTH, {}).also {
            it.width = CODE_WIDTH
            it.value = Team.formatColor(color)
            it.setResponder { text -> Team.parseColor(text.trim())?.let { typed -> color = typed } }
            code = it
        }
        box.setPosition(x, panel.top + CODE_Y)
        box.visible = true
        panel.add(box)
    }

    private fun tool(panel: CategoryPanel, column: Int, row: Int, name: String, tool: Tool) =
        button(panel, column, row, name, { this.tool == tool }) { this.tool = tool }

    private fun button(panel: CategoryPanel, column: Int, row: Int, name: String, chosen: () -> Boolean, press: () -> Unit) {
        val x = panel.x + TOOLS_X + column * (TOOL_WIDTH + TOOL_GAP)
        val button = TeamButton(x, panel.top + BUTTONS_Y + row * (TeamButton.HEIGHT + 1), message(name), chosen = chosen, press = press)
        button.width = TOOL_WIDTH
        panel.add(button)
    }

    private fun message(name: String) = ImmersiveQuests.message("interface.team_emblem_$name")

    private fun choose(color: Int) {
        this.color = color
        code?.value = Team.formatColor(color)
    }

    private fun press(x: Int, y: Int) {
        stroke = null
        when (tool) {
            Tool.PENCIL, Tool.ERASER -> {
                drawing.remember()
                stroke = x to y
                drag(x, y)
            }
            Tool.FILL -> {
                drawing.remember()
                drawing.fill(x, y, OPAQUE or color, mirror)
            }
            Tool.PICK -> {
                val picked = drawing.pixel(x, y)
                if (picked != Emblem.TRANSPARENT) {
                    choose(picked and RGB)
                    // To draw with it at once
                    tool = Tool.PENCIL
                }
            }
        }
    }

    private fun drag(x: Int, y: Int) {
        val (fromX, fromY) = stroke ?: return
        drawing.line(fromX, fromY, x, y, if (tool == Tool.ERASER) Emblem.TRANSPARENT else OPAQUE or color, mirror, size)
        stroke = x to y
    }

    override fun render(graphics: GuiGraphics, panel: CategoryPanel) {
        val font = Minecraft.getInstance().font
        val team = ImmersiveQuestsFabricClient.team
        if (team == null) {
            graphics.drawWordWrap(font, ImmersiveQuests.message("interface.team_none"), panel.x, panel.top, panel.width, QuestInterfaceScreen.TEXT)
        } else if (!ImmersiveQuestsFabricClient.isLeader) {
            TeamIcon.draw(graphics, team, panel.x, panel.top, EmblemCanvas.SIZE)
            graphics.drawWordWrap(font, message("only_leader"), panel.x + TOOLS_X, panel.top, panel.width - TOOLS_X, QuestInterfaceScreen.TEXT)
        } else {
            val x = panel.x + TOOLS_X
            val y = panel.top + CODE_Y
            graphics.fill(x, y, x + SAMPLE, y + SAMPLE, OPAQUE or color)
            graphics.renderOutline(x, y, SAMPLE, SAMPLE, QuestInterfaceScreen.TEXT)
            status(team)?.let { graphics.drawString(font, it, panel.x, panel.top + STATUS_Y, QuestInterfaceScreen.TEXT) }
        }
    }

    private fun status(team: TeamInfo): Component? = ImmersiveQuestsFabricClient.teamRefusal ?: when {
        !drawing.matches(team.emblem) -> message("not_saved")
        drawing.isEmpty -> message("empty")
        else -> null
    }

    private const val OPAQUE = 0xFF000000.toInt()
    private const val RGB = 0xFFFFFF
    private const val MAX_SIZE = 4

    // The panel is 239x159: the canvas on the left, the colours and tools on the right, and a line of text and the buttons below
    private const val GAP = 4
    private const val TOOLS_X = EmblemCanvas.SIZE + 6
    private const val COLOR_STEP = TeamColorButton.SIZE + 1
    private const val PALETTE_COLUMNS = 8
    private const val CODE_Y = 5 * COLOR_STEP + GAP
    private const val SAMPLE = TeamButton.HEIGHT
    private const val CODE_WIDTH = 86
    // Like #FF8800
    private const val CODE_LENGTH = 7
    private const val BUTTONS_Y = CODE_Y + SAMPLE + GAP
    private const val TOOL_WIDTH = 51
    private const val TOOL_GAP = 2
    private const val STATUS_Y = EmblemCanvas.SIZE + 5
    private const val SAVE_Y = 145

    /** Eight colours in five shades, from the lightest row to the darkest. */
    internal val PALETTE = listOf(
        0xFFFFFF, 0xF2D3AB, 0xFFB3B3, 0xFFD6A5, 0xFFF7B0, 0xC4F5B0, 0xB8E8FF, 0xF0C4FF,
        0xC6C6C6, 0xD19A66, 0xFF6B6B, 0xFFB04D, 0xFFEB57, 0x7EE05A, 0x5CC8FF, 0xD478F0,
        0x8B8B8B, 0x9C6238, 0xE02020, 0xFF8800, 0xFFD500, 0x3FB33F, 0x2A7BE0, 0x9B3FD1,
        0x4A4A4A, 0x6B3F1D, 0x9C1414, 0xC25E00, 0xC79A00, 0x1F7A2E, 0x1B47A0, 0x642399,
        0x000000, 0x3B2110, 0x570A0A, 0x733600, 0x735800, 0x0D4219, 0x0E2459, 0x35104F,
    )
}
