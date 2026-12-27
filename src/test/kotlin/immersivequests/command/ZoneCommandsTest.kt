package immersivequests.command

import immersivequests.TestMinecraft
import immersivequests.model.Claim
import immersivequests.storage.Claims
import immersivequests.storage.Teams
import immersivequests.storage.Zones
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class ZoneCommandsTest {
    private val teams = Teams()
    private val claims = Claims()
    private val zones = Zones()
    private val centre = Claim(ResourceLocation.withDefaultNamespace("overworld"), 3, -5)

    @Test
    fun `a radius takes the square of chunks around`() {
        assertEquals(listOf(centre), ZoneCommands.around(centre, 0))
        val square = ZoneCommands.around(centre, 2)
        assertEquals(25, square.toSet().size)
        assertTrue(square.contains(centre.copy(x = 1, z = -7)) && square.contains(centre.copy(x = 5, z = -3)))
    }

    @Test
    fun `a zone never takes the chunks of a team or another zone`() {
        val spawn = zones.byId(Zones.DEFAULT)!!
        val square = ZoneCommands.around(centre, 1)
        fun claimable() = ZoneCommands.claimable(teams, zones, claims, spawn, square)

        claims.claim(centre, spawn.id)
        assertEquals(8, claimable().first.size)
        assertNull(claimable().second)

        claims.claim(centre.copy(x = 4), teams.create("Red Rockets", UUID.randomUUID()).id)
        assertEquals(
            "Nothing added: 1 of these chunks are taken. The first is chunk 4, -5 (from block 64, -80), which belongs to Red Rockets. " +
                "Stand in it and type /immersivequests claims free first.",
            claimable().second?.string,
        )
        assertEquals("The zone \"Server\" already has all these chunks.", ZoneCommands.claimable(teams, zones, claims, spawn, listOf(centre)).second?.string)
    }

    @Test
    fun `two zones cannot have the same name`() {
        val arena = zones.create("Arena")

        assertEquals("A zone named \"Arena\" already exists.", ZoneCommands.nameRefusal(zones, null, "arena")?.string)
        assertNull(ZoneCommands.nameRefusal(zones, arena, "ARENA"))
        assertEquals("The name cannot be empty.", ZoneCommands.nameRefusal(zones, null, " ")?.string)
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
