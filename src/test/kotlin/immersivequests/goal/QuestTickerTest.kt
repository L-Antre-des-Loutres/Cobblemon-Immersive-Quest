package immersivequests.goal

import immersivequests.TestMinecraft
import immersivequests.goal.QuestTicker.Result
import immersivequests.model.Chapter
import immersivequests.model.CompleteAt
import immersivequests.model.Goal
import immersivequests.model.Objective
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import immersivequests.storage.QuestProgress
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class QuestTickerTest {
    private val progress = QuestProgress()
    private val player = UUID.randomUUID()
    private val side = quest("side", null, CompleteAt.LAST_STEP)
    private val atNpc = quest("at_npc", null, CompleteAt.NPC)
    private val first = quest("first", "one", CompleteAt.LAST_STEP)
    private val second = quest("second", "one", CompleteAt.LAST_STEP)
    private val library = QuestLibrary(listOf(Chapter(id("one"), Component.literal("One"), 0)), listOf(first, second, side, atNpc), emptyList())

    @Test
    fun `a task of an accepted side quest counts`() {
        progress.accept(player, side.id)

        assertEquals(Result.TICKED, tick(side, "apricorns"))
        assertEquals(mapOf("apricorns" to 1), progress.countsOf(player, side.id))
    }

    @Test
    fun `a quest that cannot be worked on is only ticked by force`() {
        assertEquals(Result.NOT_WORKABLE, tick(side, "apricorns"))
        assertEquals(Result.NOT_WORKABLE, tick(second, "apricorns"))
        assertTrue(progress.countsOf(player, side.id).isEmpty())

        assertEquals(Result.TICKED, tick(side, "apricorns", force = true))
        assertEquals(Result.TICKED, tick(first, "apricorns"))
    }

    @Test
    fun `a step waits for the steps before it unless forced`() {
        progress.accept(player, side.id)

        assertEquals(Result.NOT_CURRENT, tick(side, "cave"))
        assertEquals(Result.TICKED, tick(side, "talk"))
        assertEquals(Result.TICKED, tick(side, "cave"))
        assertEquals(Result.ALREADY_DONE, tick(side, "talk"))
    }

    @Test
    fun `unknown names and completed quests are refused`() {
        progress.accept(player, side.id)
        assertEquals(Result.UNKNOWN_NAME, tick(side, "typo"))

        progress.complete(player, side.id)
        assertEquals(Result.ALREADY_COMPLETED, tick(side, "talk", force = true))
    }

    @Test
    fun `the last tick completes a quest that ends at the last step`() {
        progress.accept(player, side.id)
        tick(side, "apricorns", amount = 2)
        tick(side, "talk")

        assertFalse(side.id in progress.completedBy(player))
        tick(side, "cave")
        assertTrue(side.id in progress.completedBy(player))
        assertTrue(progress.countsOf(player, side.id).isEmpty())
    }

    @Test
    fun `a quest that ends at an NPC waits for the conversation`() {
        progress.accept(player, atNpc.id)
        listOf("apricorns", "apricorns", "talk", "cave").forEach { tick(atNpc, it) }

        assertFalse(atNpc.id in progress.completedBy(player))
        assertTrue(atNpc.isFinished(progress.countsOf(player, atNpc.id)))
    }

    @Test
    fun `one catch counts for every quest that can use it`() {
        val pond = catcher("pond", tasks = listOf(water("water_task", 2)), steps = listOf(water("water_step")))
        val lake = catcher("lake", tasks = listOf(water("water_task", 2)))
        progress.accept(player, pond.id)
        progress.accept(player, lake.id)

        countWater(pond, lake)

        assertEquals(mapOf("water_task" to 1, "water_step" to 1), progress.countsOf(player, pond.id))
        assertEquals(mapOf("water_task" to 1), progress.countsOf(player, lake.id))
    }

    @Test
    fun `a catch does not count for a waiting step or a quest that cannot be worked on`() {
        val waiting = catcher("waiting", steps = listOf(Objective("talk", Component.literal("Talk")), water("water_step")))
        val notAccepted = catcher("not_accepted", tasks = listOf(water("water_task")))
        val locked = catcher("locked", tasks = listOf(water("water_task"))).copy(chapter = id("one"))
        val unlocked = catcher("unlocked", tasks = listOf(water("water_task", 2))).copy(chapter = id("one"))
        val otherGoal = catcher("other_goal", tasks = listOf(water("water_task").copy(goal = Goal(Goal.Kind.DEFEAT, "type=water"))))
        progress.accept(player, waiting.id)
        progress.accept(player, otherGoal.id)

        // The story goes in the order of the list
        countWater(waiting, notAccepted, unlocked, locked, otherGoal)

        assertEquals(mapOf(id("unlocked") to mapOf("water_task" to 1)), progress.countsBy(player))
    }

    @Test
    fun `a catch that finishes a quest completes it`() {
        val pond = catcher("pond", tasks = listOf(water("water_task")))
        progress.accept(player, pond.id)

        countWater(pond)

        assertTrue(pond.id in progress.completedBy(player))
    }

    private fun countWater(vararg quests: Quest) {
        val library = QuestLibrary(listOf(Chapter(id("one"), Component.literal("One"), 0)), quests.toList(), emptyList())
        QuestTicker.countGoal(Goal.Kind.CATCH, { it == "type=water" }, player, progress, library)
    }

    private fun catcher(name: String, tasks: List<Objective> = emptyList(), steps: List<Objective> = emptyList()) =
        Quest(id(name), Component.literal(name), Component.literal("Story"), null, 0, tasks = tasks, steps = steps)

    private fun water(name: String, count: Int = 1) =
        Objective(name, Component.literal("Catch water"), Goal(Goal.Kind.CATCH, "type=water"), count)

    private fun tick(quest: Quest, name: String, amount: Int = 1, force: Boolean = false) =
        QuestTicker.tick(quest, name, amount, force, player, progress, library)

    private fun quest(name: String, chapter: String?, completeAt: CompleteAt) = Quest(
        id(name), Component.literal(name), Component.literal("Story"), chapter?.let(::id), 0,
        tasks = listOf(Objective("apricorns", Component.literal("Find 2 Apricorns"), count = 2)),
        steps = listOf(Objective("talk", Component.literal("Talk")), Objective("cave", Component.literal("Explore the cave"))),
        completeAt = completeAt,
    )

    private fun id(path: String) = ResourceLocation.fromNamespaceAndPath("my_pack", path)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
