package immersivequests.model

import immersivequests.ImmersiveQuests
import net.minecraft.network.chat.Component
import java.util.UUID

/**
 * A team of players. Its [id] never changes, so other parts of the mod can refer to it even after a rename.
 * [members] are in the order they joined and include the [leader].
 * [invited] are the players invited by the leader who have not answered yet, in the order they were invited. None of them has a team.
 * Without an [emblem], the team shows its leader's head.
 */
data class Team(
    val id: UUID,
    val name: String,
    val leader: UUID,
    val members: List<UUID>,
    val invited: List<UUID> = emptyList(),
    val emblem: Emblem? = null,
) {
    companion object {
        const val MAX_NAME_LENGTH = 24

        // Besides letters, accents included, and digits
        private val SYMBOLS = setOf(' ', '-', '_', '\'')

        /** Why this name cannot be used, or null if it can. Does not check whether another team already has it. */
        fun nameRefusal(name: String): Component? = when {
            name.isBlank() -> ImmersiveQuests.message("team.empty_name")
            name.length > MAX_NAME_LENGTH -> ImmersiveQuests.message("team.name_too_long", MAX_NAME_LENGTH)
            name.any { !it.isLetterOrDigit() && it !in SYMBOLS } -> ImmersiveQuests.message("team.invalid_name_characters")
            name != name.trim() || "  " in name -> ImmersiveQuests.message("team.invalid_name_spaces")
            else -> null
        }
    }
}
