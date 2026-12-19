package immersivequests.fabric

import com.cobblemon.mod.common.entity.npc.NPCEntity
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity
import immersivequests.ImmersiveQuests
import immersivequests.model.Claim
import immersivequests.model.Team
import immersivequests.storage.Claims
import immersivequests.storage.Teams
import net.minecraft.ChatFormatting
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents
import net.fabricmc.fabric.api.event.player.AttackEntityCallback
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents
import net.fabricmc.fabric.api.event.player.UseBlockCallback
import net.fabricmc.fabric.api.event.player.UseEntityCallback
import net.fabricmc.fabric.api.event.player.UseItemCallback
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents
import net.minecraft.commands.Commands
import net.minecraft.core.BlockPos
import net.minecraft.core.SectionPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionResult
import net.minecraft.world.InteractionResultHolder
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.TraceableEntity
import net.minecraft.world.entity.monster.Enemy
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.projectile.Projectile
import net.minecraft.world.item.BucketItem
import net.minecraft.world.item.PlaceOnWaterBlockItem
import net.minecraft.world.level.GameRules
import net.minecraft.world.level.Level
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult
import java.util.UUID

/**
 * Keeps players out of other teams' claims: they cannot break or place blocks, use blocks such as chests, doors and buttons,
 * or hit and use animals and objects such as item frames. Pokémon, Cobblemon's NPCs, monsters and players are not protected.
 * Their arrows, tridents, snowballs and potions do not hurt those animals and objects either, nor act on the blocks they hit.
 * Pressure plates and tripwires ignore them, and they trample no farmland or turtle eggs, even on a mount.
 * Explosions break no block and hurt no entity there, players included, fire neither burns nor spreads,
 * water and lava never flow in or out of a claimed chunk, nor react across its border (obsidian, concrete, sponges),
 * and dispensers, pistons and redstone from elsewhere cannot act on another team's claim: see the mixins.
 * Players see whose land they enter above the hotbar.
 */
object ClaimProtection {
    /** How many chunks a team can claim for each of its members. */
    val PER_MEMBER: GameRules.Key<GameRules.IntegerValue> =
        GameRuleRegistry.register("immersiveQuestsClaimsPerMember", GameRules.Category.PLAYER, GameRuleFactory.createIntRule(16, 0))

    /** Operators who ignore claims. Not saved: it ends when the server stops. */
    private val bypassing = mutableSetOf<UUID>()

    /** The claim each player was last seen in, to tell them when they enter or leave a team's land. */
    private val lastSeen = mutableMapOf<UUID, Pair<Claim, UUID?>>()

    /** Returns whether the operator now ignores claims. */
    fun toggleBypass(player: UUID): Boolean = if (bypassing.remove(player)) false else bypassing.add(player)

    fun register() {
        PlayerBlockBreakEvents.BEFORE.register { level, player, pos, _, _ -> !stops(player, level, pos) }
        // Also placing a block, which can land in the next chunk
        UseBlockCallback.EVENT.register { player, level, _, hit ->
            if (stops(player, level, hit.blockPos) || stops(player, level, hit.blockPos.relative(hit.direction))) InteractionResult.FAIL
            else InteractionResult.PASS
        }
        // Buckets, lily pads and frogspawn aim at blocks or water without going through UseBlockCallback
        UseItemCallback.EVENT.register { player, level, hand ->
            val stack = player.getItemInHand(hand)
            val aims = stack.item is BucketItem || stack.item is PlaceOnWaterBlockItem
            val hit = if (aims) player.pick(player.blockInteractionRange(), 1f, true) as? BlockHitResult else null
            val stopped = hit != null && hit.type == HitResult.Type.BLOCK &&
                (stops(player, level, hit.blockPos) || stops(player, level, hit.blockPos.relative(hit.direction)))
            if (stopped) InteractionResultHolder.fail(stack) else InteractionResultHolder.pass(stack)
        }
        AttackEntityCallback.EVENT.register { player, level, _, entity, _ -> entityResult(player, level, entity) }
        UseEntityCallback.EVENT.register { player, level, _, entity, _ -> entityResult(player, level, entity) }

        ServerTickEvents.END_SERVER_TICK.register { server -> server.playerList.players.forEach(::announceLand) }
        ServerPlayConnectionEvents.DISCONNECT.register { handler, _ -> lastSeen.remove(handler.player.uuid) }
    }

    private fun entityResult(player: Player, level: Level, entity: Entity): InteractionResult =
        if (isProtected(entity) && stops(player, level, entity.blockPosition())) InteractionResult.FAIL else InteractionResult.PASS

    /** The animals and objects claims protect: not players, monsters, Pokémon or Cobblemon's NPCs. */
    private fun isProtected(entity: Entity) = entity !is Player && entity !is Enemy && entity !is PokemonEntity && entity !is NPCEntity

    /**
     * For the mixins: whether a claim keeps this damage from the entity, because a player who may not act there caused it,
     * with an arrow, a potion or by hand. Says so above their hotbar.
     */
    @JvmStatic
    fun shields(entity: Entity, source: DamageSource): Boolean {
        val player = source.entity as? ServerPlayer ?: return false
        return isProtected(entity) && stops(player, entity.level(), entity.blockPosition())
    }

    /**
     * For the mixins: whether a claim stops what this projectile does to the block at [pos], because a player who may not act
     * there threw or shot it. Says so above their hotbar when [tell] is true.
     */
    @JvmStatic
    fun stopsProjectile(projectile: Projectile, pos: BlockPos, tell: Boolean): Boolean {
        val player = projectile.owner as? ServerPlayer ?: return false
        return if (tell) stops(player, projectile.level(), pos) else blockingTeam(player, projectile.level(), pos) != null
    }

    /** Whether a claim stops this player here. Says so above their hotbar. Always false on the player's own game. */
    private fun stops(player: Player, level: Level, pos: BlockPos): Boolean {
        if (player !is ServerPlayer) return false
        val team = blockingTeam(player, level, pos) ?: return false
        player.displayClientMessage(ImmersiveQuests.message("team.protected", team.coloredName()), true)
        return true
    }

    /** The team whose claim stops this player here, or null if they can act. */
    private fun blockingTeam(player: ServerPlayer, level: Level, pos: BlockPos): Team? {
        if (player.uuid in bypassing && player.hasPermissions(Commands.LEVEL_GAMEMASTERS)) return null
        val team = ownerOf(level, pos) ?: return null
        return team.takeIf { player.uuid !in it.members }
    }

    private fun ownerOf(level: Level, pos: BlockPos): Team? {
        val server = (level as? ServerLevel)?.server ?: return null
        val owner = Claims.of(server).owner(Claim.at(level, pos)) ?: return null
        // Claims of a team lost with a damaged save protect nothing
        return Teams.of(server).byId(owner)
    }

    /** For the mixins: whether a team protects this block, and the entities in it, from explosions and fire. */
    @JvmStatic
    fun isClaimed(level: Level, pos: BlockPos): Boolean = ownerOf(level, pos) != null

    /**
     * For the mixins: whether water and lava can flow between these blocks. A claimed chunk keeps its liquids:
     * nothing flows in or out of it, even to another chunk of the same team.
     */
    @JvmStatic
    fun canFlow(level: Level, from: BlockPos, to: BlockPos): Boolean =
        // Most flows stay in their chunk: no need to look up the claims
        sameChunk(from, to) || (ownerOf(level, from) == null && ownerOf(level, to) == null)

    /**
     * For the mixins: whether a dispenser or piston at [source] can act on [target]. Another team's claim is out of reach;
     * the wilderness and the chunks of the team that owns [source] are not.
     */
    @JvmStatic
    fun canReach(level: Level, source: BlockPos, target: BlockPos): Boolean {
        if (sameChunk(source, target)) return true
        val owner = ownerOf(level, target) ?: return true
        return owner.id == ownerOf(level, source)?.id
    }

    /**
     * For the mixins: whether a player who may not act at [pos] is behind this entity: the player, the owner of a projectile
     * or a thrown item, or the rider of a mount or minecart. Says nothing, as plates and tripwires check it every tick.
     */
    @JvmStatic
    fun isOutsider(entity: Entity, pos: BlockPos): Boolean {
        val player = playerBehind(entity) ?: return false
        return blockingTeam(player, entity.level(), pos) != null
    }

    /** Without building claims: redstone asks this very often. */
    private fun sameChunk(a: BlockPos, b: BlockPos) =
        SectionPos.blockToSectionCoord(a.x) == SectionPos.blockToSectionCoord(b.x) && SectionPos.blockToSectionCoord(a.z) == SectionPos.blockToSectionCoord(b.z)

    private fun playerBehind(entity: Entity): ServerPlayer? =
        entity as? ServerPlayer
            ?: (entity as? TraceableEntity)?.owner as? ServerPlayer
            ?: entity.passengers.firstNotNullOfOrNull { it as? ServerPlayer }

    /** "Red Rockets" above the hotbar when the player enters a team's land, "Wilderness" when they leave it. */
    private fun announceLand(player: ServerPlayer) {
        val claim = Claim.at(player.level(), player.blockPosition())
        val last = lastSeen[player.uuid]
        if (last?.first == claim) return
        val team = ownerOf(player.level(), player.blockPosition())
        lastSeen[player.uuid] = claim to team?.id
        // Nothing when the player comes online
        if (last == null || last.second == team?.id) return
        val message = if (team == null) ImmersiveQuests.message("team.wilderness").withStyle(ChatFormatting.DARK_GREEN)
            else ImmersiveQuests.message("team.entering", team.coloredName())
        player.displayClientMessage(message, true)
    }
}
