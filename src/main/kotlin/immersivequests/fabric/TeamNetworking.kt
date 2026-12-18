package immersivequests.fabric

import immersivequests.ImmersiveQuests
import immersivequests.command.TeamCommands
import immersivequests.model.Team
import immersivequests.model.TeamInfo
import immersivequests.network.CreateTeamPayload
import immersivequests.network.LeaveTeamPayload
import immersivequests.network.TeamPayload
import immersivequests.network.TeamRefusalPayload
import immersivequests.storage.Teams
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.util.UUID

/** Keeps each player's tablet up to date with their team, and takes the tablet's requests. The server checks everything again. */
object TeamNetworking {
    fun register() {
        PayloadTypeRegistry.playS2C().register(TeamPayload.TYPE, TeamPayload.CODEC)
        PayloadTypeRegistry.playS2C().register(TeamRefusalPayload.TYPE, TeamRefusalPayload.CODEC)
        PayloadTypeRegistry.playC2S().register(CreateTeamPayload.TYPE, CreateTeamPayload.CODEC)
        PayloadTypeRegistry.playC2S().register(LeaveTeamPayload.TYPE, LeaveTeamPayload.CODEC)
        ServerPlayNetworking.registerGlobalReceiver(CreateTeamPayload.TYPE) { payload, context -> create(context.player(), payload.name) }
        ServerPlayNetworking.registerGlobalReceiver(LeaveTeamPayload.TYPE) { _, context -> leave(context.player()) }

        ServerLifecycleEvents.SERVER_STARTED.register { server ->
            Teams.of(server).onChange = { players -> players.forEach { id -> server.playerList.getPlayer(id)?.let { send(it) } } }
        }
        // The other members see them come online and go offline
        ServerPlayConnectionEvents.JOIN.register { handler, _, server ->
            val team = Teams.of(server).of(handler.player.uuid)
            if (team == null) send(handler.player) else sendToMembers(server, team)
        }
        ServerPlayConnectionEvents.DISCONNECT.register { handler, server ->
            // Still in the player list at this point
            Teams.of(server).of(handler.player.uuid)?.let { sendToMembers(server, it, offline = handler.player.uuid) }
        }
    }

    private fun create(player: ServerPlayer, name: String) {
        val teams = Teams.of(player.server)
        val refusal = TeamCommands.createRefusal(teams, player.uuid, name)
        // Once created, the team is sent like after any change
        if (refusal == null) teams.create(name, player.uuid) else send(player, TeamRefusalPayload(refusal))
    }

    private fun leave(player: ServerPlayer) {
        if (TeamCommands.leave(player.server, player) == null) send(player, TeamRefusalPayload(ImmersiveQuests.message("team.no_team")))
    }

    /** Sends the player their team, or that they have none. [offline] is a member leaving the server. */
    private fun send(player: ServerPlayer, offline: UUID? = null) {
        val server = player.server
        val team = Teams.of(server).of(player.uuid)?.let { team ->
            TeamInfo.of(team, { TeamCommands.nameOf(server, it) }, { it != offline && server.playerList.getPlayer(it) != null })
        }
        send(player, TeamPayload(team))
    }

    private fun sendToMembers(server: MinecraftServer, team: Team, offline: UUID? = null) =
        team.members.filter { it != offline }.forEach { id -> server.playerList.getPlayer(id)?.let { send(it, offline) } }

    private fun send(player: ServerPlayer, payload: CustomPacketPayload) {
        // Players without the mod have no tablet
        if (ServerPlayNetworking.canSend(player, payload.type())) ServerPlayNetworking.send(player, payload)
    }
}
