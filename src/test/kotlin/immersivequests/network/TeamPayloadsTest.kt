package immersivequests.network

import immersivequests.ImmersiveQuests
import immersivequests.TestMinecraft
import immersivequests.model.Team
import immersivequests.model.TeamInfo
import io.netty.buffer.Unpooled
import net.minecraft.core.RegistryAccess
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class TeamPayloadsTest {
    private val leader = UUID.randomUUID()
    private val member = UUID.randomUUID()

    @Test
    fun `the tablet gets each member's name and whether they are online, in the order they joined`() {
        val team = Team(UUID.randomUUID(), "Red Rockets", leader, listOf(member, leader))

        val info = TeamInfo.of(team, { if (it == leader) "Red" else "Blue" }, { it == leader })

        assertEquals(team.id, info.id)
        assertEquals("Red Rockets", info.name)
        assertEquals(leader, info.leader)
        assertEquals(listOf(TeamInfo.Member(member, "Blue", false), TeamInfo.Member(leader, "Red", true)), info.members)
    }

    @Test
    fun `player receives the same team`() {
        val team = TeamInfo(UUID.randomUUID(), "Équipe Rouge", leader, listOf(TeamInfo.Member(leader, "Red", true), TeamInfo.Member(member, "Blue", false)))

        assertEquals(TeamPayload(team), sentThrough(TeamPayload.CODEC, TeamPayload(team)))
        assertEquals(TeamPayload(null), sentThrough(TeamPayload.CODEC, TeamPayload(null)))
    }

    @Test
    fun `player receives the same refusal`() {
        val sent = TeamRefusalPayload(ImmersiveQuests.message("team.name_taken", "Red Rockets"))

        assertEquals(sent.message.string, sentThrough(TeamRefusalPayload.CODEC, sent).message.string)
    }

    @Test
    fun `server receives the same requests`() {
        assertEquals(CreateTeamPayload("Red Rockets"), sentThrough(CreateTeamPayload.CODEC, CreateTeamPayload("Red Rockets")))
        assertSame(LeaveTeamPayload, sentThrough(LeaveTeamPayload.CODEC, LeaveTeamPayload))
    }

    private fun <T : Any> sentThrough(codec: StreamCodec<RegistryFriendlyByteBuf, T>, payload: T): T {
        val buffer = RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY)
        codec.encode(buffer, payload)
        return codec.decode(buffer)
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
