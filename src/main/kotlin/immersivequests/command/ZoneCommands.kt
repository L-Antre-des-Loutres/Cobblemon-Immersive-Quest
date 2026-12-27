package immersivequests.command

import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import immersivequests.ImmersiveQuests
import immersivequests.model.Claim
import immersivequests.model.Team
import immersivequests.model.Zone
import immersivequests.storage.Claims
import immersivequests.storage.Teams
import immersivequests.storage.Zones
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.network.chat.Component

/**
 * `/immersivequests zone`, for operators: the chunks the server protects, like a spawn, and what players can do there.
 * Operators are stopped too, unless they type `/immersivequests claims bypass`.
 */
object ZoneCommands {
    private const val ZONE = "zone"
    private const val NAME = "name"
    private const val RADIUS = "radius"
    private const val MAX_RADIUS = 16

    fun command(): LiteralArgumentBuilder<CommandSourceStack> = Commands.literal("zone")
        .then(Commands.literal("list").executes(::list))
        .then(Commands.literal("create").then(Commands.argument(NAME, StringArgumentType.greedyString()).executes(::create)))
        .then(Commands.literal("rename").then(zoneArgument().then(Commands.argument(NAME, StringArgumentType.greedyString()).executes(::rename))))
        .then(Commands.literal("delete").then(zoneArgument().executes(::delete)))
        .then(Commands.literal("claim").then(zoneArgument().executes { claim(it, 0) }.then(radiusArgument().executes { claim(it, radius(it)) })))
        .then(Commands.literal("unclaim").then(zoneArgument().executes { unclaim(it, 0) }.then(radiusArgument().executes { unclaim(it, radius(it)) })))
        .then(
            Commands.literal("settings").then(
                zoneArgument().executes(::settings).then(
                    ClaimCommands.settingArgument()
                        .then(Commands.literal(ClaimCommands.ON).executes { setSetting(it, allowed = true) })
                        .then(Commands.literal(ClaimCommands.OFF).executes { setSetting(it, allowed = false) })
                )
            )
        )

    // A name with spaces must be in quotes, since other arguments can follow. The suggestions add them
    private fun zoneArgument() = Commands.argument(ZONE, StringArgumentType.string()).suggests { context, builder ->
        SharedSuggestionProvider.suggest(Zones.of(context.source.server).all.map { StringArgumentType.escapeIfRequired(it.name) }, builder)
    }

    /** In chunks, around the one of the command: 2 is a square of 5 by 5. */
    private fun radiusArgument() = Commands.argument(RADIUS, IntegerArgumentType.integer(0, MAX_RADIUS))

    private fun radius(context: CommandContext<CommandSourceStack>) = IntegerArgumentType.getInteger(context, RADIUS)

    /** The zone that was typed. Says so and returns null if there is none. */
    private fun typedZone(context: CommandContext<CommandSourceStack>): Zone? {
        val name = StringArgumentType.getString(context, ZONE)
        val zone = Zones.of(context.source.server).named(name)
        if (zone == null) context.source.sendFailure(ImmersiveQuests.message("zone.unknown", name))
        return zone
    }

    /** Says why nothing was done, or [success] to every operator. */
    private fun answer(context: CommandContext<CommandSourceStack>, refusal: Component?, result: Int = 1, success: () -> Component): Int {
        if (refusal != null) {
            context.source.sendFailure(refusal)
            return 0
        }
        context.source.sendSuccess(success, true)
        return result
    }

    private fun list(context: CommandContext<CommandSourceStack>): Int {
        val zones = Zones.of(context.source.server).all
        val claims = Claims.of(context.source.server)
        val lines = listOf(ImmersiveQuests.message("zone.list_heading", zones.size)) +
            zones.map { ImmersiveQuests.message("zone.list_entry", it.name, claims.of(it.id).size) }
        lines.forEach { line -> context.source.sendSuccess({ line }, false) }
        return zones.size
    }

    private fun create(context: CommandContext<CommandSourceStack>): Int {
        val name = StringArgumentType.getString(context, NAME)
        val zones = Zones.of(context.source.server)
        val refusal = nameRefusal(zones, null, name)
        if (refusal == null) zones.create(name)
        return answer(context, refusal) { ImmersiveQuests.message("zone.created", name) }
    }

    private fun rename(context: CommandContext<CommandSourceStack>): Int {
        val zone = typedZone(context) ?: return 0
        val name = StringArgumentType.getString(context, NAME)
        val zones = Zones.of(context.source.server)
        val refusal = nameRefusal(zones, zone, name)
        if (refusal == null) zones.rename(zone.id, name)
        return answer(context, refusal) { ImmersiveQuests.message("zone.renamed", zone.name, name) }
    }

    /** Why [zone], or a new one if null, cannot take this name, or null if it can. The same rules as for teams. */
    internal fun nameRefusal(zones: Zones, zone: Zone?, name: String): Component? =
        Team.nameRefusal(name) ?: zones.named(name)?.takeIf { it.id != zone?.id }?.let { ImmersiveQuests.message("zone.name_taken", it.name) }

    /** Frees its chunks. */
    private fun delete(context: CommandContext<CommandSourceStack>): Int {
        val zone = typedZone(context) ?: return 0
        val claims = Claims.of(context.source.server)
        val chunks = claims.of(zone.id).size
        val refusal = if (Zones.of(context.source.server).delete(zone.id)) null else ImmersiveQuests.message("zone.cannot_delete", zone.name)
        if (refusal == null) claims.forgetTeam(zone.id)
        return answer(context, refusal) { ImmersiveQuests.message("zone.deleted", zone.name, chunks) }
    }

    /** All the chunks or none: nothing is taken from a team or another zone. */
    private fun claim(context: CommandContext<CommandSourceStack>, radius: Int): Int {
        val zone = typedZone(context) ?: return 0
        val server = context.source.server
        val claims = Claims.of(server)
        val (free, refusal) = claimable(Teams.of(server), Zones.of(server), claims, zone, around(ClaimCommands.chunkOf(context.source), radius))
        if (refusal == null) free.forEach { claims.claim(it, zone.id) }
        return answer(context, refusal, free.size) { ImmersiveQuests.message("zone.claimed", free.size, zone.name) }
    }

    /** The [chunks] that [zone] does not have yet, and why it cannot claim them, or null if it can. */
    internal fun claimable(teams: Teams, zones: Zones, claims: Claims, zone: Zone, chunks: List<Claim>): Pair<List<Claim>, Component?> {
        val missing = chunks.filter { claims.owner(it) != zone.id }
        val taken = missing.filter { claims.owner(it) != null }
        val refusal = when {
            missing.isEmpty() -> ImmersiveQuests.message("zone.already_claimed", zone.name)
            taken.isEmpty() -> null
            else -> taken.first().let {
                ImmersiveQuests.message("zone.taken", taken.size, it.x, it.z, it.blockX, it.blockZ, ClaimCommands.ownerName(teams, zones, claims.owner(it)!!))
            }
        }
        return missing to refusal
    }

    /** The square of chunks around [centre]. */
    internal fun around(centre: Claim, radius: Int): List<Claim> =
        (-radius..radius).flatMap { x -> (-radius..radius).map { z -> Claim(centre.dimension, centre.x + x, centre.z + z) } }

    private fun unclaim(context: CommandContext<CommandSourceStack>, radius: Int): Int {
        val zone = typedZone(context) ?: return 0
        val claims = Claims.of(context.source.server)
        val owned = around(ClaimCommands.chunkOf(context.source), radius).filter { claims.owner(it) == zone.id }
        owned.forEach(claims::unclaim)
        val refusal = if (owned.isEmpty()) ImmersiveQuests.message("zone.not_claimed", zone.name) else null
        return answer(context, refusal, owned.size) { ImmersiveQuests.message("zone.unclaimed", owned.size, zone.name) }
    }

    private fun settings(context: CommandContext<CommandSourceStack>): Int {
        val zone = typedZone(context) ?: return 0
        ClaimCommands.describeSettings(zone, ImmersiveQuests.message("zone.settings", zone.name))
            .forEach { line -> context.source.sendSuccess({ line }, false) }
        return 1
    }

    private fun setSetting(context: CommandContext<CommandSourceStack>, allowed: Boolean): Int {
        val zone = typedZone(context) ?: return 0
        val (setting, refusal) = ClaimCommands.settingChange(zone, StringArgumentType.getString(context, ClaimCommands.SETTING), allowed)
        if (setting != null && refusal == null) Zones.of(context.source.server).setAllowed(zone.id, setting, allowed)
        val key = if (allowed) "zone.setting_allowed" else "zone.setting_forbidden"
        return answer(context, refusal) { ImmersiveQuests.message(key, setting!!.displayName(), zone.name) }
    }
}
