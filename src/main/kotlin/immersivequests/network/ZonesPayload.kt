package immersivequests.network

import immersivequests.ImmersiveQuests
import immersivequests.model.ZoneInfo
import io.netty.buffer.ByteBuf
import net.minecraft.core.UUIDUtil
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

/** Answers every [ZoneRequestPayload] of an operator: the zones of the server, in the order they were created. */
data class ZonesPayload(val zones: List<ZoneInfo>) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<ZonesPayload>(ImmersiveQuests.id("zones"))

        private val ZONE: StreamCodec<ByteBuf, ZoneInfo> = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, ZoneInfo::id,
            ByteBufCodecs.STRING_UTF8, ZoneInfo::name,
            ByteBufCodecs.VAR_INT, ZoneInfo::chunks,
            TeamPayload.ALLOWED, ZoneInfo::allowed,
        ) { id, name, chunks, allowed -> ZoneInfo(id, name, chunks, allowed) }

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, ZonesPayload> = StreamCodec.composite(
            ZONE.apply(ByteBufCodecs.list()), ZonesPayload::zones,
        ) { zones -> ZonesPayload(zones) }
    }
}
