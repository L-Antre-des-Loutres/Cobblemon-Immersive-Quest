package immersivequests.command

import com.mojang.brigadier.CommandDispatcher
import immersivequests.TestMinecraft
import immersivequests.model.Base
import immersivequests.model.Team
import immersivequests.storage.Teams
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.TextColor
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class TeamCommandsTest {
    private val player = UUID.randomUUID()
    private val other = UUID.randomUUID()

    @Test
    fun `every player can use it`() {
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        TeamCommands.register(dispatcher)

        listOf("create Red Rockets", "leave", "leave confirm", "info", "invite Blue", "uninvite Blue", "accept Red Rockets", "decline Red Rockets", "kick Blue", "transfer Blue", "transfer Blue confirm", "rename Blue Lagoon", "color #FF8800", "color reset", "claim", "unclaim", "claims", "info Red Rockets", "list", "setbase").forEach {
            val parsed = dispatcher.parse("iqteams $it", TestMinecraft.commandSource(permission = 0))
            assertTrue(!parsed.reader.canRead() && parsed.context.command != null, it)
        }
    }

    @Test
    fun `names can have letters, digits, spaces and a few symbols`() {
        listOf("Red Rockets", "Équipe_2", "L'Aube-Rouge", "a".repeat(24), "7").forEach {
            assertNull(Team.nameRefusal(it)?.string, it)
        }
    }

    @Test
    fun `says what is wrong with a name`() {
        fun refusal(name: String) = Team.nameRefusal(name)?.string

        assertEquals("A team name cannot be empty.", refusal(""))
        assertEquals("A team name cannot be empty.", refusal("   "))
        assertEquals("A team name can have at most 24 characters.", refusal("a".repeat(25)))
        val characters = "A team name can only contain letters, digits, spaces, - _ and '."
        listOf("§cRed", "Team!", "Red\tRockets", "Fire \uD83D\uDD25").forEach { assertEquals(characters, refusal(it), it) }
        val spaces = "A team name cannot start or end with a space, or have two spaces in a row."
        listOf(" Red", "Red ", "Red  Rockets").forEach { assertEquals(spaces, refusal(it), it) }
    }

    @Test
    fun `a player creates one team, with a name no other team has`() {
        val teams = Teams()
        teams.create("Red Rockets", player)

        assertEquals("You are already in team \"Red Rockets\". Leave it first.", TeamCommands.createRefusal(teams, player, "Blue")?.string)
        assertEquals("A team named \"Red Rockets\" already exists.", TeamCommands.createRefusal(teams, other, "red ROCKETS")?.string)
        assertEquals("A team name cannot be empty.", TeamCommands.createRefusal(teams, other, "")?.string)
        assertNull(TeamCommands.createRefusal(teams, other, "Blue Lagoon"))
    }

    @Test
    fun `only the leader invites, and only players without a team`() {
        val teams = Teams()
        val red = teams.create("Red Rockets", player).id
        val third = UUID.randomUUID()
        teams.create("Blue Lagoon", third)
        val member = UUID.randomUUID()
        teams.invite(red, member)
        teams.join(red, member)
        teams.invite(red, other)
        fun refusal(leader: UUID, invited: UUID) = TeamCommands.inviteRefusal(teams, leader, invited, "Name")?.string

        assertEquals("You are not in a team.", refusal(UUID.randomUUID(), other))
        assertEquals("Only the leader of the team can do that.", refusal(member, UUID.randomUUID()))
        assertEquals("Name is already in your team.", refusal(player, member))
        assertEquals("Name is already in your team.", refusal(player, player))
        assertEquals("Name is already in a team.", refusal(player, third))
        assertEquals("Name has already been invited.", refusal(player, other))
        assertNull(refusal(player, UUID.randomUUID()))
    }

    @Test
    fun `only the leader kicks or transfers, and only other members`() {
        val teams = Teams()
        val red = teams.create("Red Rockets", player).id
        teams.invite(red, other)
        teams.join(red, other)
        fun refusal(leader: UUID, member: UUID?, self: String = "team.cannot_kick_self") =
            TeamCommands.memberRefusal(teams, leader, member, "Name", self)?.string

        assertNull(refusal(player, other))
        assertEquals("You are not in a team.", refusal(UUID.randomUUID(), other))
        assertEquals("Only the leader of the team can do that.", refusal(other, player))
        assertEquals("You cannot kick yourself. Use /iqteams leave to leave the team.", refusal(player, player))
        assertEquals("You are already the leader.", refusal(player, player, "team.already_leader"))
        assertEquals("Name is not in your team.", refusal(player, UUID.randomUUID()))
        assertEquals("Name is not in your team.", refusal(player, null))
    }

    @Test
    fun `only the leader renames, with a name no other team has`() {
        val teams = Teams()
        val red = teams.create("Red Rockets", player).id
        teams.create("Blue Lagoon", UUID.randomUUID())
        teams.invite(red, other)
        teams.join(red, other)
        fun refusal(leader: UUID, name: String) = TeamCommands.renameRefusal(teams, leader, name)?.string

        assertNull(refusal(player, "Green Day"))
        assertNull(refusal(player, "RED ROCKETS"))
        assertEquals("The team is already called \"Red Rockets\".", refusal(player, "Red Rockets"))
        assertEquals("A team named \"Blue Lagoon\" already exists.", refusal(player, "blue lagoon"))
        assertEquals("A team name cannot be empty.", refusal(player, ""))
        assertEquals("Only the leader of the team can do that.", refusal(other, "Green Day"))
        assertEquals("You are not in a team.", refusal(UUID.randomUUID(), "Green Day"))
    }

    @Test
    fun `the invitation has buttons to accept or decline`() {
        val invitation = TeamCommands.invitation("Red", Team(UUID.randomUUID(), "Red Rockets", player, listOf(player)))

        assertEquals("Red invited you to join team \"Red Rockets\". [Accept] [Decline]", invitation.string)
        val buttons = invitation.toFlatList().filter { it.style.clickEvent != null }
        assertEquals(listOf("[Accept]", "[Decline]"), buttons.map { it.string })
        assertEquals(listOf("/iqteams accept Red Rockets", "/iqteams decline Red Rockets"), buttons.map { it.style.clickEvent!!.value })
        assertEquals(listOf(green, red), buttons.map { it.style.color })
    }

    @Test
    fun `the team name is in its colour in the invitation and the info`() {
        val team = Team(UUID.randomUUID(), "Red Rockets", player, listOf(player), color = 0xFF8800)

        val invitation = TeamCommands.invitation("Red", team)
        val info = TeamCommands.describe(team, { "Red" }, { true })

        assertEquals(listOf("/iqteams accept Red Rockets"), invitation.toFlatList().mapNotNull { it.style.clickEvent?.value }.take(1))
        assertEquals("Red Rockets", invitation.toFlatList().single { it.style.color == orange }.string)
        assertEquals("Red Rockets", info.first().toFlatList().single { it.style.color == orange }.string)
    }

    @Test
    fun `colours are written like #FF8800, or reset for none`() {
        val plain = Team(UUID.randomUUID(), "Red Rockets", player, listOf(player))
        val orangeTeam = plain.copy(color = 0xFF8800)
        fun refusal(team: Team, text: String) = TeamCommands.colorChange(team, text).second?.string

        assertEquals(0xFF8800 to null, TeamCommands.colorChange(plain, "#ff8800"))
        assertEquals(0x00AA11 to null, TeamCommands.colorChange(orangeTeam, "00AA11"))
        assertEquals(null to null, TeamCommands.colorChange(orangeTeam, "reset"))
        assertEquals("\"orange\" is not a colour: write it like #FF8800, or reset to have none.", refusal(plain, "orange"))
        assertEquals("\"#FF88\" is not a colour: write it like #FF8800, or reset to have none.", refusal(plain, "#FF88"))
        assertEquals("Team \"Red Rockets\" has no colour.", refusal(plain, "reset"))
        assertEquals("Team \"Red Rockets\" already has the colour #FF8800.", refusal(orangeTeam, "#FF8800"))
        assertEquals("#00AA11", Team.formatColor(0x00AA11))
    }

    @Test
    fun `the directory shows every team with its leader, members and base`() {
        val base = Base(ResourceLocation.withDefaultNamespace("overworld"), 120, 64, -35)
        val red = Team(UUID.randomUUID(), "Red Rockets", player, listOf(player, other), base = base)
        val blue = Team(UUID.randomUUID(), "Blue Lagoon", other, listOf(other))
        val names = mapOf(player to "Red", other to "Blue")

        assertEquals(
            listOf(
                "Teams (2):",
                "- Red Rockets (leader: Red, members: 2, base: minecraft:overworld 120, 64, -35)",
                "- Blue Lagoon (leader: Blue, members: 1, base: none)",
            ),
            TeamCommands.directory(listOf(red, blue), names::getValue).map { it.string },
        )
        assertEquals("Base: minecraft:overworld 120, 64, -35", TeamCommands.describe(red, names::getValue) { true }[3].string)
    }

    @Test
    fun `info also shows who was invited`() {
        val invited = UUID.randomUUID()
        val names = mapOf(player to "Red", invited to "Green")
        val team = Team(UUID.randomUUID(), "Red Rockets", player, listOf(player), listOf(invited))

        val lines = TeamCommands.describe(team, names::getValue) { false }

        assertEquals(listOf("Team \"Red Rockets\"", "Leader: Red", "Members (1): Red", "Base: none", "Invited (1): Green"), lines.map { it.string })
    }

    @Test
    fun `info shows the leader and the members in the order they joined, offline ones in gray`() {
        val names = mapOf(player to "Red", other to "Blue")
        val team = Team(UUID.randomUUID(), "Red Rockets", other, listOf(player, other))

        val lines = TeamCommands.describe(team, { names.getValue(it) }, { it == other })

        assertEquals(listOf("Team \"Red Rockets\"", "Leader: Blue", "Members (2): Red, Blue", "Base: none"), lines.map { it.string })
        assertEquals(listOf("Blue" to white, "Red" to gray, "Blue" to white), colored(lines))
    }

    /** The colored parts of [lines]: the player names. */
    private fun colored(lines: List<Component>): List<Pair<String, TextColor?>> =
        lines.flatMap { it.toFlatList() }.filter { it.style.color != null }.map { it.string to it.style.color }

    private val white = TextColor.fromLegacyFormat(ChatFormatting.WHITE)
    private val gray = TextColor.fromLegacyFormat(ChatFormatting.GRAY)
    private val green = TextColor.fromLegacyFormat(ChatFormatting.GREEN)
    private val orange = TextColor.fromRgb(0xFF8800)
    private val red = TextColor.fromLegacyFormat(ChatFormatting.RED)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
