package immersivequests.model

import java.util.UUID

/**
 * What a player's game knows about their team, for the tablet: a [Team] with each player's name and whether they are online.
 * [members] are in the order they joined and include the [leader]. [invited] have not answered yet; only the leader can cancel them.
 * Without an [emblem], the team shows its leader's head. [color] is RGB, or null for none.
 * [claims] are the chunks it protects, in the order they were claimed; it can have [claimLimit] at most.
 * Players outside the team can do what [allowed] says in its claims, also shown in the directory.
 * In the directory, other teams come without [invited] and [claims].
 */
data class TeamInfo(
    val id: UUID,
    val name: String,
    val leader: UUID,
    val members: List<Member>,
    val invited: List<Member> = emptyList(),
    val emblem: Emblem? = null,
    val color: Int? = null,
    val claims: List<Claim> = emptyList(),
    val claimLimit: Int = 0,
    val base: Base? = null,
    val allowed: Set<ClaimSetting> = emptySet(),
) {
    /** [id] can also show the player's head. */
    data class Member(val id: UUID, val name: String, val online: Boolean)

    companion object {
        /** For the directory: what every player can know about a team. */
        fun public(team: Team, name: (UUID) -> String, online: (UUID) -> Boolean): TeamInfo =
            of(team.copy(invited = emptyList()), name, online = online)

        fun of(
            team: Team,
            name: (UUID) -> String,
            claims: List<Claim> = emptyList(),
            claimLimit: Int = 0,
            online: (UUID) -> Boolean,
        ): TeamInfo {
            fun members(ids: List<UUID>) = ids.map { Member(it, name(it), online(it)) }
            return TeamInfo(team.id, team.name, team.leader, members(team.members), members(team.invited), team.emblem, team.color, claims, claimLimit, team.base, team.allowed)
        }
    }
}
