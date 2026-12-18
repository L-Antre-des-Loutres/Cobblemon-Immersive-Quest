package immersivequests.script

import immersivequests.ImmersiveQuests
import immersivequests.model.LoadProblem
import immersivequests.model.Quest
import net.minecraft.resources.ResourceLocation

/** Finds mistyped quest actions and quest IDs, and story quests used as side quests, in Cobblemon's dialogue files, before a player reaches them. */
object DialogueCheck {
    // The name of an action, then its quest ID and its second text, such as a task or step name, if they are written out
    private val ACTION =
        Regex("""player\.(immersivequests_\w+)(?:\s*\(\s*'([^']*)'(?:\s*,\s*'([^']*)')?)?""", RegexOption.IGNORE_CASE)

    fun findProblems(dialogues: Map<ResourceLocation, String>, quests: List<Quest>): List<LoadProblem> {
        val questsById = quests.associateBy { it.id.toString() }
        return dialogues.flatMap { (file, text) ->
            ACTION.findAll(text).mapNotNull { match ->
                val name = match.groupValues[1]
                val quest = match.groups[2]?.value
                val step = match.groups[3]?.value
                when {
                    name.lowercase() == "immersivequests_tick" && step != null &&
                        questsById[quest]?.objectives?.none { it.id == step } == true ->
                        LoadProblem(file, ImmersiveQuests.message("problem.unknown_name", step, quest.orEmpty()))
                    // Cobblemon ignores capital letters in names, but not in quest IDs
                    name.lowercase() !in QuestFunctions.names -> LoadProblem(file, ImmersiveQuests.message("problem.unknown_action", name))
                    quest != null && quest !in questsById -> LoadProblem(file, ImmersiveQuests.message("problem.unknown_quest", quest))
                    name.lowercase() in QuestFunctions.sideQuestNames && questsById[quest]?.chapter != null ->
                        LoadProblem(file, ImmersiveQuests.message("problem.not_a_side_quest", name, quest.orEmpty()))
                    else -> null
                }
            }.distinct()
        }
    }
}
