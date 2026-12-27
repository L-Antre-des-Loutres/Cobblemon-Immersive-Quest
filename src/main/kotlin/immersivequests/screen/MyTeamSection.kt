package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.fabric.ImmersiveQuestsFabricClient
import immersivequests.model.Team
import immersivequests.model.TeamInfo
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

/** The player's own team: who is in it, and leaving it. Without one, a box to create it. */
object MyTeamSection : TeamSection {
    override val title: Component = ImmersiveQuests.message("interface.team_my_team")

    private const val LINE = 12
    private const val GAP = 6
    // The text of a line next to a button is centred on it
    private const val BUTTON_TEXT_Y = 3

    /** A paragraph in one colour, cut into lines as wide as the panel. */
    internal data class Paragraph(val text: Component, val color: Int = QuestInterfaceScreen.TEXT)

    // Kept while there is no team, with what the player typed
    private var name: TeamTextBox? = null

    private val font get() = Minecraft.getInstance().font

    override fun height(panel: CategoryPanel): Int {
        val team = ImmersiveQuestsFabricClient.team
        val refusal = ImmersiveQuestsFabricClient.teamRefusal
        return if (team == null) createY(panel) + TeamButton.HEIGHT + GAP + height(listOfNotNull(refusal?.let(::Paragraph)), panel)
        else TeamButton.HEIGHT + GAP + height(paragraphs(team, refusal), panel)
    }

    override fun addWidgets(panel: CategoryPanel) {
        val team = ImmersiveQuestsFabricClient.team
        if (team == null) addCreate(panel) else {
            name = null
            addLeave(panel, team)
        }
    }

    private fun addCreate(panel: CategoryPanel) {
        val box = name ?: TeamTextBox(ImmersiveQuests.message("interface.team_name"), Team.MAX_NAME_LENGTH, ::create).also { name = it }
        box.setPosition(panel.x, panel.top + createY(panel))
        // Hidden again by the panel if it is scrolled out
        box.visible = true
        panel.add(box)
        panel.add(TeamButton(box.x + box.width + GAP, box.y, ImmersiveQuests.message("interface.team_create"), press = ::create))
    }

    private fun create() = ImmersiveQuestsFabricClient.createTeam(name?.value.orEmpty().trim())

    private fun addLeave(panel: CategoryPanel, team: TeamInfo) {
        val x = panel.x + panel.width - leaveWidth(team)
        panel.add(TeamButton(x, panel.top, LEAVE, confirmLeave(team), ImmersiveQuestsFabricClient::leaveTeam))
    }

    private fun leaveWidth(team: TeamInfo) = TeamButton.width(LEAVE, confirmLeave(team))

    /** The last member is told that the team is deleted. */
    internal fun confirmLeave(team: TeamInfo): Component =
        ImmersiveQuests.message(if (team.members.size == 1) "interface.team_leave_delete" else "interface.team_leave_confirm")

    override fun render(graphics: GuiGraphics, panel: CategoryPanel) {
        val team = ImmersiveQuestsFabricClient.team
        val refusal = ImmersiveQuestsFabricClient.teamRefusal
        if (team == null) {
            graphics.paragraphs(listOf(NO_TEAM), panel, panel.top)
            if (refusal != null) graphics.paragraphs(listOf(Paragraph(refusal)), panel, panel.top + createY(panel) + TeamButton.HEIGHT + GAP)
        } else {
            // A name with wide letters is cut before the button
            val name = font.plainSubstrByWidth(team.name, panel.width - leaveWidth(team) - GAP)
            graphics.drawString(font, name, panel.x, panel.top + BUTTON_TEXT_Y, team.color?.let { it or OPAQUE } ?: QuestInterfaceScreen.TEXT)
            graphics.paragraphs(paragraphs(team, refusal), panel, panel.top + TeamButton.HEIGHT + GAP)
        }
    }

    private const val OPAQUE = 0xFF000000.toInt()
    private val LEAVE = ImmersiveQuests.message("interface.team_leave")
    private val NO_TEAM = Paragraph(ImmersiveQuests.message("interface.team_none"))

    /** Below the text saying there is no team. */
    private fun createY(panel: CategoryPanel) = height(listOf(NO_TEAM), panel) + GAP

    /** Everything under the name: why the last request was refused, the leader, the base, and the members, the oldest first. */
    internal fun paragraphs(team: TeamInfo, refusal: Component?): List<Paragraph> {
        val leader = team.members.find { it.id == team.leader }?.name.orEmpty()
        val base = team.base?.describe() ?: ImmersiveQuests.message("interface.team_no_base")
        return listOfNotNull(
            refusal?.let(::Paragraph),
            Paragraph(ImmersiveQuests.message("interface.team_leader", leader)),
            Paragraph(ImmersiveQuests.message("interface.team_base", base)),
            Paragraph(ImmersiveQuests.message("interface.team_members", team.members.size)),
        ) + team.members.map {
            if (it.online) Paragraph(ImmersiveQuests.message("interface.team_member", it.name))
            else Paragraph(ImmersiveQuests.message("interface.team_member_offline", it.name), QuestInterfaceScreen.LOCKED_TEXT)
        }
    }

    private fun height(paragraphs: List<Paragraph>, panel: CategoryPanel) = paragraphs.sumOf { font.split(it.text, panel.width).size } * LINE

    private fun GuiGraphics.paragraphs(paragraphs: List<Paragraph>, panel: CategoryPanel, top: Int) {
        var y = top
        paragraphs.forEach { paragraph ->
            font.split(paragraph.text, panel.width).forEach { line ->
                drawString(font, line, panel.x, y, paragraph.color)
                y += LINE
            }
        }
    }
}
