package immersivequests.goal

import immersivequests.ImmersiveQuests
import immersivequests.model.Quest
import net.minecraft.network.chat.Component

/** The short line above the hotbar that tells the player about their progress. */
object Announcements {
    // The same as the Quest Interface. Not taken from its screen, which a server cannot load
    private const val TEXT = 0xFFFFFF
    private const val DONE_TEXT = 0x55F450

    /** A task or step whose count is now [count]: its counter while counting, its text in green once done. Null if the quest has no such name. */
    fun counted(quest: Quest, name: String, count: Int): Component? {
        val objective = quest.objectives.find { it.id == name } ?: return null
        return when {
            count >= objective.count -> objective.text.copy().withColor(DONE_TEXT)
            else -> ImmersiveQuests.message("announce.count", objective.text, count, objective.count).withColor(TEXT)
        }
    }

    fun completed(quest: Quest): Component = ImmersiveQuests.message("announce.quest_completed", quest.title)
}
