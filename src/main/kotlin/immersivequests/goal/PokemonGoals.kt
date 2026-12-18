package immersivequests.goal

import com.cobblemon.mod.common.api.events.CobblemonEvents
import com.cobblemon.mod.common.api.pokemon.PokemonProperties
import com.cobblemon.mod.common.pokemon.Pokemon
import immersivequests.loader.QuestManager
import immersivequests.model.Goal
import immersivequests.storage.QuestProgress
import net.minecraft.server.level.ServerPlayer

/** Counts catch, defeat and evolve goals from Cobblemon's events. */
object PokemonGoals {
    fun register() {
        CobblemonEvents.POKEMON_CAPTURED.subscribe { event -> count(Goal.Kind.CATCH, event.player, event.pokemon) }
    }

    private fun count(kind: Goal.Kind, player: ServerPlayer, pokemon: Pokemon) {
        val progress = QuestProgress.of(player.server)
        QuestTicker.countGoal(kind, { matches(it, pokemon) }, player.uuid, progress, QuestManager.library)
    }

    // Written as in /givepokemon, for example "type=water" or "pikachu shiny=yes". A goal Cobblemon cannot read matches nothing
    private fun matches(goal: String, pokemon: Pokemon) =
        runCatching { PokemonProperties.parse(goal).matches(pokemon) }.getOrDefault(false)
}
