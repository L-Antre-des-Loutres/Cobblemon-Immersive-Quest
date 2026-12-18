package immersivequests.goal

import immersivequests.model.CompleteAt
import immersivequests.model.Goal
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import immersivequests.storage.QuestProgress
import java.util.UUID

/** The rules for counting tasks and steps, the same for commands, conversations and Cobblemon events. */
object QuestTicker {
    enum class Result { TICKED, UNKNOWN_NAME, ALREADY_COMPLETED, NOT_WORKABLE, NOT_CURRENT, ALREADY_DONE }

    /** A story quest that is unlocked, or a side quest that is accepted, and not completed. */
    fun canWorkOn(quest: Quest, player: UUID, progress: QuestProgress, library: QuestLibrary): Boolean {
        val completed = progress.completedBy(player)
        if (quest.id in completed) return false
        return if (quest.chapter == null) quest.id in progress.acceptedBy(player) else library.isAvailable(quest.id, completed)
    }

    /** Adds [amount] to the task or step called [name]. [force] also ticks a quest that cannot be worked on, or a later step. */
    fun tick(quest: Quest, name: String, amount: Int, force: Boolean, player: UUID, progress: QuestProgress, library: QuestLibrary): Result {
        val objective = quest.objectives.find { it.id == name } ?: return Result.UNKNOWN_NAME
        if (quest.id in progress.completedBy(player)) return Result.ALREADY_COMPLETED
        val counts = progress.countsOf(player, quest.id)
        if (quest.isDone(objective, counts)) return Result.ALREADY_DONE
        if (!force && !canWorkOn(quest, player, progress, library)) return Result.NOT_WORKABLE
        if (!force && objective in quest.steps && objective != quest.currentStep(counts)) return Result.NOT_CURRENT

        progress.add(player, quest.id, name, amount, objective.count)
        completeIfFinished(quest, player, progress)
        return Result.TICKED
    }

    /**
     * Adds 1 to every task not done yet and every current step whose goal is of this [kind] and [matches] its Pokémon,
     * in every quest the player can work on.
     */
    fun countGoal(kind: Goal.Kind, matches: (String) -> Boolean, player: UUID, progress: QuestProgress, library: QuestLibrary) {
        library.quests.filter { canWorkOn(it, player, progress, library) }.forEach { quest ->
            val counts = progress.countsOf(player, quest.id)
            val workable = quest.tasks.filter { !quest.isDone(it, counts) } + listOfNotNull(quest.currentStep(counts))
            val counted = workable.filter { objective ->
                val goal = objective.goal
                goal != null && goal.kind == kind && matches(goal.pokemon)
            }
            counted.forEach { progress.add(player, quest.id, it.id, 1, it.count) }
            if (counted.isNotEmpty()) completeIfFinished(quest, player, progress)
        }
    }

    /** A quest that ends at its last step is completed once every task and step is done. */
    fun completeIfFinished(quest: Quest, player: UUID, progress: QuestProgress) {
        if (quest.completeAt == CompleteAt.LAST_STEP && quest.objectives.isNotEmpty() && quest.isFinished(progress.countsOf(player, quest.id))) {
            progress.complete(player, quest.id)
        }
    }
}
