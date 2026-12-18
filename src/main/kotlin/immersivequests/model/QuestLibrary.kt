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

    val sideQuests: List<Quest> get() = quests.filter { it.chapter == null }

    /** The story in the order it is played, then the side quests. */
    val storyThenSide: List<Quest> get() = story + sideQuests

    /** Every datapack with a chapter, a quest or a problem. */
    val packs: List<String> get() =
        (chapters.map { it.id } + quests.map { it.id } + problems.map { it.file }).map { it.namespace }.distinct().sorted()

    /**
     * Only what this pack adds, with the chapters of other packs it adds quests to. Null means every pack or chapter.
     * [SIDE_QUESTS] as the chapter gives only the side quests; any other chapter leaves them out.
     * Keeps every problem of the pack, because a file that did not load may belong to any chapter.
     */
    fun from(pack: String?, chapter: String? = null): QuestLibrary {
        val packQuests = quests.filter { pack == null || it.id.namespace == pack }
        val onlySide = chapter == SIDE_QUESTS
        val packChapters = chapters.filter { candidate ->
            !onlySide && (pack == null || candidate.id.namespace == pack || packQuests.any { it.chapter == candidate.id }) &&
                (chapter == null || candidate.id.path == chapter)
        }
        return QuestLibrary(
            packChapters,
            packQuests.filter { quest -> if (quest.chapter == null) chapter == null || onlySide else packChapters.any { it.id == quest.chapter } },
            problems.filter { pack == null || it.file.namespace == pack },
        )
    }

    fun questsIn(chapter: ResourceLocation): List<Quest> = quests.filter { it.chapter == chapter }

    /** The first unlocked quest of the story that is not completed, or null if there is none. */
    fun activeQuest(completed: Set<ResourceLocation>): Quest? =
        chapters.firstNotNullOfOrNull { activeQuestIn(it.id, completed) }

    fun activeQuestIn(chapter: ResourceLocation, completed: Set<ResourceLocation>): Quest? =
        questsIn(chapter).find { !it.locked && it.id !in completed }

    /** A side quest the player accepted, and its creator lets players abandon. */
    fun isAbandonable(quest: ResourceLocation, accepted: Set<ResourceLocation>): Boolean =
        quest in accepted && sideQuests.any { it.id == quest && it.canAbandon }

    /** A chapter without quests cannot be completed. */
    fun isChapterCompleted(chapter: ResourceLocation, completed: Set<ResourceLocation>): Boolean =
        questsIn(chapter).let { quests -> quests.isNotEmpty() && quests.all { it.id in completed } }

    /** Unlocked for a player who completed these quests, and not completed yet. Side quests are always unlocked. */
    fun isAvailable(quest: ResourceLocation, completed: Set<ResourceLocation>): Boolean =
        quest !in completed && (sideQuests + visibleTo(completed).quests).any { it.id == quest && !it.locked }

    /** What a player sees of the story after completing these quests. The first quest of the first chapter is always unlocked. */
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

    /** What a player can know about: their part of the story, then the side quests they accepted and those they completed, newest first. */
    fun sentTo(accepted: Set<ResourceLocation>, completed: Set<ResourceLocation>): QuestLibrary {
        val story = visibleTo(completed)
        val side = (accepted.reversed() + completed.reversed()).mapNotNull { id -> sideQuests.find { it.id == id } }
        return QuestLibrary(story.chapters, story.quests + side, emptyList())
    }

    fun severalStoriesWarning(): MutableComponent? {
        val packs = chapters.map { it.id.namespace }.distinct().sorted()
        if (packs.size < 2) return null

        return ImmersiveQuests.message("warning.several_stories", packs.joinToString())
    }

    companion object {
        /** Chosen in place of a chapter, to get the side quests. */
        const val SIDE_QUESTS = "side_quests"
    }
}
