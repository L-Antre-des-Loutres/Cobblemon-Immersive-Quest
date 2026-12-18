package immersivequests.network

import immersivequests.ImmersiveQuests
import immersivequests.model.TeamInfo
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

/**
 * The answer to the tablet's request for the directory: every team of the server, in the order they were created,
 * with its emblem, colour, members and base, but without its invitations and claims.
 */
data class DirectoryPayload(val teams: List<TeamInfo>) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<DirectoryPayload>(ImmersiveQuests.id("directory"))

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, DirectoryPayload> = StreamCodec.composite(
            TeamPayload.TEAM.apply(ByteBufCodecs.list()), DirectoryPayload::teams,
        ) { teams -> DirectoryPayload(teams) }
    }
}
