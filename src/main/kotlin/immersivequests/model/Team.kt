package immersivequests.model

import immersivequests.ImmersiveQuests
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import java.util.UUID

/**
 * A team of players. Its [id] never changes, so other parts of the mod can refer to it even after a rename.
 * [members] are in the order they joined and include the [leader].
 * [invited] are the players invited by the leader who have not answered yet, in the order they were invited. None of them has a team.
 * Without an [emblem], the team shows its leader's head. [color] is RGB, like 0xFF8800, or null for none.
 * Every player can see its [base] in the directory.
 * Players outside the team can do what [allowed] says in its claims, and nothing else.
 */
data class Team(
    override val id: UUID,
    val name: String,
    val leader: UUID,
    val members: List<UUID>,
    val invited: List<UUID> = emptyList(),
    val emblem: Emblem? = null,
    val color: Int? = null,
    val base: Base? = null,
    override val allowed: Set<ClaimSetting> = emptySet(),
) : ClaimOwner {
    /** The name in the team's colour, if it has one. */
    override fun coloredName(): MutableComponent = Component.literal(name).let { if (color == null) it else it.withColor(color) }

    override fun isHome(player: UUID) = player in members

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

        /** `#FF8800` or `FF8800`, any case. Null if it is not a colour. */
        fun parseColor(text: String): Int? = text.removePrefix("#").takeIf { it.length == 6 }?.toIntOrNull(16)

        /** Like `#FF8800`. */
        fun formatColor(color: Int): String = "#%06X".format(color and 0xFFFFFF)

        /** The colour written in itself. */
        fun colorSample(color: Int): MutableComponent = Component.literal(formatColor(color)).withColor(color)
    }
}
