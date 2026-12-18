package immersivequests.script

import immersivequests.TestMinecraft
import immersivequests.model.Objective
import immersivequests.model.Quest
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class DialogueCheckTest {
    @Test
    fun `correct dialogue has no problems`() {
        val text = """
            "q.dialogue.set_page(q.player.immersivequests_is_quest_completed('my_pack:first') ? 'after' : 'before');"
            "q.player.immersivequests_complete_quest( 'my_pack:first', true );"
            "q.player.Immersivequests_Is_Quest_Available('my_pack:first')"
            "q.player.immersivequests_accept_quest('my_pack:side')"
            "q.player.immersivequests_abandon_quest('my_pack:side')"
            "q.player.immersivequests_tick('my_pack:side', 'gather', 2, true)"
            "q.player.immersivequests_are_steps_completed('my_pack:side')"
        """

        assertEquals(emptyList<String>(), problems(text))
    }

    @Test
    fun `unknown quest is reported once per dialogue`() {
        val text = """
            "q.player.immersivequests_is_quest_available('my_pack:typo')"
            "q.player.immersivequests_complete_quest('my_pack:typo')"
        """

        assertEquals(listOf("my_pack:professor: this dialogue uses quest \"my_pack:typo\", which is not loaded"), problems(text))
    }

    @Test
    fun `unknown action is reported`() {
        val expected = "my_pack:professor: this dialogue uses \"immersivequests_complet_quest\", which is not a quest action"

        assertEquals(listOf(expected), problems("q.player.immersivequests_complet_quest('my_pack:first')"))
    }

    @Test
    fun `accepting a story quest is reported`() {
        val expected = "my_pack:professor: this dialogue uses \"immersivequests_accept_quest\" with \"my_pack:first\", which is not a side quest"

        assertEquals(listOf(expected), problems("q.player.immersivequests_accept_quest('my_pack:first')"))
    }

    @Test
    fun `abandoning a story quest is reported`() {
        val expected = "my_pack:professor: this dialogue uses \"immersivequests_abandon_quest\" with \"my_pack:first\", which is not a side quest"

        assertEquals(listOf(expected), problems("q.player.immersivequests_abandon_quest('my_pack:first')"))
    }

    @Test
    fun `unknown task or step name is reported`() {
        val expected = "my_pack:professor: this dialogue uses task or step \"typo\" of \"my_pack:side\", which does not exist"

        assertEquals(listOf(expected), problems("q.player.immersivequests_tick('my_pack:side', 'typo')"))
    }

    @Test
    fun `other actions and IDs from a script are left alone`() {
        assertEquals(emptyList<String>(), problems("q.player.run_command('help'); q.player.immersivequests_complete_quest(t.quest);"))
    }

    private fun problems(text: String): List<String> {
        val quest = Quest(id("first"), Component.literal("First"), Component.literal("Story"), id("one"), 0)
        val sideQuest = quest.copy(id = id("side"), chapter = null, tasks = listOf(Objective("gather", Component.literal("Gather"))))
        return DialogueCheck.findProblems(mapOf(id("professor") to text), listOf(quest, sideQuest)).map { it.toString() }
    }

    private fun id(path: String) = ResourceLocation.fromNamespaceAndPath("my_pack", path)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
