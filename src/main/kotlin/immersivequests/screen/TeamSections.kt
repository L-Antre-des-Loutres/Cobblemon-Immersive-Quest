package immersivequests.screen

/** The sections of the team page: the mod's own first, then the added ones, in the order they were registered. */
open class TeamSectionRegistry(private val builtIn: List<TeamSection>) {
    private val added = mutableListOf<TeamSection>()

    val sections get() = builtIn + added

    fun register(section: TeamSection) {
        added += section
    }
}

/** The sections shown on the team page. Register new ones when the client starts. */
object TeamSections : TeamSectionRegistry(listOf(MyTeamSection, MembersSection, InvitationsSection, ClaimsSection, PermissionsSection, DirectorySection, EmblemSection))
