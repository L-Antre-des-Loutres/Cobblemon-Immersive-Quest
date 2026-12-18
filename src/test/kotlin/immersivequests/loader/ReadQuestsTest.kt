package immersivequests.loader

import immersivequests.TestMinecraft
import immersivequests.model.QuestLibrary
import immersivequests.model.WhenLocked
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class ReadQuestsTest {
    @Test
    fun `reads quest`() {
        val library = read(
            "my_pack:first_quest" to """
                {
                  "title": "Quest title",
                  "text": "Story text shown to the player.",
                  "chapter": "my_pack:chapter_1",
                  "order": 1
                }
            """,
        )

        val quest = library.quests.single()
        assertEquals(id("my_pack:first_quest"), quest.id)
        assertEquals("Quest title", quest.title.string)
        assertEquals("Story text shown to the player.", quest.text.string)
        assertEquals(id("my_pack:chapter_1"), quest.chapter)
        assertEquals(1, quest.order)
        assertTrue(library.problems.isEmpty())
    }

    @Test
    fun `sorts quests within chapter`() {
        val library = read(
            "my_pack:b" to quest(),
            "my_pack:a" to quest(),
            "my_pack:z" to quest(order = -1),
            "my_pack:elsewhere" to quest(chapter = "my_pack:chapter_2"),
        )

        val expected = listOf(id("my_pack:z"), id("my_pack:a"), id("my_pack:b"))
        assertEquals(expected, library.questsIn(id("my_pack:chapter_1")).map { it.id })
    }

    @Test
    fun `packs share a chapter`() {
        val library = read("my_pack:first_quest" to quest(), "other_pack:extra" to quest(order = 1))

        val expected = listOf(id("my_pack:first_quest"), id("other_pack:extra"))
        assertEquals(expected, library.questsIn(id("my_pack:chapter_1")).map { it.id })
    }

    @Test
    fun `reports missing fields`() {
        assertProblem("\"title\" is missing", """{"text": "T", "chapter": "my_pack:chapter_1"}""")
        assertProblem("\"text\" is missing", """{"title": "Q", "chapter": "my_pack:chapter_1"}""")
        assertProblem("\"chapter\" is missing", """{"title": "Q", "text": "T"}""")
    }

    @Test
    fun `reports bad text`() {
        assertProblem("\"text\" is not valid text", """{"title": "Q", "text": 5, "chapter": "my_pack:chapter_1"}""")
    }

    @Test
    fun `reports invalid chapter id`() {
        assertProblem("\"chapter\" is not a valid ID", quest(chapter = "My Chapter"))
        assertProblem("\"chapter\" is not a valid ID", """{"title": "Q", "text": "T", "chapter": 5}""")
    }

    @Test
    fun `reports unknown chapter`() {
        assertProblem("chapter \"my_pack:chapter_9\" does not exist", quest(chapter = "my_pack:chapter_9"))
    }

    @Test
    fun `forgotten pack name is visible`() {
        assertProblem("chapter \"minecraft:chapter_1\" does not exist", quest(chapter = "chapter_1"))
    }

    @Test
    fun `skips quest in broken chapter`() {
        val library = QuestLoader.load(
            mapOf(id("my_pack:chapter_1") to "{}"),
            mapOf(id("my_pack:first_quest") to quest()),
        )

        assertTrue(library.quests.isEmpty())
        assertEquals(
            listOf(
                "my_pack:chapter_1: \"title\" is missing",
                "my_pack:first_quest: chapter \"my_pack:chapter_1\" could not be loaded",
            ),
            library.problems.map { it.toString() },
        )
    }

    @Test
    fun `reads how it appears when locked`() {
        val library = read(
            "my_pack:a" to quest(),
            "my_pack:b" to """{"title": "Q", "text": "T", "chapter": "my_pack:chapter_1", "when_locked": "title"}""",
            "my_pack:c" to """{"title": "Q", "text": "T", "chapter": "my_pack:chapter_1", "when_locked": "unknown"}""",
        )

        assertEquals(listOf(WhenLocked.HIDDEN, WhenLocked.TITLE, WhenLocked.UNKNOWN), library.quests.map { it.whenLocked })
    }

    @Test
    fun `reports bad when_locked`() {
        val message = "\"when_locked\" must be \"title\", \"unknown\" or \"hidden\""
        assertProblem(message, """{"title": "Q", "text": "T", "chapter": "my_pack:chapter_1", "when_locked": "gray"}""")
        assertProblem(message, """{"title": "Q", "text": "T", "chapter": "my_pack:chapter_1", "when_locked": 5}""")
    }

    @Test
    fun `reads side quests`() {
        val library = read(
            "my_pack:side" to """{"title": "Q", "text": "T", "side_quest": true}""",
            "my_pack:story" to """{"title": "Q", "text": "T", "chapter": "my_pack:chapter_1", "side_quest": false}""",
        )

        assertTrue(library.problems.isEmpty())
        assertEquals(listOf(id("my_pack:side")), library.sideQuests.map { it.id })
        assertEquals(listOf(id("my_pack:story")), library.story.map { it.id })
    }

    @Test
    fun `reports story fields in side quests`() {
        fun sideQuest(field: String, value: String) =
            """{"title": "Q", "text": "T", "side_quest": true, "$field": $value}"""

        assertProblem("a side quest cannot have \"chapter\"", sideQuest("chapter", "\"my_pack:chapter_1\""))
        assertProblem("a side quest cannot have \"order\"", sideQuest("order", "1"))
        assertProblem("a side quest cannot have \"when_locked\"", sideQuest("when_locked", "\"title\""))
    }

    @Test
    fun `side quests can be abandoned unless their creator says no`() {
        val library = read(
            "my_pack:default" to """{"title": "Q", "text": "T", "side_quest": true}""",
            "my_pack:kept" to """{"title": "Q", "text": "T", "side_quest": true, "can_abandon": false}""",
        )

        assertEquals(listOf(true, false), library.sideQuests.sortedBy { it.id }.map { it.canAbandon })
    }

    @Test
    fun `reports can_abandon in story quests and bad can_abandon`() {
        assertProblem(
            "a story quest cannot have \"can_abandon\"",
            """{"title": "Q", "text": "T", "chapter": "my_pack:chapter_1", "can_abandon": false}""",
        )
        assertProblem(
            "\"can_abandon\" must be true or false",
            """{"title": "Q", "text": "T", "side_quest": true, "can_abandon": "no"}""",
        )
    }

    @Test
    fun `reports bad side_quest`() {
        assertProblem("\"side_quest\" must be true or false", """{"title": "Q", "text": "T", "side_quest": "yes"}""")
    }

    @Test
    fun `broken quest does not stop others`() {
        val library = read("my_pack:bad" to "{", "my_pack:good" to quest())

        assertEquals(listOf(id("my_pack:good")), library.quests.map { it.id })
        assertEquals(id("my_pack:bad"), library.problems.single().file)
    }

    private fun assertProblem(message: String, text: String) {
        val library = read("my_pack:bad" to text)

        assertTrue(library.quests.isEmpty())
        assertEquals("my_pack:bad: $message", library.problems.single().toString())
    }

    private fun quest(chapter: String = "my_pack:chapter_1", order: Int = 0) =
        """{"title": "Q", "text": "T", "chapter": "$chapter", "order": $order}"""

    private fun read(vararg quests: Pair<String, String>): QuestLibrary {
        val chapters = listOf("my_pack:chapter_1", "my_pack:chapter_2")
            .associate { id(it) to """{"title": "Chapter title"}""" }

        return QuestLoader.load(chapters, quests.associate { (name, text) -> id(name) to text })
    }

    private fun id(id: String) = ResourceLocation.parse(id)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
