package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.fabric.ImmersiveQuestsFabricClient
import immersivequests.model.Team
import immersivequests.model.TeamInfo
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component

/** The player's own team: who is in it, leaving it, and managing it for its leader. Without one, a box to create it. */
object MyTeamSection : TeamLinesSection() {
    override val title: Component = ImmersiveQuests.message("interface.team_my_team")

    // Kept while there is no team, with what the player typed
    private var name: TeamTextBox? = null

    // Kept while the player is the leader, with what they typed
    private var newName: TeamTextBox? = null
    private var colorCode: TeamTextBox? = null

    // The tools can be far below the name: a refusal is written next to what the leader used last
    private var usedTools = false

    override fun opened() {
        usedTools = false
    }

    override fun addWidgets(panel: CategoryPanel) {
        val team = ImmersiveQuestsFabricClient.team
        if (team != null) name = null
        if (team == null || !ImmersiveQuestsFabricClient.isLeader) {
            newName = null
            colorCode = null
            usedTools = false
        } else {
            // Once the server made the change, the box is ready for another one
            newName?.let { if (it.value.trim() == team.name) it.value = "" }
            colorCode?.let { if (team.color != null && Team.parseColor(it.value.trim()) == team.color) it.value = "" }
        }
        super.addWidgets(panel)
    }

    override fun lines(): List<TeamLine> {
        val refusal = ImmersiveQuestsFabricClient.teamRefusal
        ImmersiveQuestsFabricClient.team?.let {
            if (!ImmersiveQuestsFabricClient.isLeader) return lines(it, refusal, leader = false)
            return lines(it, refusal.takeUnless { usedTools }, leader = true) + tools(it, refusal.takeIf { usedTools })
        }
        val box = name ?: TeamTextBox(ImmersiveQuests.message("interface.team_name"), Team.MAX_NAME_LENGTH, ::create).also { name = it }
        return listOfNotNull(
            TeamText(ImmersiveQuests.message("interface.team_none")),
            TeamGap,
            TeamInput(box, TeamAction(ImmersiveQuests.message("interface.team_create"), press = ::create)),
            refusal?.let(::TeamText),
        )
    }

    private fun create() = ImmersiveQuestsFabricClient.createTeam(name?.value.orEmpty().trim())

    /** The name and colour of the team, for its leader. */
    private fun tools(team: TeamInfo, refusal: Component?): List<TeamLine> {
        val name = newName ?: TeamTextBox(ImmersiveQuests.message("interface.team_new_name"), Team.MAX_NAME_LENGTH, ::rename).also { newName = it }
        val code = colorCode ?: TeamTextBox(ImmersiveQuests.message("interface.team_color_code"), COLOR_CODE_LENGTH, ::setColorCode).also { colorCode = it }
        // The refusal is above the tools: under them, it could be scrolled out of the panel
        return listOfNotNull(
            TeamGap,
            refusal?.let(::TeamText),
            TeamInput(name, TeamAction(ImmersiveQuests.message("interface.team_rename"), press = ::rename)),
        ) + colors(team) + TeamInput(code, TeamAction(ImmersiveQuests.message("interface.team_set_color"), press = ::setColorCode))
    }

    /** The current colour, with a button to remove it, and the ones to choose from. */
    internal fun colors(team: TeamInfo): List<TeamLine> {
        val current = team.color?.let(Team::colorSample) ?: ImmersiveQuests.message("interface.team_no_color")
        val remove = TeamAction(ImmersiveQuests.message("interface.team_remove_color")) { setColor(null) }
        return listOf(
            TeamText(ImmersiveQuests.message("interface.team_color", current), buttons = if (team.color == null) emptyList() else listOf(remove)),
            TeamColors(COLORS, team.color, ::setColor),
        )
    }

    private fun rename() {
        usedTools = true
        ImmersiveQuestsFabricClient.renameTeam(newName?.value.orEmpty().trim())
    }

    private fun setColor(color: Int?) {
        usedTools = true
        ImmersiveQuestsFabricClient.setTeamColor(color)
    }

    private fun setColorCode() {
        val code = colorCode?.value.orEmpty().trim()
        // Nothing typed would remove the colour
        if (code.isEmpty()) return
        usedTools = true
        ImmersiveQuestsFabricClient.setTeamColor(code)
    }

    /** The name, why the last request was refused, the leader, the base, and the members, the oldest first. Only the [leader] manages them. */
    internal fun lines(team: TeamInfo, refusal: Component?, leader: Boolean): List<TeamText> {
        // The last member is told that the team is deleted
        val confirm = ImmersiveQuests.message(if (team.members.size == 1) "interface.team_leave_delete" else "interface.team_confirm")
        val leave = TeamAction(ImmersiveQuests.message("interface.team_leave"), confirm) { ImmersiveQuestsFabricClient.leaveTeam() }
        val setBase = TeamAction(ImmersiveQuests.message("interface.team_set_base")) {
            usedTools = false
            ImmersiveQuestsFabricClient.setTeamBase()
        }
        return listOfNotNull(
            TeamText(teamName(team.name, team.color), buttons = listOf(leave)),
            refusal?.let(::TeamText),
            leaderText(team),
            baseText(team, if (leader) listOf(setBase) else emptyList()),
            membersText(team),
        ) + team.members.map { memberText(it, if (leader && it.id != team.leader) manage(it) else emptyList()) }
    }

    private fun manage(member: TeamInfo.Member): List<TeamAction> {
        val confirm = ImmersiveQuests.message("interface.team_confirm")
        return listOf(
            TeamAction(ImmersiveQuests.message("interface.team_make_leader"), confirm) {
                usedTools = false
                ImmersiveQuestsFabricClient.transferLeadership(member.id)
            },
            TeamAction(ImmersiveQuests.message("interface.team_kick"), confirm) {
                usedTools = false
                ImmersiveQuestsFabricClient.kick(member.id)
            },
        )
    }

    // Like #FF8800
    private const val COLOR_CODE_LENGTH = 7

    /** The game's 16 chat colours. */
    private val COLORS = ChatFormatting.entries.mapNotNull { it.color }
}

internal fun leaderText(team: TeamInfo) =
    TeamText(ImmersiveQuests.message("interface.team_leader", team.members.find { it.id == team.leader }?.name.orEmpty()))

internal fun baseText(team: TeamInfo, buttons: List<TeamAction> = emptyList()) =
    TeamText(ImmersiveQuests.message("interface.team_base", team.base?.describe() ?: ImmersiveQuests.message("interface.team_no_base")), buttons = buttons)

internal fun membersText(team: TeamInfo) = TeamText(ImmersiveQuests.message("interface.team_members", team.members.size))

/** Gray when they are offline. */
internal fun memberText(member: TeamInfo.Member, buttons: List<TeamAction> = emptyList()) =
    if (member.online) TeamText(ImmersiveQuests.message("interface.team_member", member.name), buttons = buttons)
    else TeamText(ImmersiveQuests.message("interface.team_member_offline", member.name), QuestInterfaceScreen.LOCKED_TEXT, buttons)

/** In the team's colour, if it has one. */
internal fun teamName(name: String, color: Int?): Component = Component.literal(name).let { if (color == null) it else it.withColor(color) }
