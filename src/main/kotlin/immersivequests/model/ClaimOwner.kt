package immersivequests.model

import net.minecraft.network.chat.MutableComponent
import java.util.UUID

/** Who protects a claimed chunk: a [Team] of players, or a [Zone] of the server. Their [id] never changes. */
sealed interface ClaimOwner {
    val id: UUID

    /** What players who are not at home there can still do. */
    val allowed: Set<ClaimSetting>

    fun coloredName(): MutableComponent

    /** Whether the player can do everything there. */
    fun isHome(player: UUID): Boolean
}
