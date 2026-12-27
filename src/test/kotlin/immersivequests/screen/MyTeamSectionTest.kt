package immersivequests.screen

import immersivequests.TestMinecraft
import immersivequests.model.Base
import immersivequests.model.TeamInfo
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class MyTeamSectionTest {
    private val red = TeamInfo.Member(UUID.randomUUID(), "Red", online = true)
    private val blue = TeamInfo.Member(UUID.randomUUID(), "Blue", online = false)
    private val team = TeamInfo(UUID.randomUUID(), "Red Rockets", blue.id, listOf(red, blue))

    private fun lines(team: TeamInfo, refusal: Component? = null) = MyTeamSection.lines(team, refusal, leader = false).map { it.text.string }

    @Test
    fun `the leader, base and members are listed`() {
        assertEquals(listOf("Red Rockets", "Leader: Blue", "Base: none", "Members (2):", "- Red", "- Blue (offline)"), lines(team))
        val base = Base(ResourceLocation.withDefaultNamespace("overworld"), 120, 64, -35)
        assertEquals("Base: minecraft:overworld 120, 64, -35", lines(team.copy(base = base))[2])
    }

    @Test
    fun `a refusal comes just under the name`() {
        assertEquals(listOf("Red Rockets", "Not now"), lines(team, Component.literal("Not now")).take(2))
    }

    @Test
    fun `only the last member is told that the team is deleted`() {
        fun confirm(team: TeamInfo) = MyTeamSection.lines(team, null, leader = false).first().buttons.single().confirm?.string
        assertEquals("Confirm?", confirm(team))
        assertEquals("Delete team?", confirm(team.copy(members = listOf(blue))))
    }

    @Test
    fun `only the leader sets the base and manages the other members`() {
        fun buttons(leader: Boolean) = MyTeamSection.lines(team, null, leader).drop(1)
            .filter { it.buttons.isNotEmpty() }.associate { line -> line.text.string to line.buttons.map { it.label.string to it.confirm?.string } }

        assertEquals(emptyMap<String, Any>(), buttons(leader = false))
        assertEquals(
            mapOf("Base: none" to listOf("Set here" to null), "- Red" to listOf("Make leader" to "Confirm?", "Kick" to "Confirm?")),
            buttons(leader = true),
        )
    }

    @Test
    fun `there are 16 colours, and only a chosen one can be removed`() {
        val (none, colors) = MyTeamSection.colors(team)
        assertEquals("Colour: none", (none as TeamText).text.string)
        assertEquals(emptyList<TeamAction>(), none.buttons)
        assertEquals(16, (colors as TeamColors).colors.distinct().size)

        val (chosen, chosenColors) = MyTeamSection.colors(team.copy(color = 0xFF5555))
        assertEquals("Colour: #FF5555", (chosen as TeamText).text.string)
        assertEquals(listOf("Remove"), chosen.buttons.map { it.label.string })
        assertEquals(true, (chosenColors as TeamColors).let { it.selected in it.colors })
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun start() = TestMinecraft.start()
    }
}
