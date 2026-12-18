package immersivequests.model

import java.util.UUID

/**
 * An invitation a player received, for the tablet: the [team] to answer with, its [name], and the name of its [leader], who sent it.
 * Without an [emblem], the team shows the head of its leader, [leaderId]. [color] is RGB, or null for none.
 */
data class TeamInvitation(
    val team: UUID,
    val name: String,
    val leader: String,
    val leaderId: UUID,
    val emblem: Emblem? = null,
    val color: Int? = null,
)
