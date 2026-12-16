package immersivequests.model

import immersivequests.ImmersiveQuests
import net.minecraft.network.chat.MutableComponent
import net.minecraft.resources.ResourceLocation

class QuestLibrary(
    val chapters: List<Chapter>,
    val quests: List<Quest>,
    val problems: List<LoadProblem>)
{
    /** The quests in the order they are played. */
    val story: List<Quest> get() = chapters.flatMap { questsIn(it.id) }

    fun questsIn(chapter: ResourceLocation): List<Quest> = quests.filter { it.chapter == chapter }

    /** The first unlocked quest of the story that is not completed, or null if there is none. */
    fun activeQuest(completed: Set<ResourceLocation>): Quest? =
        chapters.firstNotNullOfOrNull { activeQuestIn(it.id, completed) }

    fun activeQuestIn(chapter: ResourceLocation, completed: Set<ResourceLocation>): Quest? =
        questsIn(chapter).find { !it.locked && it.id !in completed }

    /** Unlocked for a player who completed these quests, and not completed yet. */
    fun isAvailable(quest: ResourceLocation, completed: Set<ResourceLocation>): Boolean =
        quest !in completed && visibleTo(completed).quests.any { it.id == quest && !it.locked }

    /** What a player sees after completing these quests. The first quest of the first chapter is always unlocked. */
    fun visibleTo(completed: Set<ResourceLocation>): QuestLibrary {
        val visibleChapters = mutableListOf<Chapter>()
        val visibleQuests = mutableListOf<Quest>()

        var previousChapterDone = true
        chapters.forEach { chapter ->
            val quests = questsIn(chapter.id)
            // Progress keeps it unlocked, even if quests are added before it later
            val unlocked = previousChapterDone || quests.any { it.id in completed }
            previousChapterDone = unlocked && quests.all { it.id in completed }
            (if (unlocked) chapter else chapter.lock())?.let(visibleChapters::add)
            if (!unlocked) return@forEach

            var previousQuestDone = true
            quests.forEach { quest ->
                val done = quest.id in completed
                (if (previousQuestDone || done) quest else quest.lock())?.let(visibleQuests::add)
                previousQuestDone = done
            }
        }
        return QuestLibrary(visibleChapters, visibleQuests, emptyList())
    }

    fun severalStoriesWarning(): MutableComponent? {
        val packs = chapters.map { it.id.namespace }.distinct().sorted()
        if (packs.size < 2) return null

        return ImmersiveQuests.message("warning.several_stories", packs.joinToString())
    }
}
