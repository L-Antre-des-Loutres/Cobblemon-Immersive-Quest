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

    private fun lines(team: TeamInfo, refusal: Component? = null) = MyTeamSection.paragraphs(team, refusal).map { it.text.string }

    @Test
    fun `the leader, base and members are listed`() {
        assertEquals(listOf("Leader: Blue", "Base: none", "Members (2):", "- Red", "- Blue (offline)"), lines(team))
        val base = Base(ResourceLocation.withDefaultNamespace("overworld"), 120, 64, -35)
        assertEquals("Base: minecraft:overworld 120, 64, -35", lines(team.copy(base = base))[1])
    }

    @Test
    fun `a refusal comes first`() {
        assertEquals("Not now", lines(team, Component.literal("Not now")).first())
    }

    @Test
    fun `only the last member is told that the team is deleted`() {
        assertEquals("Confirm?", MyTeamSection.confirmLeave(team).string)
        assertEquals("Delete team?", MyTeamSection.confirmLeave(team.copy(members = listOf(blue))).string)
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun start() = TestMinecraft.start()
    }
}
