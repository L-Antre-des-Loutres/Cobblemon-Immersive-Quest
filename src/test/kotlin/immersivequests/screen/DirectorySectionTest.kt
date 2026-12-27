package immersivequests.screen

import immersivequests.TestMinecraft
import immersivequests.model.Base
import immersivequests.model.TeamInfo
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class DirectorySectionTest {
    private val red = TeamInfo.Member(UUID.randomUUID(), "Red", online = true)
    private val blue = TeamInfo.Member(UUID.randomUUID(), "Blue", online = false)
    private val rockets = TeamInfo(
        UUID.randomUUID(), "Red Rockets", red.id, listOf(red, blue), color = 0xFF8800,
        base = Base(ResourceLocation.withDefaultNamespace("overworld"), 120, 64, -35),
    )
    private val lagoon = TeamInfo(UUID.randomUUID(), "Blue Lagoon", blue.id, listOf(blue))

    /** Like "Red [Kick]". */
    private fun shown(lines: List<TeamText>) = lines.map { line -> (listOf(line.text.string) + line.buttons.map { "[${it.label.string}]" }).joinToString(" ") }

    @Test
    fun `each team has a line with its icon`() {
        val lines = DirectorySection.list(listOf(rockets, lagoon), own = null)

        assertEquals(listOf("Teams (2):", "Red Rockets - 1/2 online [View]", "Blue Lagoon - 0/1 online [View]"), shown(lines))
        assertEquals(listOf(null, rockets, lagoon), lines.map { (it.icon as? TeamLineIcon)?.team })
        assertEquals(listOf("There are no teams yet."), shown(DirectorySection.list(emptyList(), own = null)))
    }

    @Test
    fun `the player's own team comes first and stands out, the others keep their order`() {
        val other = lagoon.copy(id = UUID.randomUUID(), name = "Zebras")
        val lines = DirectorySection.list(listOf(lagoon, rockets, other), own = rockets.id).drop(1)

        assertEquals(listOf(rockets, lagoon, other), lines.map { (it.icon as TeamLineIcon).team })
        assertEquals(listOf(true, false, false), lines.map { it.background != null })
    }

    @Test
    fun `a team shows its leader, base and members, and nothing to manage them`() {
        assertEquals(
            listOf("Red Rockets [Back]", "Leader: Red", "Base: minecraft:overworld 120, 64, -35", "Members (2):", "- Red", "- Blue (offline)"),
            shown(DirectorySection.details(rockets)),
        )
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun start() = TestMinecraft.start()
    }
}
