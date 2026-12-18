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
    /** Whether a team works on this side quest together: accepted, counted and completed for every member. */
    val shared: Boolean = false,
    /** Can be done at any point of the quest. */
    val tasks: List<Objective> = emptyList(),
    /** Each one waits for the steps before it. */
    val steps: List<Objective> = emptyList(),
    val completeAt: CompleteAt = CompleteAt.LAST_STEP,
) {
    val objectives: List<Objective> get() = tasks + steps

    /** [counts] are the player's counts in this quest, by name. */
    fun isDone(objective: Objective, counts: Map<String, Int>): Boolean = (counts[objective.id] ?: 0) >= objective.count

    /** The first step not done yet, the only one that can be worked on. Null once every step is done. */
    fun currentStep(counts: Map<String, Int>): Objective? = steps.firstOrNull { !isDone(it, counts) }

    /** Every task and step is done. Counts of names that are no longer in the file do not matter. */
    fun isFinished(counts: Map<String, Int>): Boolean = objectives.all { isDone(it, counts) }

    /** Tasks are never waiting. A [completed] quest shows everything done, since its counts are cleared. */
    fun stateOf(objective: Objective, counts: Map<String, Int>, completed: Boolean): ObjectiveState = when {
        completed || isDone(objective, counts) -> ObjectiveState.DONE
        objective in tasks || objective == currentStep(counts) -> ObjectiveState.CURRENT
        else -> ObjectiveState.WAITING
    }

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
