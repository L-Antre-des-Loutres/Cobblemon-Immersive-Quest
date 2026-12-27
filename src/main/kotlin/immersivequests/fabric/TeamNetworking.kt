package immersivequests.fabric

import com.mojang.authlib.GameProfile
import immersivequests.ImmersiveQuests
import immersivequests.command.ClaimCommands
import immersivequests.command.TeamCommands
import immersivequests.model.Claim
import immersivequests.model.ClaimMap
import immersivequests.model.ClaimSetting
import immersivequests.model.TeamInfo
import immersivequests.model.TeamInvitation
import immersivequests.network.ClaimMapPayload
import immersivequests.network.InvitablePlayersPayload
import immersivequests.network.DirectoryPayload
import immersivequests.network.TeamEmblemPayload
import immersivequests.network.TeamPayload
import immersivequests.network.TeamRefusalPayload
import immersivequests.network.TeamRequestPayload
import immersivequests.network.TeamRequestPayload.Action
import immersivequests.storage.Claims
import immersivequests.storage.Teams
import immersivequests.storage.Zones
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.util.StringUtil
import java.util.UUID

/** Keeps each player's tablet up to date with their team and invitations, and takes the tablet's requests. The server checks everything again. */
object TeamNetworking {
    fun register() {
        PayloadTypeRegistry.playS2C().register(TeamPayload.TYPE, TeamPayload.CODEC)
        PayloadTypeRegistry.playS2C().register(TeamRefusalPayload.TYPE, TeamRefusalPayload.CODEC)
        PayloadTypeRegistry.playS2C().register(InvitablePlayersPayload.TYPE, InvitablePlayersPayload.CODEC)
        PayloadTypeRegistry.playS2C().register(DirectoryPayload.TYPE, DirectoryPayload.CODEC)
        PayloadTypeRegistry.playS2C().register(ClaimMapPayload.TYPE, ClaimMapPayload.CODEC)
        PayloadTypeRegistry.playC2S().register(TeamRequestPayload.TYPE, TeamRequestPayload.CODEC)
        ServerPlayNetworking.registerGlobalReceiver(TeamRequestPayload.TYPE) { payload, context -> handle(context.player(), payload) }
        PayloadTypeRegistry.playC2S().register(TeamEmblemPayload.TYPE, TeamEmblemPayload.CODEC)
        ServerPlayNetworking.registerGlobalReceiver(TeamEmblemPayload.TYPE) { payload, context ->
            refuse(context.player(), TeamCommands.setEmblem(context.player(), payload.emblem))
        }

        ServerLifecycleEvents.SERVER_STARTED.register { server ->
            Teams.of(server).onChange { players -> players.forEach { id -> server.playerList.getPlayer(id)?.let { send(it) } } }
            Claims.of(server).onChange { team ->
                Teams.of(server).byId(team)?.members?.forEach { id -> server.playerList.getPlayer(id)?.let { send(it) } }
            }
        }
        // Their team and the teams that invited them see them come online and go offline
        ServerPlayConnectionEvents.JOIN.register { handler, _, server ->
            send(handler.player)
            sendToTeamsOf(server, handler.player.uuid)
        }
        ServerPlayConnectionEvents.DISCONNECT.register { handler, server ->
            // Still in the player list at this point
            sendToTeamsOf(server, handler.player.uuid, offline = handler.player.uuid)
        }
    }

    // Once done, Teams.onChange sends the new team to everyone involved
    private fun handle(player: ServerPlayer, request: TeamRequestPayload) {
        val server = player.server
        val teams = Teams.of(server)
        val argument = request.argument
        val refusal = when (request.action) {
            Action.CREATE -> TeamCommands.create(player, argument)
            Action.LEAVE -> TeamCommands.leave(player)
            Action.INVITE -> return invite(player, argument)
            Action.UNINVITE -> {
                val invited = parse(argument)
                TeamCommands.uninvite(player, invited, invited?.let { TeamCommands.nameOf(server, it) } ?: argument)
            }
            Action.ACCEPT, Action.DECLINE -> {
                val team = parse(argument)?.let(teams::byId)
                if (request.action == Action.ACCEPT) TeamCommands.accept(player, team, team?.name ?: argument)
                else TeamCommands.decline(player, team, team?.name ?: argument)
            }
            Action.LIST_INVITABLE -> {
                send(player, InvitablePlayersPayload(invitable(player)))
                null
            }
            Action.KICK, Action.TRANSFER -> {
                val member = parse(argument)
                val name = member?.let { TeamCommands.nameOf(server, it) } ?: argument
                if (request.action == Action.KICK) TeamCommands.kick(player, member, name) else TeamCommands.transfer(player, member, name)
            }
            Action.RENAME -> TeamCommands.rename(player, argument)
            Action.COLOR -> TeamCommands.setColor(player, argument)
            Action.CLAIM -> ClaimCommands.claim(player)
            Action.SET_BASE -> TeamCommands.setBase(player)
            Action.LIST_TEAMS -> {
                val online = { id: UUID -> server.playerList.getPlayer(id) != null }
                send(player, DirectoryPayload(teams.all.map { TeamInfo.public(it, { id -> TeamCommands.nameOf(server, id) }, online) }))
                null
            }
            Action.UNCLAIM -> {
                val claim = if (argument.isBlank()) Claim.at(player.level(), player.blockPosition()) else parseClaim(argument)
                if (claim == null) ImmersiveQuests.message("team.not_claimed") else ClaimCommands.unclaim(player, claim)
            }
            Action.CLAIM_MAP -> {
                val claims = Claims.of(server)
                val zones = Zones.of(server)
                val here = Claim.at(player.level(), player.blockPosition())
                send(player, ClaimMapPayload(ClaimMap.of(here) { chunk -> claims.owner(chunk)?.let { teams.byId(it) ?: zones.byId(it) } }))
                null
            }
            Action.CLAIM_SETTING -> {
                val (key, state) = argument.split(' ').let { it.first() to it.getOrNull(1) }
                when (state) {
                    ClaimCommands.ON -> ClaimCommands.setSetting(player, key, allowed = true)
                    ClaimCommands.OFF -> ClaimCommands.setSetting(player, key, allowed = false)
                    else -> ImmersiveQuests.message("team.unknown_claim_setting", argument, ClaimSetting.entries.joinToString { it.key })
                }
            }
        }
        refuse(player, refusal)
    }

    /** Also players who are offline: their name is looked up without making the server wait. */
    private fun invite(leader: ServerPlayer, name: String) {
        val server = leader.server
        val online = server.playerList.getPlayerByName(name)
        if (online != null) return refuse(leader, TeamCommands.invite(leader, online.gameProfile))
        val cache = server.profileCache
        if (!StringUtil.isValidPlayerName(name) || cache == null) return refuse(leader, ImmersiveQuests.message("team.unknown_player", name))
        cache.getAsync(name).thenAccept { found ->
            server.execute {
                val profile: GameProfile? = found.orElse(null)
                refuse(leader, if (profile == null) ImmersiveQuests.message("team.unknown_player", name) else TeamCommands.invite(leader, profile))
            }
        }
    }

    /** The players online without a team and not invited yet by the player's team, by name. */
    private fun invitable(player: ServerPlayer): List<TeamInfo.Member> {
        val teams = Teams.of(player.server)
        val invited = teams.of(player.uuid)?.invited.orEmpty()
        return player.server.playerList.players
            .filter { teams.of(it.uuid) == null && it.uuid !in invited && it != player }
            .map { TeamInfo.Member(it.uuid, it.gameProfile.name, true) }
            .sortedBy { it.name.lowercase() }
    }

    private fun refuse(player: ServerPlayer, refusal: Component?) {
        if (refusal != null) send(player, TeamRefusalPayload(refusal))
    }

    /** Sends the player their team, or that they have none, and their invitations. [offline] is a player leaving the server. */
    private fun send(player: ServerPlayer, offline: UUID? = null) {
        val server = player.server
        val teams = Teams.of(server)
        val team = teams.of(player.uuid)?.let { team ->
            TeamInfo.of(team, { TeamCommands.nameOf(server, it) }, Claims.of(server).of(team.id), ClaimCommands.limit(server, team)) {
                it != offline && server.playerList.getPlayer(it) != null
            }
        }
        val invitations = teams.invitationsOf(player.uuid).map {
            TeamInvitation(it.id, it.name, TeamCommands.nameOf(server, it.leader), it.leader, it.emblem, it.color)
        }
        send(player, TeamPayload(team, invitations))
    }

    /** To the other members online of the player's team and of the teams that invited them. */
    private fun sendToTeamsOf(server: MinecraftServer, player: UUID, offline: UUID? = null) {
        val teams = Teams.of(server)
        (listOfNotNull(teams.of(player)) + teams.invitationsOf(player)).flatMap { it.members }.distinct()
            .filter { it != player }
            .forEach { id -> server.playerList.getPlayer(id)?.let { send(it, offline) } }
    }

    /** Like `minecraft:overworld 3 -5`. */
    private fun parseClaim(text: String): Claim? {
        val parts = text.trim().split(' ')
        if (parts.size != 3) return null
        val dimension = ResourceLocation.tryParse(parts[0]) ?: return null
        return Claim(dimension, parts[1].toIntOrNull() ?: return null, parts[2].toIntOrNull() ?: return null)
    }

    private fun parse(id: String): UUID? = try {
        UUID.fromString(id)
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun send(player: ServerPlayer, payload: CustomPacketPayload) {
        // Players without the mod have no tablet
        if (ServerPlayNetworking.canSend(player, payload.type())) ServerPlayNetworking.send(player, payload)
    }
}
