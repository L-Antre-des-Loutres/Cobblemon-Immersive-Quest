package immersivequests.network

import immersivequests.ImmersiveQuests
import io.netty.buffer.ByteBuf
import io.netty.handler.codec.DecoderException
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

/**
 * Asks the server to do something about teams from the tablet. The server checks everything again, then sends a new [TeamPayload],
 * a [TeamRefusalPayload] saying why not, or the list it asked for.
 */
data class TeamRequestPayload(val action: Action, val argument: String = "") : CustomPacketPayload {
    /** What [argument] holds for each one. */
    enum class Action {
        /** The team name. */
        CREATE,
        /** Nothing. Never asks for a confirmation: the tablet does, at least when the last member leaves and the team is deleted. */
        LEAVE,
        /** The player name, also of an offline player. */
        INVITE,
        /** The invited player's id. */
        UNINVITE,
        /** The id of the team that sent the invitation. */
        ACCEPT,
        /** The id of the team that sent the invitation. */
        DECLINE,
        /** Nothing. */
        LIST_INVITABLE,
        /** The member's id. */
        KICK,
        /** The member's id. Never asks for a confirmation: the tablet does, since only the new leader can give the role back. */
        TRANSFER,
        /** The new team name. */
        RENAME,
        /** The new colour, like `#FF8800`, or nothing to have none. */
        COLOR,
        /** Nothing: the chunk the leader stands in. */
        CLAIM,
        /** One of the team's chunks, like `minecraft:overworld 3 -5`, or nothing for the chunk the leader stands in. */
        UNCLAIM,
        /** Nothing: the block the leader stands in becomes the team's base. */
        SET_BASE,
        /** Nothing. The server answers with a [DirectoryPayload]. */
        LIST_TEAMS,
        /** A [immersivequests.model.ClaimSetting.key] and `on` or `off`, like `doors on`. */
        CLAIM_SETTING,
        /** Nothing: the chunks around the player. The server answers with a [ClaimMapPayload]. */
        CLAIM_MAP,
    }

    override fun type() = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<TeamRequestPayload>(ImmersiveQuests.id("team_request"))

        // By position, and a modified game could send a wrong one
        private val ACTION: StreamCodec<ByteBuf, Action> = ByteBufCodecs.VAR_INT.map(
            { Action.entries.getOrNull(it) ?: throw DecoderException("Unknown team action $it") },
            { it.ordinal },
        )

        val CODEC: StreamCodec<RegistryFriendlyByteBuf, TeamRequestPayload> = StreamCodec.composite(
            ACTION, TeamRequestPayload::action,
            ByteBufCodecs.STRING_UTF8, TeamRequestPayload::argument,
        ) { action, argument -> TeamRequestPayload(action, argument) }
    }
}
