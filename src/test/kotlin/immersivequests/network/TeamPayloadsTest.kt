package immersivequests.network

import immersivequests.ImmersiveQuests
import immersivequests.TestMinecraft
import immersivequests.model.Team
import immersivequests.model.TeamInfo
import immersivequests.model.TeamInvitation
import io.netty.buffer.Unpooled
import io.netty.handler.codec.DecoderException
import net.minecraft.core.RegistryAccess
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class TeamPayloadsTest {
    private val leader = UUID.randomUUID()
    private val member = UUID.randomUUID()

    @Test
    fun `the tablet gets each player's name and whether they are online, in the order they joined or were invited`() {
        val invited = UUID.randomUUID()
        val team = Team(UUID.randomUUID(), "Red Rockets", leader, listOf(member, leader), listOf(invited))
        val names = mapOf(leader to "Red", member to "Blue", invited to "Green")

        val info = TeamInfo.of(team, names::getValue) { it == leader }

        assertEquals(team.id, info.id)
        assertEquals("Red Rockets", info.name)
        assertEquals(leader, info.leader)
        assertEquals(listOf(TeamInfo.Member(member, "Blue", false), TeamInfo.Member(leader, "Red", true)), info.members)
        assertEquals(listOf(TeamInfo.Member(invited, "Green", false)), info.invited)
    }

    @Test
    fun `player receives the same team and invitations`() {
        val team = TeamInfo(
            UUID.randomUUID(), "Équipe Rouge", leader,
            listOf(TeamInfo.Member(leader, "Red", true), TeamInfo.Member(member, "Blue", false)),
            listOf(TeamInfo.Member(UUID.randomUUID(), "Green", true)),
        )
        val invitations = listOf(TeamInvitation(UUID.randomUUID(), "Blue Lagoon", "Blue"), TeamInvitation(UUID.randomUUID(), "L'Aube", "Gold"))

        assertEquals(TeamPayload(team), sentThrough(TeamPayload.CODEC, TeamPayload(team)))
        assertEquals(TeamPayload(null, invitations), sentThrough(TeamPayload.CODEC, TeamPayload(null, invitations)))
    }

    @Test
    fun `player receives the same invitable players`() {
        val sent = InvitablePlayersPayload(listOf(TeamInfo.Member(member, "Blue", true), TeamInfo.Member(leader, "Red", true)))

        assertEquals(sent, sentThrough(InvitablePlayersPayload.CODEC, sent))
    }

    @Test
    fun `player receives the same refusal`() {
        val sent = TeamRefusalPayload(ImmersiveQuests.message("team.name_taken", "Red Rockets"))

        assertEquals(sent.message.string, sentThrough(TeamRefusalPayload.CODEC, sent).message.string)
    }

    @Test
    fun `server receives the same requests`() {
        TeamRequestPayload.Action.entries.forEach {
            val sent = TeamRequestPayload(it, "Red Rockets")
            assertEquals(sent, sentThrough(TeamRequestPayload.CODEC, sent))
        }
    }

    @Test
    fun `server refuses an unknown request`() {
        val buffer = RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY)
        buffer.writeVarInt(TeamRequestPayload.Action.entries.size)
        buffer.writeUtf("")

        assertThrows(DecoderException::class.java) { TeamRequestPayload.CODEC.decode(buffer) }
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
