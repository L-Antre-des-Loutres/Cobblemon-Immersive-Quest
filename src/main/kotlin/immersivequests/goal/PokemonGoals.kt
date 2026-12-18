package immersivequests.goal

import com.cobblemon.mod.common.api.events.CobblemonEvents
import com.cobblemon.mod.common.api.pokemon.PokemonProperties
import com.cobblemon.mod.common.battles.actor.PlayerBattleActor
import com.cobblemon.mod.common.pokemon.Pokemon
import immersivequests.loader.QuestManager
import immersivequests.model.Goal
import immersivequests.storage.QuestProgress
import net.minecraft.server.level.ServerPlayer

/** Counts catch, ko, defeat and evolve goals from Cobblemon's events. */
object PokemonGoals {
    fun register() {
        CobblemonEvents.POKEMON_CAPTURED.subscribe { event -> count(Goal.Kind.CATCH, event.player, event.pokemon) }
        // Only battles a player wins. Each player on the winning side counts each Pokémon of the losing side
        CobblemonEvents.BATTLE_VICTORY.subscribe { event ->
            val beaten = event.losers.flatMap { it.pokemonList }.map { it.originalPokemon }
            event.winners.filterIsInstance<PlayerBattleActor>().forEach { actor ->
                val player = actor.entity ?: return@forEach
                beaten.forEach { pokemon ->
                    count(Goal.Kind.DEFEAT, player, pokemon)
                    // Not when the battle ended with a capture
                    if (!event.wasWildCapture) count(Goal.Kind.KO, player, pokemon)
                }
            }
        }
        // Matched against what the Pokémon evolved into, for the player who owns it
        CobblemonEvents.EVOLUTION_COMPLETE.subscribe { event ->
            val owner = event.pokemon.getOwnerPlayer() ?: return@subscribe
            count(Goal.Kind.EVOLVE, owner, event.pokemon)
        }
    }

    private fun count(kind: Goal.Kind, player: ServerPlayer, pokemon: Pokemon) {
        val progress = QuestProgress.of(player.server)
        QuestTicker.countGoal(kind, { matches(it, pokemon) }, player.uuid, progress, QuestManager.library)
    }

    // Written as in /givepokemon, for example "type=water" or "pikachu shiny=yes". A goal Cobblemon cannot read matches nothing
    private fun matches(goal: String, pokemon: Pokemon) =
        runCatching { PokemonProperties.parse(goal).matches(pokemon) }.getOrDefault(false)
}
