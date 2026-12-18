package immersivequests.model

/** What counts toward a task or step by itself. [pokemon] is written like in Cobblemon's /givepokemon: `type=water`. */
data class Goal(val kind: Kind, val pokemon: String) {
    enum class Kind { CATCH, DEFEAT, EVOLVE }
}
