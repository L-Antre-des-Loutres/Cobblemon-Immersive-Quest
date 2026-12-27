package immersivequests.screen

import immersivequests.TestMinecraft
import immersivequests.model.TeamInfo
import net.minecraft.network.chat.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class MembersSectionTest {
    private val red = TeamInfo.Member(UUID.randomUUID(), "Red", online = true)
    private val blue = TeamInfo.Member(UUID.randomUUID(), "Blue", online = false)
    private val team = TeamInfo(UUID.randomUUID(), "Red Rockets", red.id, listOf(blue, red))

    private fun shown(leader: Boolean, refusal: Component? = null) = MembersSection.lines(team, leader, refusal)
        .map { line -> (listOf(line.text.string) + line.buttons.map { "[${it.label.string}|${it.confirm?.string}]" }).joinToString(" ") }

    @Test
    fun `members come in the order they joined, with their head`() {
        assertEquals(listOf("Members: 1/2 online", "Blue (offline)", "Red (leader)"), shown(leader = false))
        assertEquals(listOf(null, HeadLineIcon(blue.id), HeadLineIcon(red.id)), MembersSection.lines(team, false, null).map { it.icon })
    }

    @Test
    fun `the leader manages the others in two clicks, not themselves`() {
        assertEquals(
            listOf("Members: 1/2 online", "No", "Blue (offline) [Make leader|Sure?] [Kick|Sure?]", "Red (leader)"),
            shown(leader = true, Component.literal("No")),
        )
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun start() = TestMinecraft.start()
    }
}
