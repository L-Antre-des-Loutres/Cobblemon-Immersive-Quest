package immersivequests.screen

import immersivequests.model.Claim
import immersivequests.model.ClaimMap
import immersivequests.model.TeamInfo
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import java.util.UUID

/** What a section of the team page, or a settings category, shows from top to bottom. */
sealed interface TeamLine

/** A text in one colour, wrapped, with an [icon] at the left of it and [buttons] at the right. */
data class TeamText(
    val text: Component,
    val color: Int = QuestInterfaceScreen.TEXT,
    val buttons: List<TeamAction> = emptyList(),
    val icon: LineIcon? = null,
    /** Drawn behind the whole line, to make it stand out. */
    val background: Int? = null,
) : TeamLine

/** A square image at the left of a text: see [TeamIcon]. */
sealed interface LineIcon {
    val size: Int
}

/** The emblem of a [team], or its leader's head. */
data class TeamLineIcon(val team: TeamInfo, override val size: Int) : LineIcon

/** The head of a [player]. */
data class HeadLineIcon(val player: UUID) : LineIcon {
    override val size get() = 16
}

/** A box to type in, with its button just after it. */
data class TeamInput(val box: TeamTextBox, val button: TeamAction) : TeamLine

/** Squares of [colors] to choose from, on one row. [selected] is the current one, or null for none. */
data class TeamColors(val colors: List<Int>, val selected: Int?, val choose: (Int) -> Unit) : TeamLine

/** A box to tick with its [text]. Without [press], it only shows. */
data class TeamCheck(val text: Component, val ticked: Boolean, val press: (() -> Unit)?) : TeamLine

/** The claims around the player: see [ClaimMapWidget]. */
data class TeamMap(
    val map: ClaimMap,
    val here: Claim,
    val own: ClaimMap.Owner,
    val add: ((Claim) -> Unit)? = null,
    val remove: ((Claim) -> Unit)? = null,
) : TeamLine

/** An empty space between two groups. */
data object TeamGap : TeamLine

/** A button of a line. With [confirm], it asks for a second click. */
data class TeamAction(val label: Component, val confirm: Component? = null, val press: () -> Unit)

/** A section made of lines: it only has to say which. */
abstract class TeamLinesSection : PanelSection {
    /** The images of its buttons. */
    protected open val rows get() = RowStyle.TEAM

    /** Asked again every frame, so it follows what the server sends. */
    protected abstract fun lines(): List<TeamLine>

    override fun height(panel: CategoryPanel) = lines().sumOf { height(it, panel) }

    override fun addWidgets(panel: CategoryPanel) = eachLine(panel) { line, y ->
        when (line) {
            is TeamText -> {
                var x = panel.x + panel.width - width(line.buttons) + BUTTON_GAP
                val top = y + besideIcon(line, panel)
                line.buttons.forEach { x += panel.add(button(it, x, top)).width + BUTTON_GAP }
            }
            is TeamInput -> {
                line.box.setPosition(panel.x, y)
                // Hidden again by the panel if it is scrolled out
                line.box.visible = true
                panel.add(line.box)
                panel.add(button(line.button, panel.x + line.box.width + BUTTON_GAP, y))
            }
            is TeamColors -> line.colors.forEachIndexed { index, color ->
                panel.add(TeamColorButton(panel.x + index * COLOR_STEP, y + 1, color, { color == line.selected }) { line.choose(color) })
            }
            is TeamCheck -> panel.add(TeamCheckBox(panel.x, y, panel.width, line.text, line.ticked, line.press))
            is TeamMap -> panel.addCut(ClaimMapWidget(panel, y, line))
            TeamGap -> {}
        }
    }

    override fun render(graphics: GuiGraphics, panel: CategoryPanel) = eachLine(panel) { line, y ->
        if (line is TeamText) {
            // The space under an icon belongs to the next line
            val bottom = y + height(line, panel) - if (line.icon == null) 0 else ICON_SPACE
            line.background?.let { graphics.fill(panel.x, y, panel.x + panel.width, bottom, it) }
            when (val icon = line.icon) {
                is TeamLineIcon -> TeamIcon.draw(graphics, icon.team, panel.x, y, icon.size)
                is HeadLineIcon -> TeamIcon.drawHead(graphics, icon.player, panel.x, y, icon.size)
                null -> {}
            }
            // Centred on the buttons
            val top = y + besideIcon(line, panel) + if (line.buttons.isEmpty()) 0 else BUTTON_TEXT_Y
            val x = panel.x + width(line.icon)
            wrapped(line, panel).forEachIndexed { index, text -> graphics.drawString(font, text, x, top + index * LINE, line.color) }
        }
    }

    private inline fun eachLine(panel: CategoryPanel, use: (TeamLine, Int) -> Unit) {
        var y = panel.top
        lines().forEach {
            use(it, y)
            y += height(it, panel)
        }
    }

    private fun height(line: TeamLine, panel: CategoryPanel) = when (line) {
        is TeamText -> maxOf(textHeight(line, panel), line.icon?.let { it.size + ICON_SPACE } ?: 0)
        is TeamInput, is TeamColors, is TeamCheck -> ROW
        is TeamMap -> ClaimMapWidget.HEIGHT
        TeamGap -> GAP
    }

    private fun textHeight(line: TeamText, panel: CategoryPanel) =
        (wrapped(line, panel).size * LINE).let { if (line.buttons.isEmpty()) it else maxOf(ROW, it + BUTTON_TEXT_Y) }

    /** How far down the text and buttons start, to be centred on a taller icon. */
    private fun besideIcon(line: TeamText, panel: CategoryPanel) = line.icon?.let { maxOf(0, (it.size - textHeight(line, panel)) / 2) } ?: 0

    private fun wrapped(line: TeamText, panel: CategoryPanel) = font.split(line.text, panel.width - width(line.buttons) - width(line.icon))

    /** With the space after it. */
    private fun width(icon: LineIcon?) = if (icon == null) 0 else icon.size + BUTTON_GAP

    /** With the space before each one. */
    private fun width(buttons: List<TeamAction>) = buttons.sumOf { TeamButton.width(it.label, it.confirm) + BUTTON_GAP }

    private fun button(action: TeamAction, x: Int, y: Int) = TeamButton(x, y, action.label, action.confirm, rows = rows, press = action.press)

    private companion object {
        const val LINE = 12
        const val GAP = 6
        const val BUTTON_GAP = 4
        const val COLOR_STEP = TeamColorButton.SIZE + 2
        const val BUTTON_TEXT_Y = 3
        const val ICON_SPACE = 3
        const val ROW = TeamButton.HEIGHT + 2

        val font get() = Minecraft.getInstance().font
    }
}
