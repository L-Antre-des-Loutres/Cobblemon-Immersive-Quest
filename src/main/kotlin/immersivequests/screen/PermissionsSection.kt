package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.fabric.ImmersiveQuestsFabricClient
import immersivequests.model.ClaimSetting
import immersivequests.model.TeamInfo
import net.minecraft.network.chat.Component

/** What players outside the team can do in its claims. Every member sees it, only the leader changes it. */
object PermissionsSection : TeamLinesSection(), TeamSection {
    override val title: Component = ImmersiveQuests.message("interface.team_permissions")

    override fun lines(): List<TeamLine> {
        val team = ImmersiveQuestsFabricClient.team ?: return listOf(TeamText(ImmersiveQuests.message("interface.team_none")))
        return lines(team, ImmersiveQuestsFabricClient.isLeader, ImmersiveQuestsFabricClient.teamRefusal)
    }

    internal fun lines(team: TeamInfo, leader: Boolean, refusal: Component?): List<TeamLine> =
        listOfNotNull(TeamText(ImmersiveQuests.message("team.claim_settings")), refusal?.let(::TeamText), TeamGap) +
            ClaimSetting.entries.map { setting ->
                val allowed = setting in team.allowed
                val change = { ImmersiveQuestsFabricClient.setClaimSetting(setting, !allowed) }
                TeamCheck(setting.displayName(), allowed, if (leader) change else null)
            } +
            listOf(TeamGap, TeamText(ImmersiveQuests.message("interface.team_permissions_never"), QuestInterfaceScreen.FADED_TEXT))
}
