package immersivequests.model

import immersivequests.TestMinecraft
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class QuestLibraryTest {
    @Test
    fun `new player can only start the first quest`() {
        val library = library(
            listOf(chapter("one"), chapter("two")),
            listOf(quest("a", "one"), quest("b", "one"), quest("c", "two")),
        )

        assertEquals(listOf("one"), chapters(library))
        assertEquals(listOf("a"), quests(library))
    }

    @Test
    fun `completing a quest unlocks the next one`() {
        val library = library(listOf(chapter("one")), listOf(quest("a", "one"), quest("b", "one"), quest("c", "one")))

        assertEquals(listOf("a", "b"), quests(library, "a"))
    }

    @Test
    fun `completing a chapter unlocks the next one`() {
        val library = library(
            listOf(chapter("one"), chapter("two")),
            listOf(quest("a", "one"), quest("b", "one"), quest("c", "two"), quest("d", "two")),
        )

        assertEquals(listOf("one"), chapters(library, "a"))
        assertEquals(listOf("one", "two"), chapters(library, "a", "b"))
        assertEquals(listOf("a", "b", "c"), quests(library, "a", "b"))
    }

    @Test
    fun `locked chapter without quests does not unlock the next one`() {
        val library = library(listOf(chapter("one"), chapter("empty"), chapter("three")), listOf(quest("a", "one")))

        assertEquals(listOf("one"), chapters(library))
        assertEquals(listOf("one", "empty", "three"), chapters(library, "a"))
    }

    @Test
    fun `locked quest can show its title but not its story`() {
        val library = library(listOf(chapter("one")), listOf(quest("a", "one"), quest("b", "one", WhenLocked.TITLE).copy(steps = listOf(Objective("step", Component.literal("Step"))))))

        val (first, locked) = library.visibleTo(emptySet()).quests
        assertFalse(first.locked)
        assertTrue(locked.locked)
        assertEquals("b", locked.title.string)
        assertEquals("", locked.text.string)
        assertTrue(locked.objectives.isEmpty())
    }

    @Test
    fun `unknown chapters and quests reveal nothing`() {
        val library = library(
            listOf(chapter("one"), chapter("secret", WhenLocked.UNKNOWN)),
            listOf(quest("a", "one"), quest("surprise", "one", WhenLocked.UNKNOWN), quest("c", "secret", WhenLocked.TITLE)),
        )

        val visible = library.visibleTo(emptySet())

        val chapter = visible.chapters.last()
        assertTrue(chapter.locked)
        assertEquals("???", chapter.title.string)
        val quest = visible.quests.last()
        assertTrue(quest.locked)
        assertEquals("???", quest.title.string)
        assertFalse("secret" in visible.chapters.toString())
        assertFalse("surprise" in visible.quests.toString())
        // Quests of a locked chapter are never sent
        assertEquals(2, visible.quests.size)
    }

    @Test
    fun `completed quests stay visible when one is added before them`() {
        val library = library(
            listOf(chapter("one"), chapter("two")),
            listOf(quest("new", "one"), quest("newer", "one"), quest("a", "one"), quest("b", "two"), quest("c", "two")),
        )

        assertEquals(listOf("one", "two"), chapters(library, "a", "b"))
        assertEquals(listOf("new", "a", "b", "c"), quests(library, "a", "b"))
    }

    @Test
    fun `active quest is the first one left to complete`() {
        val library = library(
            listOf(chapter("one"), chapter("empty"), chapter("three")),
            // Not in story order, like quests sorted by "order" across chapters
            listOf(quest("c", "three"), quest("a", "one"), quest("b", "one", WhenLocked.TITLE)),
        )

        assertEquals("a", activeQuest(library))
        assertEquals("b", activeQuest(library, "a"))
        assertEquals("c", activeQuest(library, "a", "b"))
        assertNull(activeQuest(library, "a", "b", "c"))
    }

    @Test
    fun `visible quest is not available while locked or once completed`() {
        val library = library(listOf(chapter("one")), listOf(quest("a", "one"), quest("b", "one", WhenLocked.TITLE)))

        assertTrue(library.isAvailable(id("a"), emptySet()))
        assertFalse(library.isAvailable(id("b"), emptySet()))
        assertFalse(library.isAvailable(id("a"), setOf(id("a"))))
        assertTrue(library.isAvailable(id("b"), setOf(id("a"))))
    }

    @Test
    fun `finished chapter has no active quest`() {
        val library = library(listOf(chapter("one"), chapter("two")), listOf(quest("a", "one"), quest("b", "two")))

        assertNull(library.activeQuestIn(id("one"), setOf(id("a"))))
        assertEquals(id("b"), library.activeQuestIn(id("two"), setOf(id("a")))?.id)
    }

    @Test
    fun `chapter is completed once all its quests are`() {
        val library = library(
            listOf(chapter("one"), chapter("empty"), chapter("three", WhenLocked.TITLE)),
            listOf(quest("a", "one"), quest("b", "one"), quest("c", "three")),
        )

        assertEquals(emptyList<String>(), completedChapters(library))
        // The player does not receive every quest of a chapter in progress
        assertEquals(emptyList<String>(), completedChapters(library, "a"))
        assertEquals(listOf("one"), completedChapters(library, "a", "b"))
        assertEquals(listOf("one", "three"), completedChapters(library, "a", "b", "c"))
    }

    @Test
    fun `only an accepted side quest its creator allows can be abandoned`() {
        val kept = quest("kept", null).copy(canAbandon = false)
        val library = library(listOf(chapter("one")), listOf(quest("side", null), kept, quest("a", "one")))
        val accepted = ids("side", "kept", "a")

        assertTrue(library.isAbandonable(id("side"), accepted))
        assertFalse(library.isAbandonable(id("side"), emptySet()))
        assertFalse(library.isAbandonable(id("kept"), accepted))
        assertFalse(library.isAbandonable(id("a"), accepted))
        assertFalse(library.isAbandonable(id("removed"), ids("removed")))
    }

    @Test
    fun `side quests stay out of the story`() {
        val library = library(listOf(chapter("one")), listOf(quest("side", null), quest("a", "one"), quest("b", "one")))

        assertEquals(listOf("a"), quests(library, "side"))
        assertEquals(listOf(id("a"), id("b")), library.story.map { it.id })
        assertTrue(library.isAvailable(id("side"), emptySet()))
        assertFalse(library.isAvailable(id("side"), setOf(id("side"))))
    }

    @Test
    fun `player receives accepted side quests, then completed ones, newest first`() {
        val library = library(
            listOf(chapter("one")),
            listOf(quest("s1", null), quest("s2", null), quest("s3", null), quest("s4", null), quest("a", "one"), quest("b", "one")),
        )

        // Completed quests also include the story, and quests whose datapack was removed
        val sent = library.sentTo(ids("s3", "removed", "s1"), ids("s2", "a", "s4"))

        assertEquals(listOf("s1", "s3", "s4", "s2"), sent.sideQuests.map { it.id.path })
        assertEquals(listOf("a", "b"), sent.story.map { it.id.path })
    }

    @Test
    fun `undiscovered side quests are never sent`() {
        val library = library(listOf(chapter("one")), listOf(quest("secret", null), quest("a", "one")))

        assertFalse("secret" in library.sentTo(emptySet(), emptySet()).quests.toString())
    }

    private fun activeQuest(library: QuestLibrary, vararg completed: String): String? {
        val ids = completed.map(::id).toSet()
        return library.visibleTo(ids).activeQuest(ids)?.id?.path
    }

    private fun completedChapters(library: QuestLibrary, vararg completed: String): List<String> {
        val ids = completed.map(::id).toSet()
        val visible = library.visibleTo(ids)
        return visible.chapters.filter { visible.isChapterCompleted(it.id, ids) }.map { it.id.path }
    }

    private fun chapters(library: QuestLibrary, vararg completed: String) =
        library.visibleTo(completed.map(::id).toSet()).chapters.map { it.id.path }

    private fun quests(library: QuestLibrary, vararg completed: String) =
        library.visibleTo(completed.map(::id).toSet()).quests.map { it.id.path }

    private fun library(chapters: List<Chapter>, quests: List<Quest>) = QuestLibrary(chapters, quests, emptyList())

    private fun chapter(name: String, whenLocked: WhenLocked = WhenLocked.HIDDEN) =
        Chapter(id(name), Component.literal(name), 0, whenLocked)

    private fun quest(name: String, chapter: String?, whenLocked: WhenLocked = WhenLocked.HIDDEN) =
        Quest(id(name), Component.literal(name), Component.literal("Story"), chapter?.let(::id), 0, whenLocked)

    private fun ids(vararg paths: String) = paths.map(::id).toSet()

    private fun id(path: String) = ResourceLocation.fromNamespaceAndPath("my_pack", path)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
