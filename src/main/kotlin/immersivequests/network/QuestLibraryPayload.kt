package immersivequests.network

import immersivequests.ImmersiveQuests
import immersivequests.model.Chapter
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.chat.ComponentSerialization
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.ResourceLocation
import java.util.Optional

/** Sends the chapters and quests to a player. Loading problems stay on the server. */
data class QuestLibraryPayload(val library: QuestLibrary) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<QuestLibraryPayload>(ImmersiveQuests.id("quest_library"))

        private val CHAPTER: StreamCodec<RegistryFriendlyByteBuf, Chapter> = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, Chapter::id,
            ComponentSerialization.STREAM_CODEC, Chapter::title,
            ByteBufCodecs.VAR_INT, Chapter::order,
            ByteBufCodecs.BOOL, Chapter::locked,
        ) { id, title, order, locked -> Chapter(id, title, order, locked = locked) }

        // Minecraft combines at most 6 values at once, so the last one is added around them
        private val QUEST_START: StreamCodec<RegistryFriendlyByteBuf, Quest> = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, Quest::id,
            ComponentSerialization.STREAM_CODEC, Quest::title,
            ComponentSerialization.STREAM_CODEC, Quest::text,
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), { Optional.ofNullable(it.chapter) },
            ByteBufCodecs.VAR_INT, Quest::order,
            ByteBufCodecs.BOOL, Quest::locked,
        ) { id, title, text, chapter, order, locked -> Quest(id, title, text, chapter.orElse(null), order, locked = locked) }

        private val QUEST: StreamCodec<RegistryFriendlyByteBuf, Quest> = StreamCodec.composite(
            QUEST_START, { it },
            ByteBufCodecs.BOOL, Quest::canAbandon,
        ) { quest, canAbandon -> quest.copy(canAbandon = canAbandon) }

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, QuestLibraryPayload> = StreamCodec.composite(
            CHAPTER.apply(ByteBufCodecs.list()), { it.library.chapters },
            QUEST.apply(ByteBufCodecs.list()), { it.library.quests },
        ) { chapters, quests -> QuestLibraryPayload(QuestLibrary(chapters, quests, emptyList())) }
    }
}
