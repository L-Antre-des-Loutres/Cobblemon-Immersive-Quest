package immersivequests.model

import java.util.UUID

/**
 * What a player's game knows about their team, for the tablet: a [Team] with each player's name and whether they are online.
 * [members] are in the order they joined and include the [leader]. [invited] have not answered yet; only the leader can cancel them.
 */
data class TeamInfo(val id: UUID, val name: String, val leader: UUID, val members: List<Member>, val invited: List<Member> = emptyList()) {
    /** [id] can also show the player's head. */
    data class Member(val id: UUID, val name: String, val online: Boolean)

    companion object {
        fun of(team: Team, name: (UUID) -> String, online: (UUID) -> Boolean): TeamInfo {
            fun members(ids: List<UUID>) = ids.map { Member(it, name(it), online(it)) }
            return TeamInfo(team.id, team.name, team.leader, members(team.members), members(team.invited))
        }
    }
}
