package immersivequests.network

import immersivequests.ImmersiveQuests
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

/**
 * Asks the server to take the player out of their team. Unlike the command, it never asks for a confirmation:
 * the tablet asks before sending it, at least when the player is the last member and the team will be deleted.
 */
object LeaveTeamPayload : CustomPacketPayload {
    val TYPE = CustomPacketPayload.Type<LeaveTeamPayload>(ImmersiveQuests.id("leave_team"))

    val CODEC: StreamCodec<RegistryFriendlyByteBuf, LeaveTeamPayload> = StreamCodec.unit(LeaveTeamPayload)

    override fun type() = TYPE
}
