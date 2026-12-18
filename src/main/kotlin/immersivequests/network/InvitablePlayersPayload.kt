package immersivequests.network

import immersivequests.ImmersiveQuests
import immersivequests.model.TeamInfo
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

/** Answers [TeamRequestPayload.Action.LIST_INVITABLE]: the players online without a team and not invited yet by the player's team, by name. */
data class InvitablePlayersPayload(val players: List<TeamInfo.Member>) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<InvitablePlayersPayload>(ImmersiveQuests.id("invitable_players"))

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, InvitablePlayersPayload> = StreamCodec.composite(
            TeamPayload.MEMBER.apply(ByteBufCodecs.list()), InvitablePlayersPayload::players,
        ) { players -> InvitablePlayersPayload(players) }
    }
}
