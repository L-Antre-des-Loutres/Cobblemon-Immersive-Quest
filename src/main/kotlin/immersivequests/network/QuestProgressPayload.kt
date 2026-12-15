package immersivequests.network

import immersivequests.ImmersiveQuests
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.ResourceLocation

/** Tells a player which quests they have completed. */
data class QuestProgressPayload(val completed: Set<ResourceLocation>) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<QuestProgressPayload>(ImmersiveQuests.id("quest_progress"))

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, QuestProgressPayload> = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()), { it.completed.toList() },
        ) { completed -> QuestProgressPayload(completed.toSet()) }
    }
}
