package immersivequests.model

import immersivequests.TestMinecraft
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class ClaimMapTest {
    private val overworld = ResourceLocation.withDefaultNamespace("overworld")
    private val center = Claim(overworld, 100, -50)
    private val leader = UUID.randomUUID()
    private val team = Team(UUID.randomUUID(), "Red Rockets", leader, listOf(leader), color = 0xFF8800)
    private val zone = Zone(UUID.randomUUID(), "Spawn")

    @Test
    fun `the map goes from the north-west to the south-east around the player`() {
        val chunks = ClaimMap.chunks(center)

        assertEquals(21 * 9, chunks.distinct().size)
        assertEquals(Claim(overworld, 90, -54), chunks.first())
        assertEquals(Claim(overworld, 110, -46), chunks.last())
        assertEquals(center, chunks[chunks.size / 2])
    }

    @Test
    fun `each owner comes once with its chunks of the map`() {
        val far = Claim(overworld, 200, -50)
        val claims = mapOf(center to team, Claim(overworld, 101, -50) to team, Claim(overworld, 102, -50) to zone, far to team)

        val map = ClaimMap.of(center, claims::get)

        assertEquals(
            listOf(
                ClaimMap.Owner(team.id, "Red Rockets", 0xFF8800, listOf(center, Claim(overworld, 101, -50))),
                ClaimMap.Owner(zone.id, "Spawn", null, listOf(Claim(overworld, 102, -50))),
            ),
            map.owners,
        )
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun start() = TestMinecraft.start()
    }
}
