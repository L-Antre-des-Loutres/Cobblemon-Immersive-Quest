package immersivequests.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.ParseResults
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import immersivequests.ImmersiveQuests
import immersivequests.TestMinecraft
import immersivequests.goal.QuestTicker
import immersivequests.model.Chapter
import immersivequests.model.Objective
import immersivequests.model.LoadProblem
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.TextColor
import net.minecraft.resources.ResourceLocation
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
        fun refusal(pack: String?, chapter: String? = null) = QuestCommands.selectionRefusal(library, pack, chapter)?.string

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
        val refusal = QuestCommands.selectionRefusal(QuestLibrary(emptyList(), emptyList(), emptyList()), pack = null, chapter = null)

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
    fun `lists side quests after the chapters`() {
        val chapters = listOf(chapter("chapter_1", "First"))
        val quests = listOf(
            quest("lost", "Lost", chapter = null), quest("other", "Other", chapter = null, pack = "other_pack"), quest("story", "Story", "chapter_1"),
        )
        val story = listOf("First (my_pack:chapter_1)", "- Story (my_pack:story)")

        assertEquals(story + listOf("Side quests", "- Lost (my_pack:lost)"), lines(chapters, quests, emptyList(), "my_pack", null))
        assertEquals(listOf("Side quests", "- Other (other_pack:other)"), lines(chapters, quests, emptyList(), "other_pack", null))
        assertEquals(story, lines(chapters, quests, emptyList(), "my_pack", "chapter_1"))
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
    fun `progress counts the completed quests of each chapter`() {
        fun progress(pack: String? = null) = progressLines(setOf(id("quest_1"), id("removed"), id("gone", "old_pack")), pack)

        assertEquals(
            listOf(
                "Progress of Red: 0/2 chapters",
                "First (my_pack:chapter_1): 1/4",
                "Other (other_pack:chapter_1): 0/1",
                "- my_pack:removed (not loaded)",
                "- old_pack:gone (not loaded)",
            ),
            progress(),
        )
        assertEquals(
            listOf("Progress of Red: 0/1 chapters", "First (my_pack:chapter_1): 1/3", "- my_pack:removed (not loaded)"),
            progress("my_pack"),
        )
    }

    @Test
    fun `progress counts the completed chapters that have quests`() {
        val library = QuestLibrary(
            listOf(chapter("chapter_1", "First"), chapter("chapter_2", "Second"), chapter("empty", "Empty")),
            listOf(quest("quest_1", "Quest 1", "chapter_1"), quest("quest_2", "Quest 2", "chapter_2")),
            emptyList(),
        )
        fun heading(vararg completed: String) =
            QuestCommands.describeProgress("Red", completed.map { id(it) }.toSet(), library).first().string

        assertEquals("Progress of Red: 0/2 chapters", heading())
        assertEquals("Progress of Red: 1/2 chapters", heading("quest_1"))
        assertEquals("Progress of Red: 2/2 chapters", heading("quest_1", "quest_2"))
    }

    @Test
    fun `progress shows the state of each quest of one chapter`() {
        val expected = listOf(
            "Progress of Red:",
            "First (my_pack:chapter_1): 1/3",
            "- Quest 1 (my_pack:quest_1): completed",
            "- Quest 2 (my_pack:quest_2): available",
            "- Quest 3 (my_pack:quest_3): locked",
        )

        assertEquals(expected, progressLines(setOf(id("quest_1"), id("removed")), "my_pack", "chapter_1"))
    }

    @Test
    fun `only the numbers are white in the progress summary`() {
        val library = QuestLibrary(
            listOf(chapter("chapter_1", "First")),
            listOf(quest("first_quest", "Quest title", "chapter_1")),
            emptyList(),
        )
        fun whiteText(chapter: String?) = QuestCommands.describeProgress("Red", emptySet(), library, "my_pack", chapter)[1]
            .toFlatList().filter { it.style.color == null }.joinToString("") { it.string }

        assertEquals("0/1", whiteText(chapter = null))
        assertEquals("First (my_pack:chapter_1): 0/1", whiteText("chapter_1"))
    }

    @Test
    fun `progress counts side quests after the chapters`() {
        val library = QuestLibrary(
            listOf(chapter("chapter_1", "First")),
            listOf(quest("lost", "Lost", chapter = null), quest("found", "Found", chapter = null), quest("new", "New", chapter = null), quest("story", "Story", "chapter_1")),
            emptyList(),
        )
        fun progress(chapter: String? = null) =
            QuestCommands.describeProgress("Red", setOf(id("lost")), library, "my_pack", chapter, accepted = setOf(id("found"))).map { it.string }

        assertEquals(listOf("Progress of Red: 0/1 chapters", "First (my_pack:chapter_1): 0/1", "Side quests: 1/3"), progress())
        assertFalse(progress("chapter_1").any { it.startsWith("Side quests") })
        assertEquals(
            listOf(
                "Progress of Red:", "Side quests: 1/3",
                "- Lost (my_pack:lost): completed", "- Found (my_pack:found): accepted", "- New (my_pack:new): available",
            ),
            progress("side_quests"),
        )
    }

    @Test
    fun `side quests can be chosen like a chapter`() {
        val library = QuestLibrary(
            listOf(chapter("chapter_1", "First"), chapter("chapter_1", "Other", pack = "other_pack")),
            listOf(quest("lost", "Lost", chapter = null), quest("story", "Story", "chapter_1")),
            emptyList(),
        )
        fun suggestions(pack: String?) =
            QuestCommands.suggestChapters(library, pack, SuggestionsBuilder("list x ", "list x ".length)).list.map { it.text }

        assertEquals(listOf("all", "side_quests", "chapter_1"), suggestions("my_pack"))
        assertEquals(listOf("all", "chapter_1"), suggestions("other_pack"))
        assertNull(QuestCommands.selectionRefusal(library, "my_pack", "side_quests"))
        assertEquals(
            "No side quests found in datapack \"other_pack\".",
            QuestCommands.selectionRefusal(library, "other_pack", "side_quests")?.string,
        )
        val listed = QuestCommands.describe(library, "my_pack", "side_quests").map { it.string }.filterNot { it.startsWith("Warning") }
        assertEquals(listOf("Side quests", "- Lost (my_pack:lost)"), listed)
    }

    @Test
    fun `suggests side quests after the story`() {
        val library = QuestLibrary(
            listOf(chapter("chapter_1", "First")),
            listOf(quest("a_side", "Side", chapter = null), quest("story", "Story", "chapter_1")),
            emptyList(),
        )
        val suggestions = QuestCommands.suggestQuests(library, SuggestionsBuilder("reset ", "reset ".length)).list.map { it.text }

        assertEquals(listOf("all", "side_quests", "my_pack:story", "my_pack:a_side"), suggestions)
    }

    @Test
    fun `numbers are green once a chapter is completed`() {
        val library = QuestLibrary(
            listOf(chapter("chapter_1", "First"), chapter("empty", "Empty")),
            listOf(quest("quest_1", "Quest 1", "chapter_1"), quest("quest_2", "Quest 2", "chapter_1")),
            emptyList(),
        )
        fun numbers(line: Int, pack: String?, chapter: String?, vararg completed: String) = QuestCommands
            .describeProgress("Red", completed.map { id(it) }.toSet(), library, pack, chapter)[line].toFlatList().last()
            .let { it.string to it.style.color }
        val green = TextColor.fromLegacyFormat(ChatFormatting.GREEN)

        listOf(null to null, "my_pack" to null, "my_pack" to "chapter_1").forEach { (pack, chapter) ->
            assertEquals("1/2" to null, numbers(1, pack, chapter, "quest_1"))
            assertEquals("2/2" to green, numbers(1, pack, chapter, "quest_1", "quest_2"))
        }
        assertEquals("0/0" to null, numbers(2, null, null))
    }

    @Test
    fun `progress of one chapter lists tasks and steps`() {
        val help = quest("help", "Help", "chapter_1").copy(
            tasks = listOf(
                Objective("catch_water", Component.literal("Catch 2 Water-type Pokémon"), count = 2),
                Objective("find_apricorns", Component.literal("Find 3 Apricorns"), count = 3),
            ),
            steps = listOf(Objective("talk", Component.literal("Talk to the Elder")), Objective("cave", Component.literal("Explore the cave"))),
        )
        val later = quest("later", "Later", "chapter_1").copy(tasks = listOf(Objective("task", Component.literal("Later task"))))
        val library = QuestLibrary(listOf(chapter("chapter_1", "First")), listOf(help, later), emptyList())
        val counts = mapOf(id("help") to mapOf("catch_water" to 2, "find_apricorns" to 1))
        fun progress(chapter: String?) = QuestCommands.describeProgress("Red", emptySet(), library, "my_pack", chapter, counts = counts)

        val lines = progress("chapter_1").drop(2).map { it.string to it.style.color }

        val expected = listOf(
            "- Help (my_pack:help): available" to null,
            "  [x] Catch 2 Water-type Pokémon (2/2)" to ChatFormatting.GREEN,
            "  [ ] Find 3 Apricorns (1/3)" to ChatFormatting.WHITE,
            "  - Talk to the Elder" to ChatFormatting.WHITE,
            "  - Explore the cave" to ChatFormatting.GRAY,
            "- Later (my_pack:later): locked" to null,
            // A quest the player cannot work on yet is gray
            "  [ ] Later task" to ChatFormatting.GRAY,
        )
        assertEquals(expected.map { (text, color) -> text to color?.let(TextColor::fromLegacyFormat) }, lines.map { (text, color) ->
            text to color.takeIf { !text.startsWith("- ") }
        })
        assertEquals(2, progress(null).size)
    }

    @Test
    fun `each quest state has its own color`() {
        val library = QuestLibrary(
            listOf(chapter("chapter_1", "First")),
            (1..3).map { quest("quest_$it", "Quest $it", "chapter_1") },
            emptyList(),
        )

        val states = QuestCommands.describeProgress("Red", setOf(id("quest_1")), library, "my_pack", "chapter_1")
            .drop(2).map { line -> line.toFlatList().last().let { it.string to it.style.color } }

        val expected = listOf(
            "completed" to ChatFormatting.GREEN, "available" to ChatFormatting.WHITE, "locked" to ChatFormatting.GRAY,
        )
        assertEquals(expected.map { (text, color) -> text to TextColor.fromLegacyFormat(color) }, states)
    }

    @Test
    fun `progress looks at every pack to know what is locked`() {
        val lines = progressLines(setOf(id("quest_1")), "extra_pack", "chapter_1")

        assertEquals("- Extra (extra_pack:extra): locked", lines.last())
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
            listOf(null, null, gray),
            QuestCommands.describeProgress("Red", setOf(id("removed")), library).map { it.style.color },
        )
        assertEquals(
            listOf(null, null, gray),
            QuestCommands.describeProgress("Red", emptySet(), library, "my_pack", "chapter_1").map { it.style.color },
        )
    }

    @Test
    fun `progress still shows completed quests when nothing is loaded`() {
        val lines = QuestCommands.describeProgress("Red", setOf(id("removed")), QuestLibrary(emptyList(), emptyList(), emptyList()))

        assertEquals(listOf("Progress of Red: 0/0 chapters", "- my_pack:removed (not loaded)"), lines.map { it.string })
    }

    @Test
    fun `quest is only completed once its tasks and steps are done`() {
        val side = quest("lost", "Lost", chapter = null).copy(steps = listOf(Objective("talk", Component.literal("Talk"))))
        val library = QuestLibrary(emptyList(), listOf(side), emptyList())
        fun refusal(counts: Map<String, Int>, force: Boolean = false) =
            QuestCommands.refusal("Red", side, emptySet(), setOf(side.id), library, force, counts)?.string

        assertEquals(
            "Red has not done every task and step of \"Lost\" yet. Add \"force\" to the command to complete it anyway.",
            refusal(emptyMap()),
        )
        assertNull(refusal(emptyMap(), force = true))
        assertNull(refusal(mapOf("talk" to 1)))
    }

    @Test
    fun `tick explains why nothing was ticked`() {
        val step = Objective("cave", Component.literal("Explore the cave"))
        val side = quest("lost", "Lost", chapter = null).copy(steps = listOf(step))
        fun message(result: QuestTicker.Result) = QuestCommands.tickRefusal("Red", side, "cave", result)?.string

        assertNull(message(QuestTicker.Result.TICKED))
        assertEquals("\"Lost\" has no task or step named \"cave\".", message(QuestTicker.Result.UNKNOWN_NAME))
        assertEquals("Red has already completed \"Lost\".", message(QuestTicker.Result.ALREADY_COMPLETED))
        assertEquals(
            "Red cannot work on \"Lost\" yet. Add \"force\" to the command to tick it anyway.",
            message(QuestTicker.Result.NOT_WORKABLE),
        )
        assertEquals(
            "Red has not reached step \"Explore the cave\" yet. Add \"force\" to the command to tick it anyway.",
            message(QuestTicker.Result.NOT_CURRENT),
        )
        assertEquals("Red has already done \"Explore the cave\".", message(QuestTicker.Result.ALREADY_DONE))
    }

    @Test
    fun `side quest must be accepted before it is completed`() {
        val side = quest("lost", "Lost", chapter = null)
        val library = QuestLibrary(emptyList(), listOf(side), emptyList())
        fun refusal(accepted: Set<ResourceLocation>, force: Boolean = false) =
            QuestCommands.refusal("Red", side, emptySet(), accepted, library, force)?.string

        assertEquals("Red has not accepted \"Lost\" yet. Add \"force\" to the command to complete it anyway.", refusal(emptySet()))
        assertNull(refusal(emptySet(), force = true))
        assertNull(refusal(setOf(side.id)))
    }

    @Test
    fun `only a new side quest can be accepted`() {
        val side = quest("lost", "Lost", chapter = null)
        fun refusal(quest: Quest, completed: Set<ResourceLocation> = emptySet(), accepted: Set<ResourceLocation> = emptySet()) =
            QuestCommands.acceptRefusal("Red", quest, completed, accepted)?.string

        assertNull(refusal(side))
        assertEquals("Red has already accepted \"Lost\".", refusal(side, accepted = setOf(side.id)))
        assertEquals("Red has already completed \"Lost\".", refusal(side, completed = setOf(side.id)))
        assertEquals(
            "\"Story\" is not a side quest. Only side quests can be accepted.",
            refusal(quest("story", "Story", "chapter_1")),
        )
    }

    @Test
    fun `only an accepted side quest can be abandoned`() {
        val side = quest("lost", "Lost", chapter = null)
        fun refusal(quest: Quest, completed: Set<ResourceLocation> = emptySet(), accepted: Set<ResourceLocation> = emptySet()) =
            QuestCommands.abandonRefusal("Red", quest, completed, accepted)?.string

        assertNull(refusal(side, accepted = setOf(side.id)))
        assertEquals("Red has not accepted \"Lost\", so it cannot be abandoned.", refusal(side))
        assertEquals("Red has already completed \"Lost\".", refusal(side, completed = setOf(side.id)))
        assertEquals(
            "\"Story\" is not a side quest. Only side quests can be abandoned.",
            refusal(quest("story", "Story", "chapter_1")),
        )
    }

    @Test
    fun `accept only suggests side quests`() {
        val library = QuestLibrary(
            listOf(chapter("chapter_1", "First")),
            listOf(quest("lost", "Lost", chapter = null), quest("found", "Found", chapter = null), quest("story", "Story", "chapter_1")),
            emptyList(),
        )
        fun suggestions(typed: String) =
            QuestCommands.suggestSideQuests(library, SuggestionsBuilder("accept $typed", "accept ".length)).list.map { it.text }

        assertEquals(listOf("my_pack:lost", "my_pack:found"), suggestions(""))
        assertEquals(listOf("my_pack:found"), suggestions("my_pack:fou"))
    }

    @Test
    fun `locked quest is only completed by force`() {
        val first = quest("first_quest", "First quest", "chapter_1")
        val second = quest("second_quest", "Second quest", "chapter_1")
        val library = QuestLibrary(listOf(chapter("chapter_1", "First")), listOf(first, second), emptyList())
        fun refusal(quest: Quest, completed: Set<ResourceLocation>, force: Boolean = false) =
            QuestCommands.refusal("Red", quest, completed, emptySet(), library, force)?.string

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
        listOf("accept Red my_pack:lost", "accept @s my_pack:lost", "list my_pack", "list my_pack folder/chapter_1", "list all", "list all all", "list my_pack all", "complete Red my_pack:first_quest", "complete Red my_pack:first_quest force", "progress Red", "progress Red all", "progress Red my_pack", "progress Red my_pack folder/chapter_1", "reset Red all", "reset Red my_pack:first_quest", "team list", "team info Red", "team info \"Red Rockets\"", "team add Red Blue", "team add @s \"Red Rockets\"", "team remove Red", "team remove @s", "team disband Red", "team rename \"Red Rockets\" Blue Lagoon", "team transfer Red Blue", "team transfer \"Red Rockets\" @s", "team emblem reset Red", "team color Red #FF8800", "team color \"Red Rockets\" reset", "claims bypass").forEach {
            assertTrue(canRun(it, permission = 2), it)
            assertFalse(canRun(it, permission = 0), it)
        }
    }

    @Test
    fun `names are looked up even offline, and functions can use @s`() {
        fun argument(player: String) = parse("progress $player", permission = 2).context.nodes[2].node.name

        assertEquals("player", argument("Red"))
        assertEquals("player", argument("@a"))
        assertEquals("selector", argument("@s"))
        listOf("complete @s my_pack:first_quest force", "progress @s my_pack", "reset @s all").forEach {
            assertTrue(canRun(it, permission = 2), it)
        }
    }

    private fun lines(
        chapters: List<Chapter> = emptyList(),
        quests: List<Quest> = emptyList(),
        problems: List<LoadProblem> = emptyList(),
        pack: String? = "my_pack",
        chapter: String? = null,
    ) = QuestCommands.describe(QuestLibrary(chapters, quests, problems), pack, chapter).map { it.string }

    private fun progressLines(completed: Set<ResourceLocation>, pack: String?, chapter: String? = null): List<String> {
        val library = QuestLibrary(
            listOf(chapter("chapter_1", "First"), chapter("chapter_1", "Other", pack = "other_pack")),
            listOf(
                quest("quest_1", "Quest 1", "chapter_1"),
                quest("quest_2", "Quest 2", "chapter_1"),
                quest("quest_3", "Quest 3", "chapter_1"),
                quest("extra", "Extra", "chapter_1", pack = "extra_pack"),
                quest("other", "Other quest", "chapter_1", pack = "other_pack").copy(chapter = id("chapter_1", "other_pack")),
            ),
            emptyList(),
        )
        return QuestCommands.describeProgress("Red", completed, library, pack, chapter).map { it.string }
    }

    private fun canRun(command: String, permission: Int): Boolean {
        val parsed = parse(command, permission)
        return !parsed.reader.canRead() && parsed.context.command != null
    }

    private fun parse(command: String, permission: Int): ParseResults<CommandSourceStack> {
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        QuestCommands.register(dispatcher)
        return dispatcher.parse("immersivequests $command", TestMinecraft.commandSource(permission))
    }


    private fun chapter(name: String, title: String, pack: String = "my_pack") =
        Chapter(id(name, pack), Component.literal(title), 0)

    private fun quest(name: String, title: String, chapter: String?, pack: String = "my_pack") =
        Quest(id(name, pack), Component.literal(title), Component.literal("Text"), chapter?.let { id(it) }, 0)

    private fun id(path: String, pack: String = "my_pack") = ResourceLocation.fromNamespaceAndPath(pack, path)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
