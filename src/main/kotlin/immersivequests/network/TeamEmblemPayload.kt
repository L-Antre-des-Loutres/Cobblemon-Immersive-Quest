package immersivequests.network

import immersivequests.ImmersiveQuests
import immersivequests.model.Emblem
import io.netty.buffer.ByteBuf
import io.netty.handler.codec.DecoderException
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import java.util.Optional

/** Asked from the tablet by a team's leader: their team's new emblem, or null to show their head again. */
data class TeamEmblemPayload(val emblem: Emblem?) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<TeamEmblemPayload>(ImmersiveQuests.id("team_emblem"))

        internal val EMBLEM: StreamCodec<ByteBuf, Emblem> = ByteBufCodecs.INT.apply(ByteBufCodecs.list(Emblem.PIXELS)).map(
            { pixels -> Emblem.of(pixels) ?: throw DecoderException("An emblem has ${Emblem.PIXELS} pixels, not ${pixels.size}") },
            Emblem::pixels,
        )

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, TeamEmblemPayload> = StreamCodec.composite(
            ByteBufCodecs.optional(EMBLEM), { Optional.ofNullable(it.emblem) },
        ) { emblem -> TeamEmblemPayload(emblem.orElse(null)) }
    }
}
