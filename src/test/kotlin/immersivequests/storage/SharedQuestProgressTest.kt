package immersivequests.storage

import immersivequests.TestMinecraft
import immersivequests.model.Team
import net.minecraft.core.RegistryAccess
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class SharedQuestProgressTest {
    private val leader = UUID.randomUUID()
    private val member = UUID.randomUUID()
    private val alone = UUID.randomUUID()
    private val team = Team(UUID.randomUUID(), "Red Rockets", leader, listOf(leader, member))
    private val shared = id("team_hunt")
    private val solo = id("solo_errand")
    private val progress = withTeams(QuestProgress())

    private fun withTeams(progress: QuestProgress) = progress.apply {
        teamOf = { if (it in team.members) team else null }
        isShared = { it == shared }
    }

    @Test
    fun `accepting a shared quest accepts it for the whole team`() {
        assertTrue(progress.accept(member, shared))

        assertEquals(setOf(shared), progress.acceptedBy(leader))
        assertEquals(setOf(shared), progress.acceptedBy(member))
        assertFalse(progress.accept(leader, shared))
        assertTrue(progress.acceptedBy(alone).isEmpty())
    }

    @Test
    fun `other side quests stay with each player`() {
        progress.accept(member, solo)

        assertEquals(setOf(solo), progress.acceptedBy(member))
        assertTrue(progress.acceptedBy(leader).isEmpty())
    }

    @Test
    fun `a player without a team works on a shared quest alone`() {
        progress.accept(alone, shared)
        progress.add(alone, shared, "catch", 1, 3)

        assertEquals(setOf(shared), progress.acceptedBy(alone))
        assertEquals(mapOf("catch" to 1), progress.countsOf(alone, shared))
        assertTrue(progress.acceptedBy(leader).isEmpty())
    }

    @Test
    fun `every member counts for the team, and everyone online is told`() {
        val counted = mutableListOf<Pair<UUID, Int>>()
        progress.onCounted = { player, _, _, count -> counted += player to count }
        progress.accept(leader, shared)

        progress.add(leader, shared, "catch", 1, 3)
        progress.add(member, shared, "catch", 1, 3)

        assertEquals(mapOf("catch" to 2), progress.countsOf(leader, shared))
        assertEquals(mapOf(shared to mapOf("catch" to 2)), progress.countsBy(member))
        assertEquals(listOf(leader to 1, member to 1, leader to 2, member to 2), counted)
    }

    @Test
    fun `completing a shared quest completes it for every member`() {
        val completed = mutableListOf<UUID>()
        progress.onCompleted = { player, _ -> completed += player }
        progress.accept(leader, shared)
        progress.add(leader, shared, "catch", 1, 3)

        assertTrue(progress.complete(member, shared))

        assertEquals(setOf(shared), progress.completedBy(leader))
        assertEquals(setOf(shared), progress.completedBy(member))
        assertEquals(listOf(leader, member), completed)
        assertTrue(progress.acceptedBy(leader).isEmpty())
        assertTrue(progress.countsOf(leader, shared).isEmpty())
        assertFalse(progress.complete(leader, shared))
    }

    @Test
    fun `abandoning a shared quest abandons it for the whole team`() {
        progress.accept(leader, shared)
        progress.add(member, shared, "catch", 1, 3)

        assertTrue(progress.abandon(leader, shared))

        assertTrue(progress.acceptedBy(member).isEmpty())
        assertTrue(progress.countsOf(member, shared).isEmpty())
    }

    @Test
    fun `resetting a player also clears the shared progress of their team`() {
        progress.accept(leader, shared)
        progress.accept(member, solo)

        assertTrue(progress.reset(member, setOf(shared)))
        assertTrue(progress.acceptedBy(leader).isEmpty())
        assertEquals(setOf(solo), progress.acceptedBy(member))

        progress.accept(leader, shared)
        assertTrue(progress.reset(member))
        assertTrue(progress.acceptedBy(leader).isEmpty())
        assertTrue(progress.acceptedBy(member).isEmpty())
    }

    @Test
    fun `shared progress is the same after saving and loading`() {
        progress.accept(leader, shared)
        progress.add(member, shared, "catch", 2, 3)

        val loaded = withTeams(QuestProgress.load(progress.save(CompoundTag(), RegistryAccess.EMPTY)))

        assertEquals(setOf(shared), loaded.acceptedBy(member))
        assertEquals(mapOf("catch" to 2), loaded.countsOf(leader, shared))
    }

    @Test
    fun `the progress of a deleted team is dropped`() {
        progress.accept(leader, shared)

        progress.forgetTeam(team.id)

        assertTrue(progress.acceptedBy(leader).isEmpty())
    }

    @Test
    fun `a player who leaves keeps a copy and the team keeps its progress`() {
        progress.accept(leader, shared)
        progress.add(member, shared, "catch", 2, 3)
        progress.teamOf = { if (it == leader) team.copy(members = listOf(leader)) else null }

        progress.left(member, team.id)
        progress.add(member, shared, "catch", 1, 3)

        assertEquals(setOf(shared), progress.acceptedBy(member))
        assertEquals(mapOf("catch" to 3), progress.countsOf(member, shared))
        assertEquals(mapOf("catch" to 2), progress.countsOf(leader, shared))
    }

    @Test
    fun `a player who leaves does not get back a quest they completed`() {
        progress.accept(leader, shared)
        progress.teamOf = { null }
        progress.complete(member, shared)

        progress.left(member, team.id)

        assertTrue(progress.acceptedBy(member).isEmpty())
    }

    @Test
    fun `a player who joins brings their progress and the highest counts are kept`() {
        val other = id("other_hunt")
        progress.isShared = { it == shared || it == other }
        progress.teamOf = { null }
        progress.accept(alone, shared)
        progress.add(alone, shared, "catch", 1, 3)
        progress.add(alone, shared, "gather", 1, 1)
        progress.accept(alone, other)
        progress.accept(alone, solo)
        progress.accept(leader, shared)
        val joined = team.copy(members = listOf(leader, member, alone))
        progress.teamOf = { joined }
        progress.add(leader, shared, "catch", 2, 3)

        progress.joined(alone, team.id)

        assertEquals(setOf(solo, shared, other), progress.acceptedBy(alone))
        assertEquals(setOf(shared, other), progress.acceptedBy(leader))
        assertEquals(mapOf("catch" to 2, "gather" to 1), progress.countsOf(leader, shared))
    }

    @Test
    fun `a player who joins does not see again a quest they completed`() {
        progress.teamOf = { null }
        progress.complete(alone, shared)
        progress.teamOf = { team }
        progress.accept(leader, shared)

        assertTrue(progress.acceptedBy(alone).isEmpty())
        assertEquals(setOf(shared), progress.completedBy(alone))
    }

    private fun id(path: String) = ResourceLocation.fromNamespaceAndPath("my_pack", path)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
