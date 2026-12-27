package immersivequests.fabric

import immersivequests.ImmersiveQuests
import immersivequests.command.ClaimCommands
import immersivequests.command.ZoneCommands
import immersivequests.model.Claim
import immersivequests.model.ClaimSetting
import immersivequests.model.ZoneInfo
import immersivequests.network.TeamRefusalPayload
import immersivequests.network.ZoneRequestPayload
import immersivequests.network.ZoneRequestPayload.Action
import immersivequests.network.ZonesPayload
import immersivequests.storage.Claims
import immersivequests.storage.Zones
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.commands.Commands
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer

/** Takes the requests of the operators' tablets about the zones of the server. The rules are those of [ZoneCommands]. */
object ZoneNetworking {
    fun register() {
        PayloadTypeRegistry.playS2C().register(ZonesPayload.TYPE, ZonesPayload.CODEC)
        PayloadTypeRegistry.playC2S().register(ZoneRequestPayload.TYPE, ZoneRequestPayload.CODEC)
        ServerPlayNetworking.registerGlobalReceiver(ZoneRequestPayload.TYPE) { payload, context -> handle(context.player(), payload) }
    }

    internal fun handle(player: ServerPlayer, request: ZoneRequestPayload) {
        // A modified game could ask without being an operator
        if (!player.hasPermissions(Commands.LEVEL_GAMEMASTERS)) return refuse(player, ImmersiveQuests.message("zone.not_operator"))
        answer(player.server, request)?.let { refuse(player, it) }
        ServerPlayNetworking.send(player, ZonesPayload(zones(player.server)))
    }

    private fun refuse(player: ServerPlayer, refusal: Component) = ServerPlayNetworking.send(player, TeamRefusalPayload(refusal))

    private fun zones(server: MinecraftServer): List<ZoneInfo> {
        val claims = Claims.of(server)
        return Zones.of(server).all.map { ZoneInfo(it.id, it.name, claims.of(it.id).size, it.allowed) }
    }

    /** Does what was asked. Returns why not, or null. */
    internal fun answer(server: MinecraftServer, request: ZoneRequestPayload): Component? {
        val argument = request.argument
        if (request.action == Action.LIST) return null
        if (request.action == Action.CREATE) return ZoneCommands.create(server, argument)

        val zone = request.zone?.let(Zones.of(server)::byId) ?: return ImmersiveQuests.message("zone.gone")
        return when (request.action) {
            Action.LIST, Action.CREATE -> null
            Action.RENAME -> ZoneCommands.rename(server, zone, argument)
            Action.DELETE -> ZoneCommands.delete(server, zone)
            Action.CLAIM, Action.UNCLAIM -> {
                val chunks = parseSquare(argument)?.takeIf { square -> server.levelKeys().any { it.location() == square.first().dimension } }
                    ?: return ImmersiveQuests.message("zone.not_claimed", zone.name)
                (if (request.action == Action.CLAIM) ZoneCommands.claim(server, zone, chunks) else ZoneCommands.unclaim(server, zone, chunks)).second
            }
            Action.SETTING -> {
                val (key, state) = argument.split(' ').let { it.first() to it.getOrNull(1) }
                if (state == ClaimCommands.ON || state == ClaimCommands.OFF) ZoneCommands.setSetting(server, zone, key, state == ClaimCommands.ON)
                else ImmersiveQuests.message("team.unknown_claim_setting", argument, ClaimSetting.entries.joinToString { it.key })
            }
        }
    }

    /** The chunks of `minecraft:overworld 3 -5 2`, or null if it is not written like that or is too wide. */
    internal fun parseSquare(text: String): List<Claim>? {
        val parts = text.split(' ')
        if (parts.size != 4) return null
        val dimension = ResourceLocation.tryParse(parts[0]) ?: return null
        val (x, z, radius) = parts.drop(1).map { it.toIntOrNull() ?: return null }
        return if (radius in 0..ZoneCommands.MAX_RADIUS) ZoneCommands.around(Claim(dimension, x, z), radius) else null
    }
}
