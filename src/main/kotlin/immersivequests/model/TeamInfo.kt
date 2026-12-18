package immersivequests.model

import java.util.UUID

/**
 * What a player's game knows about their team, for the tablet: a [Team] with each member's name and whether they are online.
 * [members] are in the order they joined and include the [leader].
 */
data class TeamInfo(val id: UUID, val name: String, val leader: UUID, val members: List<Member>) {
    /** [id] can also show the player's head. */
    data class Member(val id: UUID, val name: String, val online: Boolean)

    companion object {
        fun of(team: Team, name: (UUID) -> String, online: (UUID) -> Boolean) =
            TeamInfo(team.id, team.name, team.leader, team.members.map { Member(it, name(it), online(it)) })
    }
}
