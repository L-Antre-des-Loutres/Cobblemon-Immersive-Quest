package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.fabric.ImmersiveQuestsFabricClient
import immersivequests.model.TeamInfo
import net.minecraft.network.chat.Component
import java.util.UUID

/** Every team of the server, in the order they were created: a line for each, then everything about the one the player looks at. */
object DirectorySection : TeamLinesSection() {
    override val title: Component = ImmersiveQuests.message("interface.team_directory")

    private const val LIST_ICON = 16
    private const val ICON = 32

    /** The team the player looks at, or null for the list. */
    private var shown: UUID? = null

    // The panel changes with the size of the window
    private var restart: () -> Unit = {}

    override fun opened() {
        shown = null
        ImmersiveQuestsFabricClient.requestDirectory()
    }

    override fun addWidgets(panel: CategoryPanel) {
        restart = panel::restart
        super.addWidgets(panel)
    }

    private fun show(team: UUID?) {
        shown = team
        restart()
    }

    override fun lines(): List<TeamLine> {
        val teams = ImmersiveQuestsFabricClient.directory
        return teams.find { it.id == shown }?.let(::details) ?: list(teams)
    }

    internal fun list(teams: List<TeamInfo>): List<TeamText> {
        if (teams.isEmpty()) return listOf(TeamText(ImmersiveQuests.message("interface.team_directory_empty")))
        return listOf(TeamText(ImmersiveQuests.message("interface.team_directory_count", teams.size))) + teams.map { team ->
            val online = team.members.count { it.online }
            TeamText(
                ImmersiveQuests.message("interface.team_directory_entry", teamName(team.name, team.color), online, team.members.size),
                buttons = listOf(TeamAction(ImmersiveQuests.message("interface.team_view")) { show(team.id) }),
                icon = TeamLineIcon(team, LIST_ICON),
            )
        }
    }

    internal fun details(team: TeamInfo): List<TeamText> {
        val back = TeamAction(ImmersiveQuests.message("interface.team_back")) { show(null) }
        return listOf(
            TeamText(teamName(team.name, team.color), buttons = listOf(back), icon = TeamLineIcon(team, ICON)),
            leaderText(team),
            baseText(team),
            membersText(team),
        ) + team.members.map { memberText(it) }
    }
}
