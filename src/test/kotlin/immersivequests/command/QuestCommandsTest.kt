package immersivequests.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import immersivequests.ImmersiveQuests
import immersivequests.TestMinecraft
import immersivequests.model.Chapter
import immersivequests.model.LoadProblem
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSource
import net.minecraft.commands.CommandSourceStack
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.TextColor
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class QuestCommandsTest {
    @Test
    fun `refuses to list an unknown pack or chapter`() {
        val problem = LoadProblem(id("bad", "broken_pack"), ImmersiveQuests.message("problem.missing_field", "title"))
        val library = QuestLibrary(listOf(chapter("chapter_1", "First")), emptyList(), listOf(problem))
        fun refusal(pack: String?, chapter: String? = null) = QuestCommands.listRefusal(library, pack, chapter)?.string

        assertNull(refusal("my_pack"))
        assertNull(refusal("my_pack", "chapter_1"))
        assertNull(refusal("broken_pack"))
        assertNull(refusal(null))
        assertNull(refusal(null, "chapter_1"))
        assertEquals("No datapack has a loaded chapter \"typo\".", refusal(null, "typo"))
        assertEquals("No chapters or quests found in datapack \"typo\".", refusal("typo"))
        assertEquals("Datapack \"my_pack\" has no loaded chapter \"typo\".", refusal("my_pack", "typo"))
    }

    @Test
    fun `says when nothing is loaded`() {
        val refusal = QuestCommands.listRefusal(QuestLibrary(emptyList(), emptyList(), emptyList()), pack = null, chapter = null)

        assertEquals("No chapters or quests loaded.", refusal?.string)
    }

    @Test
    fun `lists only the chosen pack and chapter`() {
        val chapters = listOf(
            chapter("chapter_1", "First"), chapter("chapter_2", "Second"), chapter("chapter_1", "Other", pack = "other_pack"),
        )
        val quests = listOf(
            quest("first_quest", "Quest title", "chapter_1"),
            quest("second_quest", "Second title", "chapter_2"),
            quest("extra", "Extra", "chapter_2", pack = "extra_pack"),
        )
        val problems = listOf(LoadProblem(id("bad", "other_pack"), ImmersiveQuests.message("problem.missing_field", "title")))
        fun listed(pack: String?, chapter: String? = null) =
            lines(chapters, quests, problems, pack, chapter).filterNot { it.startsWith("Warning") }

        assertEquals(
            listOf(
                "First (my_pack:chapter_1)", "- Quest title (my_pack:first_quest)",
                "Second (my_pack:chapter_2)", "- Second title (my_pack:second_quest)",
            ),
            listed("my_pack"),
        )
        assertEquals(
            listOf("Second (my_pack:chapter_2)", "- Second title (my_pack:second_quest)"),
            listed("my_pack", "chapter_2"),
        )
        assertEquals(listOf("Second (my_pack:chapter_2)", "- Extra (extra_pack:extra)"), listed("extra_pack"))
        assertEquals(
            listOf("Other (other_pack:chapter_1)", "1 problem:", "other_pack:bad: \"title\" is missing"),
            listed("other_pack"),
        )
        assertEquals(
            listOf(
                "First (my_pack:chapter_1)", "- Quest title (my_pack:first_quest)",
                "Second (my_pack:chapter_2)", "- Second title (my_pack:second_quest)", "- Extra (extra_pack:extra)",
                "Other (other_pack:chapter_1)", "1 problem:", "other_pack:bad: \"title\" is missing",
            ),
            listed(null),
        )
        assertEquals(
            listOf(
                "First (my_pack:chapter_1)", "- Quest title (my_pack:first_quest)",
                "Other (other_pack:chapter_1)", "1 problem:", "other_pack:bad: \"title\" is missing",
            ),
            listed(null, "chapter_1"),
        )
    }

    @Test
    fun `suggests all first, then packs or chapters`() {
        val library = QuestLibrary(
            listOf(chapter("chapter_9", "A"), chapter("chapter_10", "B"), chapter("other", "C", pack = "other_pack")),
            emptyList(),
            emptyList(),
        )
        fun packs(typed: String) =
            QuestCommands.suggestPacks(library, SuggestionsBuilder("list $typed", "list ".length)).list.map { it.text }
        fun chapters(pack: String?, typed: String) =
            QuestCommands.suggestChapters(library, pack, SuggestionsBuilder("list x $typed", "list x ".length)).list.map { it.text }

        assertEquals(listOf("all", "my_pack", "other_pack"), packs(""))
        assertEquals(listOf("other_pack"), packs("oth"))
        assertEquals(listOf("all", "chapter_9", "chapter_10"), chapters("my_pack", ""))
        assertEquals(listOf("chapter_10"), chapters("my_pack", "chapter_1"))
        assertEquals(listOf("all", "chapter_9", "chapter_10", "other"), chapters(null, ""))
    }

    @Test
    fun `list needs to be told which pack`() {
        assertFalse(canRun("list", permission = 2))
    }

    @Test
    fun `lists quests under their chapter`() {
        val lines = lines(
            chapters = listOf(chapter("chapter_1", "First"), chapter("chapter_2", "Second")),
            quests = listOf(quest("first_quest", "Quest title", "chapter_1")),
        )

        val expected = listOf(
            "First (my_pack:chapter_1)",
            "- Quest title (my_pack:first_quest)",
            "Second (my_pack:chapter_2)",
        )
        assertEquals(expected, lines)
    }

    @Test
    fun `shows problems last`() {
        val problem = LoadProblem(id("bad"), ImmersiveQuests.message("problem.missing_field", "title"))

        assertEquals(
            listOf("First (my_pack:chapter_1)", "1 problem:", "my_pack:bad: \"title\" is missing"),
            lines(chapters = listOf(chapter("chapter_1", "First")), problems = listOf(problem)),
        )
        assertEquals("2 problems:", lines(problems = listOf(problem, problem)).first())
    }

    @Test
    fun `warns when several packs add chapters`() {
        val lines = lines(
            chapters = listOf(chapter("chapter_1", "First"), chapter("chapter_1", "Other", pack = "other_pack")),
        )

        val warning = "Warning: main story chapters come from several datapacks (my_pack, other_pack). " +
            "They will work, but won't be shown separately."
        assertEquals(warning, lines.last())
    }

    @Test
    fun `does not warn when another pack only adds quests`() {
        val lines = lines(
            chapters = listOf(chapter("chapter_1", "First"), chapter("chapter_2", "Second")),
            quests = listOf(quest("extra", "Extra", "chapter_1", pack = "other_pack")),
        )

        assertTrue(lines.none { it.startsWith("Warning") })
    }

    @Test
    fun `shows completed quests`() {
        val library = QuestLibrary(
            listOf(chapter("chapter_1", "First")),
            listOf(quest("first_quest", "Quest title", "chapter_1")),
            emptyList(),
        )

        val lines = QuestCommands.describeProgress("Red", setOf(id("first_quest"), id("removed")), library)

        val expected = listOf(
            "Quests completed by Red:",
            "- Quest title (my_pack:first_quest)",
            "- my_pack:removed (not loaded)",
        )
        assertEquals(expected, lines.map { it.string })
    }

    @Test
    fun `only quests are gray`() {
        val library = QuestLibrary(
            listOf(chapter("chapter_1", "First")),
            listOf(quest("first_quest", "Quest title", "chapter_1")),
            emptyList(),
        )
        val gray = TextColor.fromLegacyFormat(ChatFormatting.GRAY)

        assertEquals(listOf(null, gray), QuestCommands.describe(library, "my_pack").map { it.style.color })
        assertEquals(
            listOf(null, gray, gray),
            QuestCommands.describeProgress("Red", setOf(id("first_quest"), id("removed")), library).map { it.style.color },
        )
    }

    @Test
    fun `says when a player has completed nothing`() {
        val lines = QuestCommands.describeProgress("Red", emptySet(), QuestLibrary(emptyList(), emptyList(), emptyList()))

        assertEquals(listOf("Red has not completed any quests."), lines.map { it.string })
    }

    @Test
    fun `locked quest is only completed by force`() {
        val first = quest("first_quest", "First quest", "chapter_1")
        val second = quest("second_quest", "Second quest", "chapter_1")
        val library = QuestLibrary(listOf(chapter("chapter_1", "First")), listOf(first, second), emptyList())
        fun refusal(quest: Quest, completed: Set<ResourceLocation>, force: Boolean = false) =
            QuestCommands.refusal("Red", quest, completed, library, force)?.string

        assertNull(refusal(first, emptySet()))
        assertEquals(
            "Red has not unlocked \"Second quest\" yet. Add \"force\" to the command to complete it anyway.",
            refusal(second, emptySet()),
        )
        assertNull(refusal(second, emptySet(), force = true))
        assertNull(refusal(second, setOf(first.id)))
        assertEquals("Red has already completed \"First quest\".", refusal(first, setOf(first.id), force = true))
    }

    @Test
    fun `suggests all first, then quests in the order of the story`() {
        val library = QuestLibrary(
            listOf(chapter("chapter_1", "First"), chapter("chapter_2", "Second")),
            listOf(quest("quest_10", "A", "chapter_2"), quest("working", "B", "chapter_1"), quest("quest_9", "C", "chapter_1")),
            emptyList(),
        )
        fun suggestions(typed: String) =
            QuestCommands.suggestQuests(library, SuggestionsBuilder("reset Red $typed", "reset Red ".length)).list.map { it.text }

        assertEquals(listOf("all", "my_pack:working", "my_pack:quest_9", "my_pack:quest_10"), suggestions(""))
        assertEquals(listOf("all"), suggestions("al"))
        assertEquals(listOf("my_pack:quest_9", "my_pack:quest_10"), suggestions("my_pack:quest"))
    }

    @Test
    fun `reset needs to be told what to reset`() {
        assertFalse(canRun("reset Red", permission = 2))
    }

    @Test
    fun `only operators can use it`() {
        listOf("list my_pack", "list my_pack folder/chapter_1", "list all", "list all all", "list my_pack all", "complete Red my_pack:first_quest", "complete Red my_pack:first_quest force", "progress Red", "reset Red all", "reset Red my_pack:first_quest").forEach {
            assertTrue(canRun(it, permission = 2), it)
            assertFalse(canRun(it, permission = 0), it)
        }
    }

    private fun lines(
        chapters: List<Chapter> = emptyList(),
        quests: List<Quest> = emptyList(),
        problems: List<LoadProblem> = emptyList(),
        pack: String? = "my_pack",
        chapter: String? = null,
    ) = QuestCommands.describe(QuestLibrary(chapters, quests, problems), pack, chapter).map { it.string }

    private fun canRun(command: String, permission: Int): Boolean {
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        QuestCommands.register(dispatcher)

        val parsed = dispatcher.parse("immersivequests $command", source(permission))
        return !parsed.reader.canRead() && parsed.context.command != null
    }

    private fun source(permission: Int) = CommandSourceStack(
        CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, permission, "Test", Component.literal("Test"), null, null,
    )

    private fun chapter(name: String, title: String, pack: String = "my_pack") =
        Chapter(id(name, pack), Component.literal(title), 0)

    private fun quest(name: String, title: String, chapter: String, pack: String = "my_pack") =
        Quest(id(name, pack), Component.literal(title), Component.literal("Text"), id(chapter), 0)

    private fun id(path: String, pack: String = "my_pack") = ResourceLocation.fromNamespaceAndPath(pack, path)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
