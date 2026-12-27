package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.fabric.ImmersiveQuestsFabricClient
import immersivequests.model.TeamInfo
import net.minecraft.network.chat.Component

/** The members of the team, the oldest first. Its leader kicks them, or gives one of them the role. */
object MembersSection : TeamLinesSection(), TeamSection {
    override val title: Component = ImmersiveQuests.message("interface.team_members_title")

    override fun lines(): List<TeamLine> {
        val team = ImmersiveQuestsFabricClient.team ?: return listOf(TeamText(ImmersiveQuests.message("interface.team_none")))
        return lines(team, ImmersiveQuestsFabricClient.isLeader, ImmersiveQuestsFabricClient.teamRefusal)
    }

    internal fun lines(team: TeamInfo, leader: Boolean, refusal: Component?): List<TeamText> =
        listOfNotNull(onlineText(team), refusal?.let(::TeamText)) + team.members.map { member ->
            val isLeader = member.id == team.leader
            val text = when {
                isLeader -> ImmersiveQuests.message("interface.team_member_leader", member.name)
                member.online -> Component.literal(member.name)
                else -> ImmersiveQuests.message("interface.team_offline", member.name)
            }
            TeamText(
                text,
                if (member.online) QuestInterfaceScreen.TEXT else QuestInterfaceScreen.LOCKED_TEXT,
                if (leader && !isLeader) manage(member) else emptyList(),
                HeadLineIcon(member.id),
            )
        }

    private fun manage(member: TeamInfo.Member): List<TeamAction> {
        // Short, to leave room for the name
        val confirm = ImmersiveQuests.message("interface.team_sure")
        return listOf(
            TeamAction(ImmersiveQuests.message("interface.team_make_leader"), confirm) { ImmersiveQuestsFabricClient.transferLeadership(member.id) },
            TeamAction(ImmersiveQuests.message("interface.team_kick"), confirm) { ImmersiveQuestsFabricClient.kick(member.id) },
        )
    }
}

/** How many members are online. */
internal fun onlineText(team: TeamInfo) =
    TeamText(ImmersiveQuests.message("interface.team_members_online", team.members.count { it.online }, team.members.size))
