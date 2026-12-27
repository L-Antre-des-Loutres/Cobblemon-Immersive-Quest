package immersivequests.network

import immersivequests.ImmersiveQuests
import immersivequests.model.Base
import immersivequests.model.Claim
import immersivequests.model.ClaimSetting
import immersivequests.model.TeamInfo
import immersivequests.model.TeamInvitation
import io.netty.buffer.ByteBuf
import net.minecraft.core.UUIDUtil
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.ResourceLocation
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

        private val COLOR: StreamCodec<ByteBuf, Optional<Int>> = ByteBufCodecs.optional(ByteBufCodecs.INT)
        private val EMBLEM = ByteBufCodecs.optional(TeamEmblemPayload.EMBLEM)
        private val MEMBERS = MEMBER.apply(ByteBufCodecs.list())

        internal val CLAIM: StreamCodec<ByteBuf, Claim> = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, Claim::dimension,
            ByteBufCodecs.VAR_INT, Claim::x,
            ByteBufCodecs.VAR_INT, Claim::z,
        ) { dimension, x, z -> Claim(dimension, x, z) }
        private val CLAIMS = CLAIM.apply(ByteBufCodecs.list())

        private val BASE: StreamCodec<ByteBuf, Optional<Base>> = ByteBufCodecs.optional(
            StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Base::dimension,
                ByteBufCodecs.VAR_INT, Base::x,
                ByteBufCodecs.VAR_INT, Base::y,
                ByteBufCodecs.VAR_INT, Base::z,
            ) { dimension, x, y, z -> Base(dimension, x, y, z) }
        )

        // By name: a setting unknown to the other side is dropped
        internal val ALLOWED: StreamCodec<ByteBuf, Set<ClaimSetting>> = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list())
            .map({ keys -> keys.mapNotNull(ClaimSetting::of).toSet() }, { settings -> settings.map { it.key } })

        // More fields than StreamCodec.composite takes
        internal val TEAM: StreamCodec<ByteBuf, TeamInfo> = StreamCodec.of(
            { buffer, team ->
                UUIDUtil.STREAM_CODEC.encode(buffer, team.id)
                ByteBufCodecs.STRING_UTF8.encode(buffer, team.name)
                UUIDUtil.STREAM_CODEC.encode(buffer, team.leader)
                MEMBERS.encode(buffer, team.members)
                MEMBERS.encode(buffer, team.invited)
                EMBLEM.encode(buffer, Optional.ofNullable(team.emblem))
                COLOR.encode(buffer, Optional.ofNullable(team.color))
                CLAIMS.encode(buffer, team.claims)
                ByteBufCodecs.VAR_INT.encode(buffer, team.claimLimit)
                BASE.encode(buffer, Optional.ofNullable(team.base))
                ALLOWED.encode(buffer, team.allowed)
            },
            { buffer ->
                TeamInfo(
                    UUIDUtil.STREAM_CODEC.decode(buffer),
                    ByteBufCodecs.STRING_UTF8.decode(buffer),
                    UUIDUtil.STREAM_CODEC.decode(buffer),
                    MEMBERS.decode(buffer),
                    MEMBERS.decode(buffer),
                    EMBLEM.decode(buffer).orElse(null),
                    COLOR.decode(buffer).orElse(null),
                    CLAIMS.decode(buffer),
                    ByteBufCodecs.VAR_INT.decode(buffer),
                    BASE.decode(buffer).orElse(null),
                    ALLOWED.decode(buffer),
                )
            },
        )

        private val INVITATION: StreamCodec<ByteBuf, TeamInvitation> = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, TeamInvitation::team,
            ByteBufCodecs.STRING_UTF8, TeamInvitation::name,
            ByteBufCodecs.STRING_UTF8, TeamInvitation::leader,
            UUIDUtil.STREAM_CODEC, TeamInvitation::leaderId,
            EMBLEM, { Optional.ofNullable(it.emblem) },
            COLOR, { Optional.ofNullable(it.color) },
        ) { team, name, leader, leaderId, emblem, color ->
            TeamInvitation(team, name, leader, leaderId, emblem.orElse(null), color.orElse(null))
        }

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, TeamPayload> = StreamCodec.composite(
            ByteBufCodecs.optional(TEAM), { Optional.ofNullable(it.team) },
            INVITATION.apply(ByteBufCodecs.list()), TeamPayload::invitations,
        ) { team, invitations -> TeamPayload(team.orElse(null), invitations) }
    }
}
