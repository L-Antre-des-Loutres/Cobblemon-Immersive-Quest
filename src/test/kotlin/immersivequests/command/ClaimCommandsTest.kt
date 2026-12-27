package immersivequests.command

import immersivequests.TestMinecraft
import immersivequests.model.Base
import immersivequests.model.Claim
import immersivequests.model.ClaimSetting
import immersivequests.storage.Claims
import immersivequests.storage.Teams
import immersivequests.storage.Zones
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class ClaimCommandsTest {
    private val teams = Teams()
    private val claims = Claims()
    private val zones = Zones()
    private val leader = UUID.randomUUID()
    private val member = UUID.randomUUID()
    private val stranger = UUID.randomUUID()
    private val home = Claim(ResourceLocation.withDefaultNamespace("overworld"), 3, -5)
    private val next = Claim(ResourceLocation.withDefaultNamespace("overworld"), 4, -5)

    private fun claimRefusal(player: UUID, claim: Claim, limit: Int = 2) =
        ClaimCommands.claimRefusal(teams, claims, zones, player, claim, limit)?.string

    @Test
    fun `only the leader claims, up to the limit`() {
        val red = teams.create("Red Rockets", leader)
        teams.add(red.id, member)

        assertNull(claimRefusal(leader, home))
        claims.claim(home, red.id)
        assertEquals("Your team already claims this chunk.", claimRefusal(leader, home))
        assertEquals("Only the leader of the team can do that.", claimRefusal(member, next))
        assertEquals("You are not in a team.", claimRefusal(stranger, next))
        assertEquals("Your team cannot claim more than 1 chunks: the limit grows with its 2 members.", claimRefusal(leader, next, limit = 1))
    }

    @Test
    fun `claim settings change only when they are known and different`() {
        val red = teams.create("Red Rockets", leader)

        assertEquals(ClaimSetting.DOORS to null, ClaimCommands.settingChange(red, "doors", true))
        val unknown = ClaimCommands.settingChange(red, "flying", true)
        assertNull(unknown.first)
        assertEquals("Unknown setting \"flying\". The settings are: doors, controls, containers, workstations, cobblemon, animals.", unknown.second?.string)
        assertEquals("Doors, trapdoors and fence gates: already forbidden.", ClaimCommands.settingChange(red, "doors", false).second?.string)
        val open = red.copy(allowed = setOf(ClaimSetting.DOORS))
        assertEquals("Doors, trapdoors and fence gates: already allowed.", ClaimCommands.settingChange(open, "doors", true).second?.string)
        assertNull(ClaimCommands.settingChange(open, "doors", false).second)
    }

    @Test
    fun `each claim setting is listed with its state`() {
        val red = teams.create("Red Rockets", leader).copy(allowed = setOf(ClaimSetting.CONTAINERS))
        val lines = ClaimCommands.describeSettings(red, net.minecraft.network.chat.Component.literal("Settings")).map { it.string }

        assertEquals("Settings", lines.first())
        assertEquals(ClaimSetting.entries.size + 1, lines.size)
        assertEquals("- Chests and other containers: allowed", lines[3])
        assertEquals("- Hitting and using animals: forbidden", lines.last())
    }

    @Test
    fun `teams cannot claim in a zone or a closed dimension`() {
        teams.create("Red Rockets", leader)
        claims.claim(home, Zones.DEFAULT)

        assertEquals("The server protects this land: Server.", claimRefusal(leader, home))
        claims.setClosed(next.dimension, true)
        assertEquals("Teams cannot claim chunks in this dimension.", claimRefusal(leader, next))
        claims.setClosed(next.dimension, false)
        assertNull(claimRefusal(leader, next))
    }

    @Test
    fun `a chunk of another team cannot be claimed or freed`() {
        val red = teams.create("Red Rockets", leader)
        teams.create("Blue Lagoon", stranger)
        claims.claim(home, red.id)

        assertEquals("This chunk belongs to team Red Rockets.", claimRefusal(stranger, home))
        assertEquals("Your team does not claim this chunk.", ClaimCommands.unclaimRefusal(teams, claims, stranger, home)?.string)
        assertNull(ClaimCommands.unclaimRefusal(teams, claims, leader, home))
    }

    @Test
    fun `the base goes to the oldest claim left when its chunk is freed, or away`() {
        val dimension = ResourceLocation.withDefaultNamespace("overworld")
        val base = Base(dimension, 50, 70, -70)
        val far = Claim(dimension, 10, 10)
        val centre = { claim: Claim -> Base(claim.dimension, claim.blockX + 8, 64, claim.blockZ + 8) }

        assertEquals(Base(dimension, 72, 64, -72), ClaimCommands.baseAfterUnclaim(base, home, listOf(next, far), centre))
        assertNull(ClaimCommands.baseAfterUnclaim(base, home, emptyList(), centre))
        assertEquals(base, ClaimCommands.baseAfterUnclaim(base, next, listOf(home, far), centre))
        assertNull(ClaimCommands.baseAfterUnclaim(null, home, listOf(next), centre))
    }

    @Test
    fun `the list shows each chunk and where it starts`() {
        assertEquals(
            listOf("Claims (1/16):", "- minecraft:overworld, chunk 3, -5 (from block 48, -80)"),
            ClaimCommands.describe(listOf(home), 16).map { it.string },
        )
        assertEquals(
            listOf("Your team has no claims yet (limit: 16). Stand in a chunk and type /iqteams claim."),
            ClaimCommands.describe(emptyList(), 16).map { it.string },
        )
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
