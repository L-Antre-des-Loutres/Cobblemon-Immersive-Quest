package immersivequests.command

import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import immersivequests.ImmersiveQuests
import immersivequests.fabric.ClaimProtection
import immersivequests.model.Base
import immersivequests.model.Claim
import immersivequests.model.ClaimOwner
import immersivequests.model.ClaimSetting
import immersivequests.model.Team
import immersivequests.storage.Claims
import immersivequests.storage.Teams
import immersivequests.storage.Zones
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.commands.arguments.DimensionArgument
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.resources.ResourceKey
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.levelgen.Heightmap
import java.util.UUID

/**
 * `/iqteams claim`, `unclaim` and `claims`: the chunks a team protects. Only the leader claims and frees them, any member lists them.
 * `/iqteams claimsettings`: what players outside the team can do there. Any member sees it, only the leader changes it.
 * The public functions are also used by the tablet. They return why nothing was done, or null.
 */
object ClaimCommands {
    internal const val SETTING = "setting"
    internal const val ON = "on"
    internal const val OFF = "off"
    private const val DIMENSION = "dimension"

    fun settings(): LiteralArgumentBuilder<CommandSourceStack> = Commands.literal("claimsettings")
        .executes { context ->
            val source = context.source
            val team = Teams.of(source.server).of(source.playerOrException.uuid)
            if (team == null) {
                source.sendFailure(ImmersiveQuests.message("team.no_team"))
                return@executes 0
            }
            describeSettings(team, ImmersiveQuests.message("team.claim_settings")).forEach { line -> source.sendSuccess({ line }, false) }
            1
        }
        .then(
            settingArgument()
                .then(Commands.literal(ON).executes { changeSetting(it, allowed = true) })
                .then(Commands.literal(OFF).executes { changeSetting(it, allowed = false) })
        )

    internal fun settingArgument() = Commands.argument(SETTING, StringArgumentType.word()).suggests { _, builder ->
        SharedSuggestionProvider.suggest(ClaimSetting.entries.map { it.key }, builder)
    }

    /** [header], then each setting and whether [owner] allows it to players who are not at home in its claims. */
    internal fun describeSettings(owner: ClaimOwner, header: Component): List<Component> =
        listOf(header) + ClaimSetting.entries.map { ImmersiveQuests.message("team.claim_setting_line", it.displayName(), state(it in owner.allowed)) }

    private fun state(allowed: Boolean): MutableComponent =
        if (allowed) ImmersiveQuests.message("team.claim_setting_on").withStyle(ChatFormatting.GREEN)
        else ImmersiveQuests.message("team.claim_setting_off").withStyle(ChatFormatting.RED)

    private fun changeSetting(context: CommandContext<CommandSourceStack>, allowed: Boolean): Int {
        val key = StringArgumentType.getString(context, SETTING)
        val success = ClaimSetting.of(key)?.let { ImmersiveQuests.message(if (allowed) "team.claim_setting_allowed" else "team.claim_setting_forbidden", it.displayName()) }
            ?: Component.empty()
        return run(context, success) { setSetting(it, key, allowed) }
    }

    /**
     * Leader only: lets players outside the team do this in its claims, or no longer. [key] is a [ClaimSetting.key].
     * Members are not told: their tablet shows it.
     */
    fun setSetting(leader: ServerPlayer, key: String, allowed: Boolean): Component? {
        val teams = Teams.of(leader.server)
        val team = teams.of(leader.uuid) ?: return ImmersiveQuests.message("team.no_team")
        if (team.leader != leader.uuid) return ImmersiveQuests.message("team.not_leader")
        val (setting, refusal) = settingChange(team, key, allowed)
        if (setting != null && refusal == null) teams.setAllowed(team.id, setting, allowed)
        return refusal
    }

    /** The setting named [key], or null if there is none; and why [owner] cannot turn it [allowed], or null if it can. */
    internal fun settingChange(owner: ClaimOwner, key: String, allowed: Boolean): Pair<ClaimSetting?, Component?> {
        val setting = ClaimSetting.of(key)
            ?: return null to ImmersiveQuests.message("team.unknown_claim_setting", key, ClaimSetting.entries.joinToString { it.key })
        val refusal = if ((setting in owner.allowed) == allowed) ImmersiveQuests.message("team.claim_setting_unchanged", setting.displayName(), state(allowed)) else null
        return setting to refusal
    }

    fun claim(): LiteralArgumentBuilder<CommandSourceStack> = Commands.literal("claim").executes { context ->
        val player = context.source.playerOrException
        val claim = Claim.at(player.level(), player.blockPosition())
        val team = Teams.of(player.server).of(player.uuid)
        val done = run(context, ImmersiveQuests.message("team.claimed", claim.x, claim.z)) { claim(it) }
        // A team without a base, usually at its first claim, gets one there
        val base = Teams.of(player.server).of(player.uuid)?.base
        if (done == 1 && team?.base == null && base != null) {
            context.source.sendSuccess({ ImmersiveQuests.message("team.base_set", base.describe()) }, false)
        }
        done
    }

    fun unclaim(): LiteralArgumentBuilder<CommandSourceStack> = Commands.literal("unclaim").executes { context ->
        val player = context.source.playerOrException
        val claim = Claim.at(player.level(), player.blockPosition())
        val before = Teams.of(player.server).of(player.uuid)?.base
        val done = run(context, ImmersiveQuests.message("team.unclaimed", claim.x, claim.z)) { unclaim(it, claim) }
        val after = Teams.of(player.server).of(player.uuid)?.base
        if (done == 1 && after != before) {
            val message = after?.let { ImmersiveQuests.message("team.base_set", it.describe()) } ?: ImmersiveQuests.message("team.base_removed")
            context.source.sendSuccess({ message }, false)
        }
        done
    }

    fun list(): LiteralArgumentBuilder<CommandSourceStack> = Commands.literal("claims").executes { context ->
        val source = context.source
        val team = Teams.of(source.server).of(source.playerOrException.uuid)
        if (team == null) {
            source.sendFailure(ImmersiveQuests.message("team.no_team"))
            return@executes 0
        }
        val claims = Claims.of(source.server).of(team.id)
        describe(claims, limit(source.server, team)).forEach { line -> source.sendSuccess({ line }, false) }
        claims.size
    }

    /**
     * `/immersivequests claims`, for operators. `bypass`: ignore every claim until they type it again or the server stops.
     * `free`: the chunk they stand in, whoever it belongs to. `dimension`: where teams can claim.
     */
    fun admin(): LiteralArgumentBuilder<CommandSourceStack> = Commands.literal("claims")
        .then(Commands.literal("bypass").executes { context ->
            val player = context.source.playerOrException
            val bypassing = ClaimProtection.toggleBypass(player.uuid)
            context.source.sendSuccess({ ImmersiveQuests.message(if (bypassing) "team.bypass_on" else "team.bypass_off") }, false)
            1
        })
        .then(Commands.literal("free").executes(::free))
        .then(
            Commands.literal("dimension").executes(::listClosed).then(
                Commands.argument(DIMENSION, DimensionArgument.dimension())
                    .then(Commands.literal(ON).executes { setClosed(it, close = false) })
                    .then(Commands.literal(OFF).executes { setClosed(it, close = true) })
            )
        )

    /** The chunk of the command, where a player stands or a data pack runs it. */
    internal fun chunkOf(source: CommandSourceStack): Claim = Claim.at(source.level, BlockPos.containing(source.position))

    /** Also for claims of a team lost with a damaged save. The team's members online are told. */
    private fun free(context: CommandContext<CommandSourceStack>): Int {
        val source = context.source
        val server = source.server
        val claim = chunkOf(source)
        val owner = Claims.of(server).owner(claim)
        if (owner == null) {
            source.sendFailure(ImmersiveQuests.message("claims.not_claimed"))
            return 0
        }
        val name = ownerName(Teams.of(server), Zones.of(server), owner)
        val team = Teams.of(server).byId(owner)
        if (team == null) Claims.of(server).unclaim(claim)
        else {
            free(server, team, claim)
            TeamCommands.tellMembers(server, team, ImmersiveQuests.message("claims.freed_by_operator", claim.x, claim.z, claim.dimension.toString()))
        }
        source.sendSuccess({ ImmersiveQuests.message("claims.freed", claim.x, claim.z, name) }, true)
        return 1
    }

    private fun listClosed(context: CommandContext<CommandSourceStack>): Int {
        val closed = Claims.of(context.source.server).closedDimensions
        val message = if (closed.isEmpty()) ImmersiveQuests.message("claims.dimensions_open")
            else ImmersiveQuests.message("claims.dimensions_closed", closed.joinToString())
        context.source.sendSuccess({ message }, false)
        return closed.size
    }

    private fun setClosed(context: CommandContext<CommandSourceStack>, close: Boolean): Int {
        val dimension = DimensionArgument.getDimension(context, DIMENSION).dimension().location()
        val key = if (close) "claims.dimension_off" else "claims.dimension_on"
        if (!Claims.of(context.source.server).setClosed(dimension, close)) {
            context.source.sendFailure(ImmersiveQuests.message("${key}_already", dimension.toString()))
            return 0
        }
        context.source.sendSuccess({ ImmersiveQuests.message(key, dimension.toString()) }, true)
        return 1
    }

    /** The team or zone with this id, or the id itself for a team lost with a damaged save. */
    internal fun ownerName(teams: Teams, zones: Zones, owner: UUID): Component =
        (teams.byId(owner) ?: zones.byId(owner))?.coloredName() ?: Component.literal(owner.toString())

    private fun run(context: CommandContext<CommandSourceStack>, success: Component, action: (ServerPlayer) -> Component?): Int {
        val refusal = action(context.source.playerOrException)
        if (refusal == null) context.source.sendSuccess({ success }, false) else context.source.sendFailure(refusal)
        return if (refusal == null) 1 else 0
    }

    /**
     * Claims the chunk the leader stands in for their team. A team without a base gets it where the leader stands:
     * they can move it with `/iqteams setbase`.
     */
    fun claim(leader: ServerPlayer): Component? {
        val server = leader.server
        val claims = Claims.of(server)
        val teams = Teams.of(server)
        val claim = Claim.at(leader.level(), leader.blockPosition())
        val limit = teams.of(leader.uuid)?.let { limit(server, it) } ?: 0
        val refusal = claimRefusal(teams, claims, Zones.of(server), leader.uuid, claim, limit)
        if (refusal == null) {
            val team = teams.of(leader.uuid)!!
            claims.claim(claim, team.id)
            if (team.base == null) teams.setBase(team.id, TeamCommands.baseAt(leader))
        }
        return refusal
    }

    /** Why this player cannot claim this chunk for their team, or null if they can. */
    internal fun claimRefusal(teams: Teams, claims: Claims, zones: Zones, leader: UUID, claim: Claim, limit: Int): Component? {
        val team = teams.of(leader) ?: return ImmersiveQuests.message("team.no_team")
        val owner = claims.owner(claim)
        return when {
            team.leader != leader -> ImmersiveQuests.message("team.not_leader")
            owner == team.id -> ImmersiveQuests.message("team.already_claimed")
            owner != null && zones.byId(owner) != null -> ImmersiveQuests.message("zone.protected", ownerName(teams, zones, owner))
            owner != null -> ImmersiveQuests.message("team.claimed_by", ownerName(teams, zones, owner))
            claim.dimension in claims.closedDimensions -> ImmersiveQuests.message("claims.dimension_refused")
            claims.of(team.id).size >= limit -> ImmersiveQuests.message("team.claim_limit", limit, team.members.size)
            else -> null
        }
    }

    /** Frees one of the chunks of the leader's team, wherever it is. A base in that chunk goes to another claim, see [baseAfterUnclaim]. */
    fun unclaim(leader: ServerPlayer, claim: Claim): Component? {
        val server = leader.server
        val teams = Teams.of(server)
        val claims = Claims.of(server)
        val refusal = unclaimRefusal(teams, claims, leader.uuid, claim)
        if (refusal == null) free(server, teams.of(leader.uuid)!!, claim)
        return refusal
    }

    private fun free(server: MinecraftServer, team: Team, claim: Claim) {
        val claims = Claims.of(server)
        claims.unclaim(claim)
        Teams.of(server).setBase(team.id, baseAfterUnclaim(team.base, claim, claims.of(team.id)) { centre(server, it) })
    }

    /**
     * Where the base goes when [freed] is no longer claimed: it stays unless it was in that chunk.
     * Then it goes to the oldest claim [left], given by [centre], or the team has none until its next claim.
     */
    internal fun baseAfterUnclaim(base: Base?, freed: Claim, left: List<Claim>, centre: (Claim) -> Base?): Base? =
        if (base?.chunk != freed) base else left.firstNotNullOfOrNull(centre)

    /** The middle of the chunk, on its highest block. Null if its dimension no longer exists. */
    private fun centre(server: MinecraftServer, claim: Claim): Base? {
        val level = server.getLevel(ResourceKey.create(Registries.DIMENSION, claim.dimension)) ?: return null
        val x = claim.blockX + 8
        val z = claim.blockZ + 8
        return Base(claim.dimension, x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z)
    }

    internal fun unclaimRefusal(teams: Teams, claims: Claims, leader: UUID, claim: Claim): Component? {
        val team = teams.of(leader) ?: return ImmersiveQuests.message("team.no_team")
        return when {
            team.leader != leader -> ImmersiveQuests.message("team.not_leader")
            claims.owner(claim) != team.id -> ImmersiveQuests.message("team.not_claimed")
            else -> null
        }
    }

    /** How many chunks the team can claim: the `immersiveQuestsClaimsPerMember` game rule for each member. */
    fun limit(server: MinecraftServer, team: Team): Int = server.gameRules.getInt(ClaimProtection.PER_MEMBER) * team.members.size

    /** A heading with the count and the limit, then one line per chunk, in the order they were claimed. */
    internal fun describe(claims: List<Claim>, limit: Int): List<Component> =
        if (claims.isEmpty()) listOf(ImmersiveQuests.message("team.claims_empty", limit))
        else listOf(ImmersiveQuests.message("team.claims_heading", claims.size, limit)) + claims.map {
            ImmersiveQuests.message("team.claims_entry", it.dimension.toString(), it.x, it.z, it.blockX, it.blockZ).withStyle(ChatFormatting.GRAY)
        }
}
