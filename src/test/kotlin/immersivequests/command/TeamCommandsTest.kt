package immersivequests.command

import com.mojang.brigadier.CommandDispatcher
import immersivequests.TestMinecraft
import immersivequests.model.Team
import immersivequests.storage.Teams
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.TextColor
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

        listOf("create Red Rockets", "leave", "leave confirm", "info").forEach {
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
    fun `info shows the leader and the members in the order they joined, offline ones in gray`() {
        val names = mapOf(player to "Red", other to "Blue")
        val team = Team(UUID.randomUUID(), "Red Rockets", other, listOf(player, other))

        val lines = TeamCommands.describe(team, { names.getValue(it) }, { it == other })

        assertEquals(listOf("Team \"Red Rockets\"", "Leader: Blue", "Members (2): Red, Blue"), lines.map { it.string })
        assertEquals(listOf("Blue" to white, "Red" to gray, "Blue" to white), colored(lines))
    }

    /** The colored parts of [lines]: the player names. */
    private fun colored(lines: List<Component>): List<Pair<String, TextColor?>> =
        lines.flatMap { it.toFlatList() }.filter { it.style.color != null }.map { it.string to it.style.color }

    private val white = TextColor.fromLegacyFormat(ChatFormatting.WHITE)
    private val gray = TextColor.fromLegacyFormat(ChatFormatting.GRAY)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
