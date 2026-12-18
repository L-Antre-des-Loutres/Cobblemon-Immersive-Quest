package immersivequests.command

import immersivequests.TestMinecraft
import immersivequests.model.Team
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class TeamAdminCommandsTest {
    private val leader = UUID.randomUUID()
    private val member = UUID.randomUUID()

    @Test
    fun `lists every team with its leader and size`() {
        val teams = listOf(
            Team(UUID.randomUUID(), "Red Rockets", leader, listOf(leader, member)),
            Team(UUID.randomUUID(), "Blue Lagoon", member, listOf(member)),
        )
        val names = mapOf(leader to "Red", member to "Blue")

        assertEquals(
            listOf("Teams (2):", "- Red Rockets (leader: Red, members: 2)", "- Blue Lagoon (leader: Blue, members: 1)"),
            TeamAdminCommands.describeList(teams, names::getValue).map { it.string },
        )
        assertEquals(listOf("No teams yet."), TeamAdminCommands.describeList(emptyList()) { "" }.map { it.string })
    }

    @Test
    fun `only a member who does not lead yet can become the leader`() {
        val team = Team(UUID.randomUUID(), "Red Rockets", leader, listOf(leader, member))

        assertNull(TeamAdminCommands.transferRefusal(team, member, "Blue"))
        assertEquals("Red is already the leader of team \"Red Rockets\".", TeamAdminCommands.transferRefusal(team, leader, "Red")?.string)
        assertEquals("Green is not in team \"Red Rockets\".", TeamAdminCommands.transferRefusal(team, UUID.randomUUID(), "Green")?.string)
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
