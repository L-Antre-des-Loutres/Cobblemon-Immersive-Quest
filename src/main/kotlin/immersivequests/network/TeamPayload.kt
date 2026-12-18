package immersivequests.network

import immersivequests.ImmersiveQuests
import immersivequests.model.TeamInfo
import immersivequests.model.TeamInvitation
import io.netty.buffer.ByteBuf
import net.minecraft.core.UUIDUtil
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import java.util.Optional

/**
 * Tells a player about their team, or that they have none (null), and about the invitations they received, oldest team first.
 * Sent again whenever one of them changes.
 */
data class TeamPayload(val team: TeamInfo?, val invitations: List<TeamInvitation> = emptyList()) : CustomPacketPayload {
    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<TeamPayload>(ImmersiveQuests.id("team"))

        internal val MEMBER: StreamCodec<ByteBuf, TeamInfo.Member> = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, TeamInfo.Member::id,
            ByteBufCodecs.STRING_UTF8, TeamInfo.Member::name,
            ByteBufCodecs.BOOL, TeamInfo.Member::online,
        ) { id, name, online -> TeamInfo.Member(id, name, online) }

        private val TEAM: StreamCodec<ByteBuf, TeamInfo> = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, TeamInfo::id,
            ByteBufCodecs.STRING_UTF8, TeamInfo::name,
            UUIDUtil.STREAM_CODEC, TeamInfo::leader,
            MEMBER.apply(ByteBufCodecs.list()), TeamInfo::members,
            MEMBER.apply(ByteBufCodecs.list()), TeamInfo::invited,
            ByteBufCodecs.optional(TeamEmblemPayload.EMBLEM), { Optional.ofNullable(it.emblem) },
        ) { id, name, leader, members, invited, emblem -> TeamInfo(id, name, leader, members, invited, emblem.orElse(null)) }

        private val INVITATION: StreamCodec<ByteBuf, TeamInvitation> = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, TeamInvitation::team,
            ByteBufCodecs.STRING_UTF8, TeamInvitation::name,
            ByteBufCodecs.STRING_UTF8, TeamInvitation::leader,
            UUIDUtil.STREAM_CODEC, TeamInvitation::leaderId,
            ByteBufCodecs.optional(TeamEmblemPayload.EMBLEM), { Optional.ofNullable(it.emblem) },
        ) { team, name, leader, leaderId, emblem -> TeamInvitation(team, name, leader, leaderId, emblem.orElse(null)) }

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, TeamPayload> = StreamCodec.composite(
            ByteBufCodecs.optional(TEAM), { Optional.ofNullable(it.team) },
            INVITATION.apply(ByteBufCodecs.list()), TeamPayload::invitations,
        ) { team, invitations -> TeamPayload(team.orElse(null), invitations) }
    }
}
