package immersivequests.model

import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import java.util.UUID

/**
 * Chunks the server protects, like a spawn or a village: no player is at home there, operators included,
 * and each zone says what players can do in it.
 */
data class Zone(override val id: UUID, val name: String, override val allowed: Set<ClaimSetting> = DEFAULT_ALLOWED) : ClaimOwner {
    /** Zones have no colour. */
    override fun coloredName(): MutableComponent = Component.literal(name)

    override fun isHome(player: UUID) = false

    companion object {
        /** In a new zone, only chests and animals are out of reach. */
        val DEFAULT_ALLOWED: Set<ClaimSetting> = ClaimSetting.entries.toSet() - ClaimSetting.CONTAINERS - ClaimSetting.ANIMALS
    }
}
