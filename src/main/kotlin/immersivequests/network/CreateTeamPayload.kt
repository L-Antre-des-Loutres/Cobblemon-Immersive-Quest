package immersivequests.network

import immersivequests.ImmersiveQuests
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

/** Asks the server to create a team led by the player. The server checks the name and answers with a [TeamPayload] or a [TeamRefusalPayload]. */
data class CreateTeamPayload(val name: String) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<CreateTeamPayload>(ImmersiveQuests.id("create_team"))

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, CreateTeamPayload> = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, CreateTeamPayload::name,
        ) { name -> CreateTeamPayload(name) }
    }
}
