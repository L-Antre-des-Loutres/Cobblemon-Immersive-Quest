package immersivequests.network

import immersivequests.ImmersiveQuests
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.ResourceLocation

/** Asks the server to abandon a side quest. The server checks again that the player may. */
data class AbandonQuestPayload(val quest: ResourceLocation) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<AbandonQuestPayload>(ImmersiveQuests.id("abandon_quest"))

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, AbandonQuestPayload> = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, AbandonQuestPayload::quest,
        ) { quest -> AbandonQuestPayload(quest) }
    }
}
