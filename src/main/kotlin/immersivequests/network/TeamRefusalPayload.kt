package immersivequests.network

import immersivequests.ImmersiveQuests
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentSerialization
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

/** Tells a player why the server refused what their tablet asked about teams or zones, such as a name already taken. */
data class TeamRefusalPayload(val message: Component) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<TeamRefusalPayload>(ImmersiveQuests.id("team_refusal"))

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, TeamRefusalPayload> = StreamCodec.composite(
            ComponentSerialization.STREAM_CODEC, TeamRefusalPayload::message,
        ) { message -> TeamRefusalPayload(message) }
    }
}
