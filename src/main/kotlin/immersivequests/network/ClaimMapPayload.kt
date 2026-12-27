package immersivequests.network

import immersivequests.ImmersiveQuests
import immersivequests.model.ClaimMap
import io.netty.buffer.ByteBuf
import net.minecraft.core.UUIDUtil
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import java.util.Optional

/** Answers [TeamRequestPayload.Action.CLAIM_MAP]: who claims the chunks around the player. */
data class ClaimMapPayload(val map: ClaimMap) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<ClaimMapPayload>(ImmersiveQuests.id("claim_map"))

        private val OWNER: StreamCodec<ByteBuf, ClaimMap.Owner> = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, ClaimMap.Owner::id,
            ByteBufCodecs.STRING_UTF8, ClaimMap.Owner::name,
            ByteBufCodecs.optional(ByteBufCodecs.INT), { Optional.ofNullable(it.color) },
            TeamPayload.CLAIM.apply(ByteBufCodecs.list()), ClaimMap.Owner::chunks,
        ) { id, name, color, chunks -> ClaimMap.Owner(id, name, color.orElse(null), chunks) }

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, ClaimMapPayload> = StreamCodec.composite(
            TeamPayload.CLAIM, { it.map.center },
            OWNER.apply(ByteBufCodecs.list()), { it.map.owners },
        ) { center, owners -> ClaimMapPayload(ClaimMap(center, owners)) }
    }
}
