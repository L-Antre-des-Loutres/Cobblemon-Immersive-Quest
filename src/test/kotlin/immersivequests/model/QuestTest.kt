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

class QuestTest {
    private val quest = Quest(
        ResourceLocation.fromNamespaceAndPath("my_pack", "help"), Component.literal("Help"), Component.literal("Story"), null, 0,
        tasks = listOf(objective("apricorns", 3)),
        steps = listOf(objective("talk"), objective("cave"), objective("return")),
    )

    @Test
    fun `step waits for earlier steps, tasks do not`() {
        assertEquals("talk", quest.currentStep(emptyMap())?.id)
        assertEquals("cave", quest.currentStep(mapOf("talk" to 1, "apricorns" to 0))?.id)
        assertNull(quest.currentStep(mapOf("talk" to 1, "cave" to 1, "return" to 1)))
        assertFalse(quest.isDone(quest.tasks.single(), mapOf("apricorns" to 2)))
        assertTrue(quest.isDone(quest.tasks.single(), mapOf("apricorns" to 3)))
    }

    @Test
    fun `counts of removed names are ignored`() {
        val allSteps = mapOf("talk" to 1, "cave" to 1, "return" to 1)

        assertFalse(quest.isFinished(allSteps + ("gone" to 5)))
        assertTrue(quest.isFinished(allSteps + ("apricorns" to 3) + ("gone" to 0)))
    }

    @Test
    fun `quest without tasks or steps is finished`() {
        assertTrue(quest.copy(tasks = emptyList(), steps = emptyList()).isFinished(emptyMap()))
    }

    @Test
    fun `completed quest shows everything done`() {
        val states = quest.objectives.map { quest.stateOf(it, emptyMap(), completed = true) }

        assertEquals(List(4) { ObjectiveState.DONE }, states)
    }

    @Test
    fun `steps after the current one are waiting`() {
        val counts = mapOf("talk" to 1)

        assertEquals(
            listOf(ObjectiveState.DONE, ObjectiveState.CURRENT, ObjectiveState.WAITING),
            quest.steps.map { quest.stateOf(it, counts, completed = false) },
        )
    }

    @Test
    fun `tasks are never waiting`() {
        val task = quest.tasks.single()

        assertEquals(ObjectiveState.CURRENT, quest.stateOf(task, emptyMap(), completed = false))
        assertEquals(ObjectiveState.CURRENT, quest.stateOf(task, mapOf("apricorns" to 2), completed = false))
        assertEquals(ObjectiveState.DONE, quest.stateOf(task, mapOf("apricorns" to 3), completed = false))
    }

    private fun objective(name: String, count: Int = 1) = Objective(name, Component.literal(name), count = count)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
