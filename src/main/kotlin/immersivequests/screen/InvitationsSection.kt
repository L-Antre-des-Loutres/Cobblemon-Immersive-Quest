package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.fabric.ImmersiveQuestsFabricClient
import immersivequests.model.TeamInfo
import immersivequests.model.TeamInvitation
import net.minecraft.network.chat.Component
import java.util.UUID

/** The invitations to join a team: to answer them without a team, to send and cancel them as a leader. */
object InvitationsSection : TeamLinesSection(), TeamSection {
    override val title: Component = ImmersiveQuests.message("interface.team_invitations")

    private const val MAX_PLAYER_NAME = 16

    // Kept with what the leader typed
    private var player: TeamTextBox? = null

    // The server only sends the players online when asked
    override fun opened() {
        if (ImmersiveQuestsFabricClient.isLeader) ImmersiveQuestsFabricClient.requestInvitablePlayers()
    }

    override fun addWidgets(panel: CategoryPanel) {
        // Once the player is invited, the box is ready for another one
        val typed = player?.value?.trim()
        if (ImmersiveQuestsFabricClient.team?.invited.orEmpty().any { it.name.equals(typed, ignoreCase = true) }) player?.value = ""
        super<TeamLinesSection>.addWidgets(panel)
    }

    override fun lines(): List<TeamLine> {
        val refusal = ImmersiveQuestsFabricClient.teamRefusal
        val team = ImmersiveQuestsFabricClient.team ?: return received(ImmersiveQuestsFabricClient.invitations, refusal)
        if (!ImmersiveQuestsFabricClient.isLeader) return listOf(TeamText(ImmersiveQuests.message("interface.team_only_leader_invites"))) + sent(team, leader = false)
        val box = player ?: TeamTextBox(ImmersiveQuests.message("interface.team_player_name"), MAX_PLAYER_NAME, ::inviteTyped).also { player = it }
        return listOfNotNull(TeamInput(box, TeamAction(INVITE, press = ::inviteTyped)), refusal?.let(::TeamText)) +
            invitable(team, ImmersiveQuestsFabricClient.invitablePlayers) + sent(team, leader = true)
    }

    private fun inviteTyped() = ImmersiveQuestsFabricClient.invite(player?.value.orEmpty().trim())

    /** The invitations of a player without a team, the oldest team first. */
    internal fun received(invitations: List<TeamInvitation>, refusal: Component?): List<TeamText> =
        listOfNotNull(refusal?.let(::TeamText)) +
            if (invitations.isEmpty()) listOf(TeamText(ImmersiveQuests.message("interface.team_no_invitations")))
            else invitations.map {
                TeamText(
                    ImmersiveQuests.message("interface.team_invitation", teamName(it.name, it.color), it.leader),
                    buttons = listOf(
                        TeamAction(ImmersiveQuests.message("interface.team_accept")) { ImmersiveQuestsFabricClient.acceptInvitation(it.team) },
                        TeamAction(ImmersiveQuests.message("interface.team_decline")) { ImmersiveQuestsFabricClient.declineInvitation(it.team) },
                    ),
                )
            }

    /** The [players] online the leader can invite. Those invited since the server sent them are left out. */
    internal fun invitable(team: TeamInfo, players: List<TeamInfo.Member>): List<TeamLine> {
        val known = (team.members + team.invited).map { it.id }.toSet()
        val left = players.filter { it.id !in known }
        val title = if (left.isEmpty()) "interface.team_nobody_to_invite" else "interface.team_players_to_invite"
        return listOf(TeamGap, TeamText(ImmersiveQuests.message(title))) + left.map {
            TeamText(Component.literal(it.name), buttons = listOf(TeamAction(INVITE) { ImmersiveQuestsFabricClient.invite(it.name) }))
        }
    }

    /** The invitations of the team nobody answered yet. Only the leader cancels them. */
    internal fun sent(team: TeamInfo, leader: Boolean): List<TeamLine> {
        if (team.invited.isEmpty()) return emptyList()
        return listOf(TeamGap, TeamText(ImmersiveQuests.message("interface.team_invited", team.invited.size))) + team.invited.map {
            val cancel = TeamAction(ImmersiveQuests.message("interface.team_cancel_invitation")) { cancel(it.id) }
            TeamText(Component.literal(it.name), buttons = if (leader) listOf(cancel) else emptyList())
        }
    }

    private fun cancel(player: UUID) {
        ImmersiveQuestsFabricClient.uninvite(player)
        // They can be invited again
        ImmersiveQuestsFabricClient.requestInvitablePlayers()
    }

    private val INVITE = ImmersiveQuests.message("interface.team_invite")
}
