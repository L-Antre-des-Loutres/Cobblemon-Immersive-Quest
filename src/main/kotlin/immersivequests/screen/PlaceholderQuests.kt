package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.model.Chapter
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import net.minecraft.network.chat.Component

/** Temporary content, until the server sends its quests. */
object PlaceholderQuests {
    private val chapters = (1..3).map { Chapter(ImmersiveQuests.id("chapter_$it"), Component.literal("Chapter $it"), it) }

    private val quests = chapters.flatMap { chapter ->
        (1..4).map {
            val text = "Placeholder text. ".repeat(it * 4).trim()
            Quest(
                ImmersiveQuests.id("${chapter.id.path}/quest_$it"),
                Component.literal("Quest ${chapter.order}-$it"),
                Component.literal(text),
                chapter.id,
                it,
            )
        }
    }

    val library = QuestLibrary(chapters, quests, emptyList())
}
