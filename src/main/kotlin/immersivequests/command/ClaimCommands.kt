package immersivequests.command

import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import immersivequests.ImmersiveQuests
import immersivequests.fabric.ClaimProtection
import immersivequests.model.Claim
import immersivequests.model.Team
import immersivequests.storage.Claims
import immersivequests.storage.Teams
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.util.UUID

/**
 * `/iqteams claim`, `unclaim` and `claims`: the chunks a team protects. Only the leader claims and frees them, any member lists them.
 * The public functions are also used by the tablet. They return why nothing was done, or null.
 */
object ClaimCommands {
    fun claim(): LiteralArgumentBuilder<CommandSourceStack> = Commands.literal("claim").executes { context ->
        val player = context.source.playerOrException
        val claim = Claim.at(player.level(), player.blockPosition())
        run(context, ImmersiveQuests.message("team.claimed", claim.x, claim.z)) { claim(it) }
    }

    fun unclaim(): LiteralArgumentBuilder<CommandSourceStack> = Commands.literal("unclaim").executes { context ->
        val player = context.source.playerOrException
        val claim = Claim.at(player.level(), player.blockPosition())
        run(context, ImmersiveQuests.message("team.unclaimed", claim.x, claim.z)) { unclaim(it, claim) }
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

    /** `/immersivequests claims bypass`, for operators: ignore every claim until they type it again or the server stops. */
    fun bypass(): LiteralArgumentBuilder<CommandSourceStack> = Commands.literal("claims").then(Commands.literal("bypass").executes { context ->
        val player = context.source.playerOrException
        val bypassing = ClaimProtection.toggleBypass(player.uuid)
        context.source.sendSuccess({ ImmersiveQuests.message(if (bypassing) "team.bypass_on" else "team.bypass_off") }, false)
        1
    })

    private fun run(context: CommandContext<CommandSourceStack>, success: Component, action: (ServerPlayer) -> Component?): Int {
        val refusal = action(context.source.playerOrException)
        if (refusal == null) context.source.sendSuccess({ success }, false) else context.source.sendFailure(refusal)
        return if (refusal == null) 1 else 0
    }

    /** Claims the chunk the leader stands in for their team. */
    fun claim(leader: ServerPlayer): Component? {
        val server = leader.server
        val claims = Claims.of(server)
        val teams = Teams.of(server)
        val claim = Claim.at(leader.level(), leader.blockPosition())
        val limit = teams.of(leader.uuid)?.let { limit(server, it) } ?: 0
        val refusal = claimRefusal(teams, claims, leader.uuid, claim, limit)
        if (refusal == null) claims.claim(claim, teams.of(leader.uuid)!!.id)
        return refusal
    }

    /** Why this player cannot claim this chunk for their team, or null if they can. */
    internal fun claimRefusal(teams: Teams, claims: Claims, leader: UUID, claim: Claim, limit: Int): Component? {
        val team = teams.of(leader) ?: return ImmersiveQuests.message("team.no_team")
        val owner = claims.owner(claim)
        return when {
            team.leader != leader -> ImmersiveQuests.message("team.not_leader")
            owner == team.id -> ImmersiveQuests.message("team.already_claimed")
            owner != null -> ImmersiveQuests.message("team.claimed_by", teams.byId(owner)?.coloredName() ?: Component.literal(owner.toString()))
            claims.of(team.id).size >= limit -> ImmersiveQuests.message("team.claim_limit", limit, team.members.size)
            else -> null
        }
    }

    /** Frees one of the chunks of the leader's team, wherever it is. */
    fun unclaim(leader: ServerPlayer, claim: Claim): Component? {
        val teams = Teams.of(leader.server)
        val claims = Claims.of(leader.server)
        val refusal = unclaimRefusal(teams, claims, leader.uuid, claim)
        if (refusal == null) claims.unclaim(claim)
        return refusal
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
