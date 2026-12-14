package immersivequests.command

import com.mojang.brigadier.CommandDispatcher
import immersivequests.model.Chapter
import immersivequests.model.LoadProblem
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import net.minecraft.SharedConstants
import net.minecraft.commands.CommandSource
import net.minecraft.commands.CommandSourceStack
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.Bootstrap
import net.minecraft.util.GsonHelper
import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class QuestCommandsTest {
    @Test
    fun `says when nothing is loaded`() {
        assertEquals(listOf("No chapters or quests loaded."), lines())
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
        val problem = LoadProblem(id("bad"), "\"title\" is missing")

        assertEquals(
            listOf("First (my_pack:chapter_1)", "1 problem:", "my_pack:bad: \"title\" is missing"),
            lines(chapters = listOf(chapter("chapter_1", "First")), problems = listOf(problem)),
        )
        assertEquals("2 problems:", lines(problems = listOf(problem, problem)).first())
    }

    @Test
    fun `warns when several packs add chapters`() {
        val library = QuestLibrary(
            chapters = listOf(chapter("chapter_1", "First"), chapter("chapter_1", "Other", pack = "other_pack")),
            quests = emptyList(),
            problems = emptyList(),
        )

        val warning = QuestCommands.describe(library).last().contents as TranslatableContents
        assertEquals(WARNING_KEY, warning.key)
        assertEquals(listOf("my_pack, other_pack"), warning.args.toList())
    }

    @Test
    fun `warning text is in the lang file`() {
        val file = javaClass.getResourceAsStream("/assets/cobblemon_immersive_quests/lang/en_us.json")!!
        val texts = file.reader().use { GsonHelper.parse(it) }

        assertTrue(texts.get(WARNING_KEY).asString.contains("%s"))
    }

    @Test
    fun `does not warn when another pack only adds quests`() {
        val lines = lines(
            chapters = listOf(chapter("chapter_1", "First"), chapter("chapter_2", "Second")),
            quests = listOf(quest("extra", "Extra", "chapter_1", pack = "other_pack")),
        )

        assertFalse(WARNING_KEY in lines)
    }

    @Test
    fun `only operators can use it`() {
        assertTrue(canList(permission = 2))
        assertFalse(canList(permission = 0))
    }

    private fun lines(
        chapters: List<Chapter> = emptyList(),
        quests: List<Quest> = emptyList(),
        problems: List<LoadProblem> = emptyList(),
    ) = QuestCommands.describe(QuestLibrary(chapters, quests, problems)).map { it.string }

    private fun canList(permission: Int): Boolean {
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        QuestCommands.register(dispatcher)

        val parsed = dispatcher.parse("immersivequests list", source(permission))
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
        private const val WARNING_KEY = "cobblemon_immersive_quests.warning.several_stories"

        @JvmStatic
        @BeforeAll
        fun startMinecraft() {
            SharedConstants.tryDetectVersion()
            Bootstrap.bootStrap()
        }
    }
}
