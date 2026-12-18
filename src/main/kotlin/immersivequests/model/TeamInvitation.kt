package immersivequests.model

import java.util.UUID

/** An invitation a player received, for the tablet: the [team] to answer with, its [name], and the name of its [leader], who sent it. */
data class TeamInvitation(val team: UUID, val name: String, val leader: String)
