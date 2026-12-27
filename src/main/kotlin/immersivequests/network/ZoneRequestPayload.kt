package immersivequests.network

import immersivequests.ImmersiveQuests
import io.netty.buffer.ByteBuf
import io.netty.handler.codec.DecoderException
import net.minecraft.core.UUIDUtil
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import java.util.Optional
import java.util.UUID

/**
 * Asked from the tablet by an operator, about a [zone] of the server. The server checks everything again, then sends a [ZonesPayload],
 * and a [TeamRefusalPayload] when it refused.
 */
data class ZoneRequestPayload(val action: Action, val zone: UUID? = null, val argument: String = "") : CustomPacketPayload {
    /** What [argument] holds for each one. All but [LIST] and [CREATE] need a [zone]. */
    enum class Action {
        /** Nothing. */
        LIST,
        /** The name. */
        CREATE,
        /** The new name. */
        RENAME,
        /** Nothing. Never asks for a confirmation: the tablet does. */
        DELETE,
        /** A chunk and a radius, like `minecraft:overworld 3 -5 2` for a square of 5 by 5 around it. */
        CLAIM,
        /** The same as [CLAIM]. */
        UNCLAIM,
        /** A [immersivequests.model.ClaimSetting.key] and `on` or `off`, like `doors on`. */
        SETTING,
    }

    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<ZoneRequestPayload>(ImmersiveQuests.id("zone_request"))

        // By position, and a modified game could send a wrong one
        private val ACTION: StreamCodec<ByteBuf, Action> = ByteBufCodecs.VAR_INT.map(
            { Action.entries.getOrNull(it) ?: throw DecoderException("Unknown zone action $it") },
            { it.ordinal },
        )

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, ZoneRequestPayload> = StreamCodec.composite(
            ACTION, ZoneRequestPayload::action,
            ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), { Optional.ofNullable(it.zone) },
            ByteBufCodecs.STRING_UTF8, ZoneRequestPayload::argument,
        ) { action, zone, argument -> ZoneRequestPayload(action, zone.orElse(null), argument) }
    }
}
