package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.fabric.ImmersiveQuestsFabricClient
import immersivequests.model.Claim
import immersivequests.model.ClaimMap
import immersivequests.model.TeamInfo
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

/** The team's claims on a map of the chunks around the player. Its leader claims and frees them there. */
object ClaimsSection : TeamLinesSection() {
    override val title: Component = ImmersiveQuests.message("interface.team_claims")

    /** Where the player stood and what their team claimed when the map was last asked for. */
    private var asked: Pair<Claim, List<Claim>>? = null

    override fun opened() {
        asked = null
    }

    private fun here(): Claim? = Minecraft.getInstance().player?.let { Claim.at(it.level(), it.blockPosition()) }

    override fun render(graphics: GuiGraphics, panel: CategoryPanel) {
        val now = here()?.let { it to ImmersiveQuestsFabricClient.team?.claims.orEmpty() }
        if (now != null && now != asked) {
            asked = now
            ImmersiveQuestsFabricClient.requestClaimMap()
        }
        super.render(graphics, panel)
    }

    override fun lines(): List<TeamLine> {
        val team = ImmersiveQuestsFabricClient.team ?: return listOf(TeamText(ImmersiveQuests.message("interface.team_none")))
        val here = here() ?: return emptyList()
        // Only the team's own chunks until the server answers
        val map = ImmersiveQuestsFabricClient.claimMap ?: ClaimMap(here, emptyList())
        return lines(team, map, here, ImmersiveQuestsFabricClient.isLeader, ImmersiveQuestsFabricClient.teamRefusal)
    }

    /** The count, then the map. Under it, how to read it, unless there is a refusal to show: both would not fit without scrolling. */
    internal fun lines(team: TeamInfo, map: ClaimMap, here: Claim, leader: Boolean, refusal: Component?): List<TeamLine> {
        val button = if (here in team.claims) TeamAction(ImmersiveQuests.message("interface.team_unclaim")) { ImmersiveQuestsFabricClient.unclaimChunk(here) }
            else TeamAction(ImmersiveQuests.message("interface.team_claim")) { ImmersiveQuestsFabricClient.claimChunk() }
        val count = ImmersiveQuests.message("interface.team_claims_count", team.claims.size, team.claimLimit)
        val free = if (leader) ImmersiveQuestsFabricClient::unclaimChunk else null
        return listOfNotNull(
            TeamText(count, buttons = if (leader) listOf(button) else emptyList()),
            refusal?.let(::TeamText),
            TeamGap,
            TeamMap(map, here, team, free),
            TeamGap,
            if (refusal == null) TeamText(ImmersiveQuests.message("interface.team_map_help"), QuestInterfaceScreen.FADED_TEXT) else null,
        )
    }
}
