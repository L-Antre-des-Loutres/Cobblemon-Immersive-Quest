package immersivequests.command

import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import immersivequests.ImmersiveQuests
import immersivequests.model.Claim
import immersivequests.model.ClaimSetting
import immersivequests.model.Team
import immersivequests.model.Zone
import immersivequests.storage.Claims
import immersivequests.storage.Teams
import immersivequests.storage.Zones
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer

/**
 * `/immersivequests zone`, for operators: the chunks the server protects, like a spawn, and what players can do there.
 * Operators are stopped too, unless they type `/immersivequests claims bypass`.
 */
object ZoneCommands {
    private const val ZONE = "zone"
    private const val NAME = "name"
    private const val RADIUS = "radius"
    const val MAX_RADIUS = 16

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
        return answer(context, create(context.source.server, name)) { ImmersiveQuests.message("zone.created", name) }
    }

    // The functions below are shared with the tablet. They return why nothing was done, or null

    fun create(server: MinecraftServer, name: String): Component? {
        val zones = Zones.of(server)
        return nameRefusal(zones, null, name).also { if (it == null) zones.create(name) }
    }

    private fun rename(context: CommandContext<CommandSourceStack>): Int {
        val zone = typedZone(context) ?: return 0
        val name = StringArgumentType.getString(context, NAME)
        return answer(context, rename(context.source.server, zone, name)) { ImmersiveQuests.message("zone.renamed", zone.name, name) }
    }

    fun rename(server: MinecraftServer, zone: Zone, name: String): Component? {
        val zones = Zones.of(server)
        return nameRefusal(zones, zone, name).also { if (it == null) zones.rename(zone.id, name) }
    }

    /** Why [zone], or a new one if null, cannot take this name, or null if it can. The same rules as for teams. */
    internal fun nameRefusal(zones: Zones, zone: Zone?, name: String): Component? =
        Team.nameRefusal(name) ?: zones.named(name)?.takeIf { it.id != zone?.id }?.let { ImmersiveQuests.message("zone.name_taken", it.name) }

    private fun delete(context: CommandContext<CommandSourceStack>): Int {
        val zone = typedZone(context) ?: return 0
        val chunks = Claims.of(context.source.server).of(zone.id).size
        return answer(context, delete(context.source.server, zone)) { ImmersiveQuests.message("zone.deleted", zone.name, chunks) }
    }

    /** Frees its chunks. */
    fun delete(server: MinecraftServer, zone: Zone): Component? {
        if (!Zones.of(server).delete(zone.id)) return ImmersiveQuests.message("zone.cannot_delete", zone.name)
        Claims.of(server).forgetTeam(zone.id)
        return null
    }

    private fun claim(context: CommandContext<CommandSourceStack>, radius: Int): Int {
        val zone = typedZone(context) ?: return 0
        val (added, refusal) = claim(context.source.server, zone, around(ClaimCommands.chunkOf(context.source), radius))
        return answer(context, refusal, added) { ImmersiveQuests.message("zone.claimed", added, zone.name) }
    }

    /** All the chunks or none: nothing is taken from a team or another zone. Also returns how many were missing. */
    fun claim(server: MinecraftServer, zone: Zone, chunks: List<Claim>): Pair<Int, Component?> {
        val claims = Claims.of(server)
        val (free, refusal) = claimable(Teams.of(server), Zones.of(server), claims, zone, chunks)
        if (refusal == null) free.forEach { claims.claim(it, zone.id) }
        return free.size to refusal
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
        val (removed, refusal) = unclaim(context.source.server, zone, around(ClaimCommands.chunkOf(context.source), radius))
        return answer(context, refusal, removed) { ImmersiveQuests.message("zone.unclaimed", removed, zone.name) }
    }

    /** Those of the [chunks] that are in the zone. Also returns how many. */
    fun unclaim(server: MinecraftServer, zone: Zone, chunks: List<Claim>): Pair<Int, Component?> {
        val claims = Claims.of(server)
        val owned = chunks.filter { claims.owner(it) == zone.id }
        owned.forEach(claims::unclaim)
        return owned.size to if (owned.isEmpty()) ImmersiveQuests.message("zone.not_claimed", zone.name) else null
    }

    private fun settings(context: CommandContext<CommandSourceStack>): Int {
        val zone = typedZone(context) ?: return 0
        ClaimCommands.describeSettings(zone, ImmersiveQuests.message("zone.settings", zone.name))
            .forEach { line -> context.source.sendSuccess({ line }, false) }
        return 1
    }

    private fun setSetting(context: CommandContext<CommandSourceStack>, allowed: Boolean): Int {
        val zone = typedZone(context) ?: return 0
        val typed = StringArgumentType.getString(context, ClaimCommands.SETTING)
        val key = if (allowed) "zone.setting_allowed" else "zone.setting_forbidden"
        return answer(context, setSetting(context.source.server, zone, typed, allowed)) {
            ImmersiveQuests.message(key, ClaimSetting.of(typed)!!.displayName(), zone.name)
        }
    }

    /** [key] is a [ClaimSetting.key]. */
    fun setSetting(server: MinecraftServer, zone: Zone, key: String, allowed: Boolean): Component? {
        val (setting, refusal) = ClaimCommands.settingChange(zone, key, allowed)
        if (setting != null && refusal == null) Zones.of(server).setAllowed(zone.id, setting, allowed)
        return refusal
    }
}
