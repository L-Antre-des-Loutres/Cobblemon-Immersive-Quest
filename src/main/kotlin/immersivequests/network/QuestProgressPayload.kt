package immersivequests.network

import immersivequests.ImmersiveQuests
import io.netty.buffer.ByteBuf
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.ResourceLocation

/** Tells a player which quests they have completed, and their counts in tasks and steps, by quest then by name. */
data class QuestProgressPayload(
    val completed: Set<ResourceLocation>,
    val counts: Map<ResourceLocation, Map<String, Int>> = emptyMap(),
) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<QuestProgressPayload>(ImmersiveQuests.id("quest_progress"))

        private val COUNTS: StreamCodec<ByteBuf, Map<String, Int>> =
            ByteBufCodecs.map({ HashMap<String, Int>(it) }, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT)

        private val COUNTS_BY_QUEST: StreamCodec<ByteBuf, Map<ResourceLocation, Map<String, Int>>> =
            ByteBufCodecs.map({ HashMap<ResourceLocation, Map<String, Int>>(it) }, ResourceLocation.STREAM_CODEC, COUNTS)

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, QuestProgressPayload> = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()), { it.completed.toList() },
            COUNTS_BY_QUEST, { it.counts },
        ) { completed, counts -> QuestProgressPayload(completed.toSet(), counts) }
    }
}
