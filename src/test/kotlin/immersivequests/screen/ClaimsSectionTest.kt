package immersivequests.screen

import immersivequests.TestMinecraft
import immersivequests.model.Claim
import immersivequests.model.ClaimMap
import immersivequests.model.ClaimSetting
import immersivequests.model.TeamInfo
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.joml.Vector2i
import java.util.UUID

class ClaimsSectionTest {
    private val here = Claim(ResourceLocation.withDefaultNamespace("overworld"), 3, -5)
    private val red = TeamInfo.Member(UUID.randomUUID(), "Red", online = true)
    private val team = TeamInfo(UUID.randomUUID(), "Red Rockets", red.id, listOf(red), claimLimit = 16, allowed = setOf(ClaimSetting.DOORS))

    private fun claims(team: TeamInfo, leader: Boolean, refusal: Component? = null) =
        ClaimsSection.lines(team, ClaimMap(here, emptyList()), here, leader, refusal)

    private fun buttons(lines: List<TeamLine>) = lines.filterIsInstance<TeamText>().flatMap { it.buttons }.map { it.label.string to it.confirm }

    @Test
    fun `the leader claims the chunk they stand in, or frees it in one click`() {
        assertEquals("Claims: 0/16", (claims(team, leader = true).first() as TeamText).text.string)
        assertEquals(listOf("Claim this chunk" to null), buttons(claims(team, leader = true)))
        assertEquals(listOf("Free this chunk" to null), buttons(claims(team.copy(claims = listOf(here)), leader = true)))
    }

    @Test
    fun `the other members only see the map`() {
        val lines = claims(team, leader = false)

        assertEquals(emptyList<Any>(), buttons(lines))
        assertNull(lines.filterIsInstance<TeamMap>().single().remove)
    }

    @Test
    fun `a refusal takes the place of the help`() {
        assertEquals(listOf("Claims: 0/16", "No"), claims(team, leader = true, Component.literal("No")).filterIsInstance<TeamText>().map { it.text.string })
    }

    @Test
    fun `each place of the map is a chunk`() {
        assertEquals(0, ClaimMapWidget.indexAt(0.0, 0.0))
        assertEquals(0, ClaimMapWidget.indexAt(10.9, 10.9))
        assertEquals(1, ClaimMapWidget.indexAt(11.0, 0.0))
        assertEquals(21, ClaimMapWidget.indexAt(0.0, 11.0))
        assertEquals(188, ClaimMapWidget.indexAt(ClaimMapWidget.WIDTH - 1.0, ClaimMapWidget.HEIGHT - 1.0))
        assertNull(ClaimMapWidget.indexAt(-0.5, 0.0))
        assertNull(ClaimMapWidget.indexAt(0.0, 99.0))
    }

    @Test
    fun `the tooltip is just above its chunk, inside the screen`() {
        assertEquals(Vector2i(150, 76), ClaimMapWidget.above(middle = 200, top = 100, width = 100, height = 20, screenWidth = 400))
        assertEquals(Vector2i(296, 76), ClaimMapWidget.above(middle = 390, top = 100, width = 100, height = 20, screenWidth = 400))
        assertEquals(Vector2i(4, 4), ClaimMapWidget.above(middle = 10, top = 10, width = 100, height = 20, screenWidth = 400))
    }

    @Test
    fun `every member sees the permissions, and only the leader changes them`() {
        fun checks(leader: Boolean) = PermissionsSection.lines(team, leader, null).filterIsInstance<TeamCheck>()

        assertEquals(ClaimSetting.entries.map { it == ClaimSetting.DOORS }, checks(leader = true).map { it.ticked })
        assertEquals(true, checks(leader = true).all { it.press != null })
        assertEquals(true, checks(leader = false).all { it.press == null })
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun start() = TestMinecraft.start()
    }
}
