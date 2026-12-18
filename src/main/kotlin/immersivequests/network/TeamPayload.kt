package immersivequests.network

import immersivequests.ImmersiveQuests
import immersivequests.model.TeamInfo
import io.netty.buffer.ByteBuf
import net.minecraft.core.UUIDUtil
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import java.util.Optional

/** Tells a player about their team, or that they have none (null). Sent again whenever it changes. */
data class TeamPayload(val team: TeamInfo?) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<TeamPayload>(ImmersiveQuests.id("team"))

        private val MEMBER: StreamCodec<ByteBuf, TeamInfo.Member> = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, TeamInfo.Member::id,
            ByteBufCodecs.STRING_UTF8, TeamInfo.Member::name,
            ByteBufCodecs.BOOL, TeamInfo.Member::online,
        ) { id, name, online -> TeamInfo.Member(id, name, online) }

        private val TEAM: StreamCodec<ByteBuf, TeamInfo> = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, TeamInfo::id,
            ByteBufCodecs.STRING_UTF8, TeamInfo::name,
            UUIDUtil.STREAM_CODEC, TeamInfo::leader,
            MEMBER.apply(ByteBufCodecs.list()), TeamInfo::members,
        ) { id, name, leader, members -> TeamInfo(id, name, leader, members) }

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, TeamPayload> = StreamCodec.composite(
            ByteBufCodecs.optional(TEAM), { Optional.ofNullable(it.team) },
        ) { team -> TeamPayload(team.orElse(null)) }
    }
}
