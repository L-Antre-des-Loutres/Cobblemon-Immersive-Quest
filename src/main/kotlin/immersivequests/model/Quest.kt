package immersivequests.model

import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation

data class Quest(
    val id: ResourceLocation,
    val title: Component,
    val text: Component,
    /** Null for a side quest, which is not part of the story. */
    val chapter: ResourceLocation?,
    val order: Int,
    val whenLocked: WhenLocked = WhenLocked.HIDDEN,
    val locked: Boolean = false,
    /** Whether the player can abandon this side quest after accepting it. */
    val canAbandon: Boolean = true,
    /** Can be done at any point of the quest. */
    val tasks: List<Objective> = emptyList(),
    /** Each one waits for the steps before it. */
    val steps: List<Objective> = emptyList(),
    val completeAt: CompleteAt = CompleteAt.LAST_STEP,
) {
    val objectives: List<Objective> get() = tasks + steps

    /** What a player sees before unlocking it, without the story, or null if nothing. */
    fun lock(): Quest? = when (whenLocked) {
        WhenLocked.TITLE -> copy(text = Component.empty(), tasks = emptyList(), steps = emptyList(), locked = true)
        WhenLocked.UNKNOWN -> copy(
            id = WhenLocked.UNKNOWN_ID,
            title = WhenLocked.UNKNOWN_TITLE,
            text = Component.empty(),
            tasks = emptyList(),
            steps = emptyList(),
            locked = true,
        )
        WhenLocked.HIDDEN -> null
    }
}
