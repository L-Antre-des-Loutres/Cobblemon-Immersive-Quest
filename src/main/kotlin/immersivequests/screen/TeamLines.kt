package immersivequests.screen

import immersivequests.model.Claim
import immersivequests.model.ClaimMap
import immersivequests.model.TeamInfo
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

/** What a section of the team page shows, from top to bottom. */
sealed interface TeamLine

/** A text in one colour, wrapped, with an [icon] at the left of it and [buttons] at the right. */
data class TeamText(
    val text: Component,
    val color: Int = QuestInterfaceScreen.TEXT,
    val buttons: List<TeamAction> = emptyList(),
    val icon: TeamLineIcon? = null,
) : TeamLine

/** The emblem of a [team], or its leader's head: see [TeamIcon]. */
data class TeamLineIcon(val team: TeamInfo, val size: Int)

/** A box to type in, with its button just after it. */
data class TeamInput(val box: TeamTextBox, val button: TeamAction) : TeamLine

/** Squares of [colors] to choose from, on one row. [selected] is the current one, or null for none. */
data class TeamColors(val colors: List<Int>, val selected: Int?, val choose: (Int) -> Unit) : TeamLine

/** A box to tick with its [text]. Without [press], it only shows. */
data class TeamCheck(val text: Component, val ticked: Boolean, val press: (() -> Unit)?) : TeamLine

/** The claims around the player: see [ClaimMapWidget]. */
data class TeamMap(val map: ClaimMap, val here: Claim, val team: TeamInfo, val free: ((Claim) -> Unit)?) : TeamLine

/** An empty space between two groups. */
data object TeamGap : TeamLine

/** A button of a line. With [confirm], it asks for a second click. */
data class TeamAction(val label: Component, val confirm: Component? = null, val press: () -> Unit)

/** A section of the team page made of lines: it only has to say which. */
abstract class TeamLinesSection : TeamSection {
    /** Asked again every frame, so it follows what the server sends. */
    protected abstract fun lines(): List<TeamLine>

    override fun height(panel: CategoryPanel) = lines().sumOf { height(it, panel) }

    override fun addWidgets(panel: CategoryPanel) = eachLine(panel) { line, y ->
        when (line) {
            is TeamText -> {
                var x = panel.x + panel.width - width(line.buttons) + BUTTON_GAP
                line.buttons.forEach { x += panel.add(button(it, x, y)).width + BUTTON_GAP }
            }
            is TeamInput -> {
                line.box.setPosition(panel.x, y)
                // Hidden again by the panel if it is scrolled out
                line.box.visible = true
                panel.add(line.box)
                panel.add(button(line.button, panel.x + line.box.width + BUTTON_GAP, y))
            }
            is TeamColors -> line.colors.forEachIndexed { index, color ->
                panel.add(TeamColorButton(panel.x + index * COLOR_STEP, y + 1, color, color == line.selected) { line.choose(color) })
            }
            is TeamCheck -> panel.add(TeamCheckBox(panel.x, y, panel.width, line.text, line.ticked, line.press))
            is TeamMap -> panel.add(ClaimMapWidget(panel.x + (panel.width - ClaimMapWidget.WIDTH) / 2, y, line.map, line.here, line.team, line.free))
            TeamGap -> {}
        }
    }

    override fun render(graphics: GuiGraphics, panel: CategoryPanel) = eachLine(panel) { line, y ->
        if (line is TeamText) {
            line.icon?.let { TeamIcon.draw(graphics, it.team, panel.x, y, it.size) }
            // Centred on the buttons
            val top = if (line.buttons.isEmpty()) y else y + BUTTON_TEXT_Y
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
        is TeamText -> {
            val text = (wrapped(line, panel).size * LINE).let { if (line.buttons.isEmpty()) it else maxOf(ROW, it + BUTTON_TEXT_Y) }
            maxOf(text, line.icon?.let { it.size + ICON_SPACE } ?: 0)
        }
        is TeamInput, is TeamColors, is TeamCheck -> ROW
        is TeamMap -> ClaimMapWidget.HEIGHT
        TeamGap -> GAP
    }

    private fun wrapped(line: TeamText, panel: CategoryPanel) = font.split(line.text, panel.width - width(line.buttons) - width(line.icon))

    /** With the space after it. */
    private fun width(icon: TeamLineIcon?) = if (icon == null) 0 else icon.size + BUTTON_GAP

    /** With the space before each one. */
    private fun width(buttons: List<TeamAction>) = buttons.sumOf { TeamButton.width(it.label, it.confirm) + BUTTON_GAP }

    private fun button(action: TeamAction, x: Int, y: Int) = TeamButton(x, y, action.label, action.confirm, action.press)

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
