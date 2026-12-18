package immersivequests.script

import com.bedrockk.molang.MoLang
import com.bedrockk.molang.runtime.MoLangRuntime
import com.cobblemon.mod.common.api.molang.MoLangFunctions.addFunctions
import immersivequests.ImmersiveQuests
import immersivequests.TestMinecraft
import immersivequests.model.Chapter
import immersivequests.model.CompleteAt
import immersivequests.model.Objective
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import immersivequests.storage.QuestProgress
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.apache.logging.log4j.LogManager
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.Logger
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.apache.logging.log4j.core.config.Property
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.UUID

/** Runs the functions the way a dialogue file does, through Cobblemon's script language. */
class QuestFunctionsTest {
    private val progress = QuestProgress()
    private val player = UUID.randomUUID()
    private val library = QuestLibrary(
        listOf(Chapter(id("one"), Component.literal("One"), 0)),
        listOf(quest("first"), quest("second"), quest("side").copy(chapter = null), quest("kept").copy(chapter = null, canAbandon = false), errand),
        emptyList(),
    )

    @Test
    fun `only the unlocked quest is available`() {
        assertTrue(run("immersivequests_is_quest_available('my_pack:first')"))
        assertFalse(run("immersivequests_is_quest_available('my_pack:second')"))
        assertFalse(run("immersivequests_is_quest_completed('my_pack:first')"))
    }

    @Test
    fun `completing the available quest unlocks the next one`() {
        assertTrue(run("immersivequests_complete_quest('my_pack:first')"))

        assertEquals(setOf(id("first")), progress.completedBy(player))
        assertTrue(run("immersivequests_is_quest_completed('my_pack:first')"))
        assertFalse(run("immersivequests_is_quest_available('my_pack:first')"))
        assertTrue(run("immersivequests_is_quest_available('my_pack:second')"))
    }

    @Test
    fun `locked quest cannot be completed`() {
        assertFalse(run("immersivequests_complete_quest('my_pack:second')"))

        assertTrue(progress.completedBy(player).isEmpty())
        val expected = "Dialogue script: \"my_pack:second\" was not completed, because the player has not unlocked it."
        assertEquals(listOf(expected), logged)
    }

    @Test
    fun `locked quest can be completed by force`() {
        assertFalse(run("immersivequests_complete_quest('my_pack:second', false)"))
        assertTrue(run("immersivequests_complete_quest('my_pack:second', true)"))

        assertEquals(setOf(id("second")), progress.completedBy(player))
    }

    @Test
    fun `quest is completed only once`() {
        run("immersivequests_complete_quest('my_pack:first')")

        assertFalse(run("immersivequests_complete_quest('my_pack:first')"))
        assertTrue(logged.isEmpty())
    }

    @Test
    fun `side quest goes from available to accepted to completed`() {
        fun state() = listOf("available", "accepted", "completed").filter { run("immersivequests_is_quest_$it('my_pack:side')") }

        assertEquals(listOf("available"), state())
        assertTrue(run("immersivequests_accept_quest('my_pack:side')"))
        assertEquals(listOf("accepted"), state())
        assertFalse(run("immersivequests_accept_quest('my_pack:side')"))

        assertTrue(run("immersivequests_complete_quest('my_pack:side')"))
        assertEquals(listOf("completed"), state())
        assertFalse(run("immersivequests_accept_quest('my_pack:side')"))
        assertTrue(logged.isEmpty())
    }

    @Test
    fun `side quest that was not accepted is only completed by force`() {
        assertFalse(run("immersivequests_complete_quest('my_pack:side')"))
        assertTrue(progress.completedBy(player).isEmpty())
        assertEquals(listOf("Dialogue script: \"my_pack:side\" was not completed, because the player has not accepted it."), logged)

        assertTrue(run("immersivequests_complete_quest('my_pack:side', true)"))
    }

    @Test
    fun `abandoned side quest can be accepted again`() {
        assertFalse(run("immersivequests_abandon_quest('my_pack:side')"))
        run("immersivequests_accept_quest('my_pack:side')")

        assertTrue(run("immersivequests_abandon_quest('my_pack:side')"))
        assertTrue(progress.acceptedBy(player).isEmpty())
        assertTrue(run("immersivequests_is_quest_available('my_pack:side')"))
        assertFalse(run("immersivequests_abandon_quest('my_pack:side')"))
        assertTrue(logged.isEmpty())
    }

    @Test
    fun `abandoning ignores the creator's choice but never undoes a completed quest`() {
        run("immersivequests_accept_quest('my_pack:kept')")
        assertTrue(run("immersivequests_abandon_quest('my_pack:kept')"))

        run("immersivequests_accept_quest('my_pack:side')")
        run("immersivequests_complete_quest('my_pack:side')")
        assertFalse(run("immersivequests_abandon_quest('my_pack:side')"))
        assertEquals(setOf(id("side")), progress.completedBy(player))
    }

    @Test
    fun `story quest cannot be abandoned`() {
        assertFalse(run("immersivequests_abandon_quest('my_pack:first')"))

        assertEquals(listOf("Dialogue script: \"my_pack:first\" was not abandoned, because it is not a side quest."), logged)
    }

    @Test
    fun `story quest cannot be accepted`() {
        assertFalse(run("immersivequests_accept_quest('my_pack:first')"))

        assertTrue(progress.acceptedBy(player).isEmpty())
        assertEquals(listOf("Dialogue script: \"my_pack:first\" was not accepted, because it is not a side quest."), logged)
    }

    @Test
    fun `unknown quest is reported by every function`() {
        assertFalse(run("immersivequests_complete_quest('my_pack:typo')"))
        assertFalse(run("immersivequests_is_quest_available('Not an ID')"))
        assertFalse(run("immersivequests_is_quest_completed()"))

        val expected = listOf(
            "Dialogue script: immersivequests_complete_quest was used with \"my_pack:typo\", which is not a loaded quest.",
            "Dialogue script: immersivequests_is_quest_available was used with \"Not an ID\", which is not a loaded quest.",
            "Dialogue script: immersivequests_is_quest_completed was used with \"\", which is not a loaded quest.",
        )
        assertEquals(expected, logged)
        assertTrue(progress.completedBy(player).isEmpty())
    }

    @Test
    fun `tick counts and the check sees it`() {
        assertFalse(run("immersivequests_tick('my_pack:errand', 'talk')"))
        assertTrue(run("immersivequests_tick('my_pack:errand', 'talk', 1, true)"))
        run("immersivequests_accept_quest('my_pack:errand')")
        assertFalse(run("immersivequests_are_steps_completed('my_pack:errand')"))

        assertTrue(run("immersivequests_tick('my_pack:errand', 'gather', 2)"))
        assertFalse(run("immersivequests_tick('my_pack:errand', 'gather')"))
        assertEquals(mapOf("talk" to 1, "gather" to 2), progress.countsOf(player, id("errand")))
        assertTrue(run("immersivequests_are_steps_completed('my_pack:errand')"))
        // It ends at an NPC, so the conversation completes it
        assertTrue(progress.completedBy(player).isEmpty())
        assertTrue(logged.isEmpty())
    }

    @Test
    fun `a lone true forces the tick, other numbers are amounts`() {
        assertFalse(run("immersivequests_tick('my_pack:errand', 'gather', 2)"))
        assertTrue(run("immersivequests_tick('my_pack:errand', 'talk', true)"))

        assertEquals(mapOf("talk" to 1), progress.countsOf(player, id("errand")))
    }

    @Test
    fun `quest without tasks or steps, or already completed, has its steps completed`() {
        assertTrue(run("immersivequests_are_steps_completed('my_pack:side')"))

        run("immersivequests_complete_quest('my_pack:errand', true)")
        assertTrue(run("immersivequests_are_steps_completed('my_pack:errand')"))
    }

    @Test
    fun `complete_quest refuses unfinished steps unless forced`() {
        run("immersivequests_accept_quest('my_pack:errand')")

        assertFalse(run("immersivequests_complete_quest('my_pack:errand')"))
        val expected = "Dialogue script: \"my_pack:errand\" was not completed, because the player has not done every task and step."
        assertEquals(listOf(expected), logged)
        assertTrue(run("immersivequests_complete_quest('my_pack:errand', true)"))
    }

    @Test
    fun `tick with an unknown name is reported`() {
        run("immersivequests_accept_quest('my_pack:errand')")

        assertFalse(run("immersivequests_tick('my_pack:errand', 'typo')"))
        assertEquals(listOf("Dialogue script: \"my_pack:errand\" has no task or step named \"typo\"."), logged)
    }

    private val errand get() = quest("errand").copy(
        chapter = null,
        tasks = listOf(Objective("gather", Component.literal("Gather"), count = 2)),
        steps = listOf(Objective("talk", Component.literal("Talk"))),
        completeAt = CompleteAt.NPC,
    )

    private fun run(script: String): Boolean {
        val runtime = MoLangRuntime()
        runtime.environment.query.addFunctions(QuestFunctions.functions(player, { progress }, { library }))
        return runtime.execute(MoLang.parse("q.$script")).asDouble() == 1.0
    }

    private fun quest(name: String) =
        Quest(id(name), Component.literal(name), Component.literal("Story"), id("one"), 0)

    private fun id(path: String) = ResourceLocation.fromNamespaceAndPath("my_pack", path)

    private val logged = mutableListOf<String>()
    private val logger = LogManager.getLogger(ImmersiveQuests.MOD_ID) as Logger
    private val appender = object : AbstractAppender("logged", null, null, true, Property.EMPTY_ARRAY) {
        override fun append(event: LogEvent) {
            logged += event.message.formattedMessage
        }
    }

    @BeforeEach
    fun watchLog() {
        appender.start()
        logger.addAppender(appender)
    }

    @AfterEach
    fun stopWatchingLog() = logger.removeAppender(appender)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
