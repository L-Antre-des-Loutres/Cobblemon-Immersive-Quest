package immersivequests.network

import immersivequests.ImmersiveQuests
import immersivequests.TestMinecraft
import immersivequests.model.Claim
import immersivequests.model.ClaimMap
import immersivequests.model.ClaimSetting
import immersivequests.model.Base
import immersivequests.model.Emblem
import immersivequests.model.Team
import immersivequests.model.TeamInfo
import immersivequests.model.TeamInvitation
import io.netty.buffer.Unpooled
import io.netty.handler.codec.DecoderException
import net.minecraft.core.RegistryAccess
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class TeamPayloadsTest {
    private val leader = UUID.randomUUID()
    private val member = UUID.randomUUID()
    private val emblem = Emblem(List(Emblem.PIXELS) { if (it % 3 == 0) Emblem.TRANSPARENT else (0xFF shl 24) or it })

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
        val invitations = listOf(
            TeamInvitation(UUID.randomUUID(), "Blue Lagoon", "Blue", member, emblem, 0x3366FF),
            TeamInvitation(UUID.randomUUID(), "L'Aube", "Gold", UUID.randomUUID()),
        )

        assertEquals(TeamPayload(team), sentThrough(TeamPayload.CODEC, TeamPayload(team)))
        val claims = listOf(Claim(ResourceLocation.withDefaultNamespace("overworld"), 3, -5), Claim(ResourceLocation.withDefaultNamespace("the_nether"), -1, 0))
        val base = Base(ResourceLocation.withDefaultNamespace("overworld"), 120, -64, -35)
        val dressed = TeamPayload(team.copy(emblem = emblem, color = 0xFF8800, claims = claims, claimLimit = 32, base = base, allowed = setOf(ClaimSetting.DOORS, ClaimSetting.ANIMALS)))
        assertEquals(dressed, sentThrough(TeamPayload.CODEC, dressed))
        assertEquals(TeamPayload(null, invitations), sentThrough(TeamPayload.CODEC, TeamPayload(null, invitations)))
    }

    @Test
    fun `player receives the same directory, without invitations`() {
        val invited = UUID.randomUUID()
        val red = Team(UUID.randomUUID(), "Red Rockets", leader, listOf(leader), listOf(invited), color = 0xFF8800)
        val teams = listOf(TeamInfo.public(red, { "Red" }) { true }, TeamInfo.public(red.copy(id = UUID.randomUUID(), name = "Blue"), { "Blue" }) { false })

        assertEquals(DirectoryPayload(teams), sentThrough(DirectoryPayload.CODEC, DirectoryPayload(teams)))
        assertEquals(emptyList<TeamInfo.Member>(), teams.first().invited)
    }

    @Test
    fun `player receives the same claim map`() {
        val overworld = ResourceLocation.withDefaultNamespace("overworld")
        val sent = ClaimMapPayload(ClaimMap(Claim(overworld, -3, 7), listOf(
            ClaimMap.Owner(UUID.randomUUID(), "Équipe Rouge", 0xFF8800, listOf(Claim(overworld, -4, 7), Claim(overworld, -3, 7))),
            ClaimMap.Owner(UUID.randomUUID(), "Server", null, listOf(Claim(overworld, 0, 9))),
        )))

        assertEquals(sent, sentThrough(ClaimMapPayload.CODEC, sent))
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
    fun `server receives the same emblem, or none`() {
        assertEquals(TeamEmblemPayload(emblem), sentThrough(TeamEmblemPayload.CODEC, TeamEmblemPayload(emblem)))
        assertEquals(TeamEmblemPayload(null), sentThrough(TeamEmblemPayload.CODEC, TeamEmblemPayload(null)))
    }

    @Test
    fun `server refuses an emblem of the wrong size`() {
        val buffer = RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY)
        buffer.writeBoolean(true)
        buffer.writeVarInt(3)
        repeat(3) { buffer.writeInt(-1) }

        assertThrows(DecoderException::class.java) { TeamEmblemPayload.CODEC.decode(buffer) }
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
