package immersivequests.screen

import immersivequests.TestMinecraft
import immersivequests.model.TeamInfo
import immersivequests.model.TeamInvitation
import net.minecraft.network.chat.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class InvitationsSectionTest {
    private val red = player("Red")
    private val blue = player("Blue")
    private val green = player("Green")
    private val team = TeamInfo(UUID.randomUUID(), "Red Rockets", red.id, listOf(red), listOf(blue))

    private fun player(name: String) = TeamInfo.Member(UUID.randomUUID(), name, online = true)

    /** Like "Blue [Cancel]". */
    private fun shown(lines: List<TeamLine>) = lines.filterIsInstance<TeamText>()
        .map { line -> (listOf(line.text.string) + line.buttons.map { "[${it.label.string}]" }).joinToString(" ") }

    @Test
    fun `a player without a team answers each invitation`() {
        val invitations = listOf(
            TeamInvitation(UUID.randomUUID(), "Red Rockets", "Red", red.id, color = 0xFF8800),
            TeamInvitation(UUID.randomUUID(), "L'Aube", "Gold", UUID.randomUUID()),
        )
        assertEquals(
            listOf("Too late", "Red Rockets (from Red) [Accept] [Decline]", "L'Aube (from Gold) [Accept] [Decline]"),
            shown(InvitationsSection.received(invitations, Component.literal("Too late"))),
        )
        assertEquals(listOf("You have no invitations."), shown(InvitationsSection.received(emptyList(), null)))
    }

    @Test
    fun `players invited since the list came are left out`() {
        assertEquals(listOf("Players online without a team:", "Green [Invite]"), shown(InvitationsSection.invitable(team, listOf(blue, green))))
        assertEquals(listOf("No other player online without a team."), shown(InvitationsSection.invitable(team, listOf(blue))))
    }

    @Test
    fun `only the leader cancels an invitation`() {
        assertEquals(listOf("Invitations sent (1):", "Blue [Cancel]"), shown(InvitationsSection.sent(team, leader = true)))
        assertEquals(listOf("Invitations sent (1):", "Blue"), shown(InvitationsSection.sent(team, leader = false)))
        assertTrue(InvitationsSection.sent(team.copy(invited = emptyList()), leader = true).isEmpty())
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun start() = TestMinecraft.start()
    }
}
