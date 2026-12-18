package immersivequests.storage

import immersivequests.TestMinecraft
import net.minecraft.core.RegistryAccess
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class TeamsTest {
    private val teams = Teams()
    private val leader = UUID.randomUUID()
    private val second = UUID.randomUUID()
    private val third = UUID.randomUUID()

    @Test
    fun `the creator leads a new team alone`() {
        val team = teams.create("Red Rockets", leader)

        assertEquals(leader, team.leader)
        assertEquals(listOf(leader), team.members)
        assertEquals(team, teams.of(leader))
        assertEquals(team, teams.byId(team.id))
        assertNull(teams.of(second))
        assertTrue(teams.isDirty)
    }

    @Test
    fun `names are found ignoring case`() {
        val team = teams.create("Équipe Rouge", leader)

        assertEquals(team, teams.named("équipe rouge"))
        assertEquals(team, teams.named("ÉQUIPE ROUGE"))
        assertNull(teams.named("Équipe Bleue"))
    }

    @Test
    fun `the team is deleted when its last member leaves`() {
        val team = teams.create("Red Rockets", leader)
        teams.isDirty = false

        assertEquals(team, teams.leave(leader))
        assertNull(teams.of(leader))
        assertNull(teams.byId(team.id))
        assertTrue(teams.all.isEmpty())
        assertTrue(teams.isDirty)
    }

    @Test
    fun `the oldest member leads when the leader leaves`() {
        val loaded = Teams.load(saved(team(leader = leader, members = listOf(leader, second, third))))
        val id = loaded.of(leader)!!.id

        loaded.leave(leader)

        val team = loaded.byId(id)!!
        assertEquals(second, team.leader)
        assertEquals(listOf(second, third), team.members)
    }

    @Test
    fun `the leader stays when another member leaves`() {
        val loaded = Teams.load(saved(team(leader = third, members = listOf(leader, second, third))))

        loaded.leave(second)

        val team = loaded.of(leader)!!
        assertEquals(third, team.leader)
        assertEquals(listOf(leader, third), team.members)
        assertNull(loaded.of(second))
    }

    @Test
    fun `tells which players to update`() {
        val told = mutableListOf<Collection<UUID>>()
        val loaded = Teams.load(saved(team(leader = leader, members = listOf(leader, second))))
        loaded.onChange = { told += it }

        loaded.create("Blue Lagoon", third)
        loaded.leave(second)
        loaded.leave(UUID.randomUUID())

        // The one who left too, since they no longer have a team
        assertEquals(listOf(listOf(third), listOf(leader, second)), told)
    }

    @Test
    fun `leaving without a team changes nothing`() {
        teams.create("Red Rockets", leader)
        teams.isDirty = false

        assertNull(teams.leave(second))
        assertEquals(1, teams.all.size)
        assertTrue(!teams.isDirty)
    }

    @Test
    fun `teams are the same after saving and loading`() {
        val first = teams.create("Red Rockets", leader)
        val other = teams.create("Blue Lagoon", second)

        val loaded = Teams.load(teams.save(CompoundTag(), RegistryAccess.EMPTY))

        assertEquals(listOf(first, other), loaded.all.toList())
    }

    @Test
    fun `damaged teams and members are skipped`() {
        val id = UUID.randomUUID()
        val loaded = Teams.load(saved(
            team(id = "not an id"),
            team(name = ""),
            team(members = emptyList()),
            team(id = id.toString(), leader = UUID.randomUUID(), members = listOf(leader), extra = "broken"),
            // Already in the team above, and the same id
            team(members = listOf(leader, second)),
            team(id = id.toString(), members = listOf(third)),
        ))

        assertEquals(2, loaded.all.size)
        // A leader who is not a member is replaced by the oldest member
        assertEquals(leader, loaded.byId(id)!!.leader)
        assertEquals(listOf(leader), loaded.byId(id)!!.members)
        assertEquals(listOf(second), loaded.of(second)!!.members)
        assertNull(loaded.of(third))
    }

    private fun saved(vararg teams: CompoundTag) = CompoundTag().apply { put("teams", ListTag().apply { addAll(teams) }) }

    private fun team(
        id: String = UUID.randomUUID().toString(),
        name: String = "Team",
        leader: UUID? = null,
        members: List<UUID> = listOf(UUID.randomUUID()),
        extra: String? = null,
    ) = CompoundTag().apply {
        putString("id", id)
        putString("name", name)
        putString("leader", (leader ?: members.firstOrNull() ?: UUID.randomUUID()).toString())
        put("members", ListTag().apply {
            members.forEach { add(StringTag.valueOf(it.toString())) }
            if (extra != null) add(StringTag.valueOf(extra))
        })
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
