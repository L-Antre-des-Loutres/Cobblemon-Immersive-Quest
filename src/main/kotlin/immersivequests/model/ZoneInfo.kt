package immersivequests.model

import java.util.UUID

/** What an operator's game knows about a [Zone], for the tablet: how many [chunks] it has, and what every player can do there. */
data class ZoneInfo(val id: UUID, val name: String, val chunks: Int, val allowed: Set<ClaimSetting>)
