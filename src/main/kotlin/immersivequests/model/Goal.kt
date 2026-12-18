package immersivequests.model

/** What counts toward a task or step by itself. [pokemon] is written like in Cobblemon's /givepokemon: `type=water`. */
data class Goal(val kind: Kind, val pokemon: String) {
    /** [KO]: beaten in a battle the player won, not caught. [DEFEAT]: beaten or caught in a battle the player won. */
    enum class Kind { CATCH, KO, DEFEAT, EVOLVE }
}
