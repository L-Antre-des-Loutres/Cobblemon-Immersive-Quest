package immersivequests.storage

import immersivequests.TestMinecraft
import immersivequests.model.Base
import immersivequests.model.ClaimSetting
import immersivequests.model.Emblem
import net.minecraft.core.RegistryAccess
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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
        loaded.onChange { told += it }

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
        teams.invite(first.id, third)

        val loaded = Teams.load(teams.save(CompoundTag(), RegistryAccess.EMPTY))

        assertEquals(listOf(first.copy(invited = listOf(third)), other), loaded.all.toList())
    }

    @Test
    fun `emblems are the same after saving and loading`() {
        val red = teams.create("Red Rockets", leader)
        val emblem = Emblem(List(Emblem.PIXELS) { (0xFF shl 24) or it })

        assertTrue(teams.setEmblem(red.id, emblem))
        assertFalse(teams.setEmblem(red.id, emblem))

        val loaded = Teams.load(teams.save(CompoundTag(), RegistryAccess.EMPTY))
        assertEquals(emblem, loaded.byId(red.id)?.emblem)
        assertTrue(loaded.setEmblem(red.id, null))
        assertNull(loaded.byId(red.id)?.emblem)
        assertFalse(loaded.setEmblem(UUID.randomUUID(), emblem))
    }

    @Test
    fun `colours are the same after saving and loading`() {
        val red = teams.create("Red Rockets", leader)

        assertTrue(teams.setColor(red.id, 0xFF8800))
        assertFalse(teams.setColor(red.id, 0xFF8800))

        val loaded = Teams.load(teams.save(CompoundTag(), RegistryAccess.EMPTY))
        assertEquals(0xFF8800, loaded.byId(red.id)?.color)
        assertTrue(loaded.setColor(red.id, null))
        assertNull(loaded.byId(red.id)?.color)
    }

    @Test
    fun `bases are the same after saving and loading`() {
        val red = teams.create("Red Rockets", leader)
        val base = Base(ResourceLocation.withDefaultNamespace("the_nether"), -8, 70, 12)

        assertTrue(teams.setBase(red.id, base))
        assertFalse(teams.setBase(red.id, base))

        val loaded = Teams.load(teams.save(CompoundTag(), RegistryAccess.EMPTY))
        assertEquals(base, loaded.byId(red.id)?.base)
        assertNull(Teams.load(saved(team())).all.single().base)
    }

    @Test
    fun `claim settings are the same after saving and loading`() {
        val red = teams.create("Red Rockets", leader)

        assertEquals(emptySet<ClaimSetting>(), red.allowed)
        assertTrue(teams.setAllowed(red.id, ClaimSetting.DOORS, true))
        assertTrue(teams.setAllowed(red.id, ClaimSetting.ANIMALS, true))
        assertFalse(teams.setAllowed(red.id, ClaimSetting.DOORS, true))
        assertTrue(teams.setAllowed(red.id, ClaimSetting.ANIMALS, false))
        assertFalse(teams.setAllowed(red.id, ClaimSetting.CONTAINERS, false))

        val saved = teams.save(CompoundTag(), RegistryAccess.EMPTY)
        assertEquals(setOf(ClaimSetting.DOORS), Teams.load(saved).byId(red.id)?.allowed)
        // A setting of a newer version of the mod
        saved.getList("teams", 10).getCompound(0).getList("allowed", 8).add(StringTag.valueOf("flying"))
        assertEquals(setOf(ClaimSetting.DOORS), Teams.load(saved).byId(red.id)?.allowed)
    }

    @Test
    fun `a damaged emblem is dropped, not the team`() {
        val saved = teams.apply { create("Red Rockets", leader) }.save(CompoundTag(), RegistryAccess.EMPTY)
        saved.getList("teams", 10).getCompound(0).putIntArray("emblem", intArrayOf(1, 2, 3))

        val loaded = Teams.load(saved)

        assertNull(loaded.of(leader)?.emblem)
        assertEquals("Red Rockets", loaded.of(leader)?.name)
    }

    @Test
    fun `the leader can kick any other member`() {
        val loaded = Teams.load(saved(team(leader = second, members = listOf(leader, second, third))))
        val id = loaded.of(leader)!!.id

        assertFalse(loaded.kick(id, second))
        assertFalse(loaded.kick(id, UUID.randomUUID()))
        assertTrue(loaded.kick(id, leader))

        assertNull(loaded.of(leader))
        assertEquals(listOf(second, third), loaded.byId(id)!!.members)
        assertEquals(second, loaded.byId(id)!!.leader)
    }

    @Test
    fun `the leader can give the role to another member`() {
        val loaded = Teams.load(saved(team(leader = leader, members = listOf(leader, second))))
        val id = loaded.of(leader)!!.id

        assertFalse(loaded.transfer(id, leader))
        assertFalse(loaded.transfer(id, third))
        assertTrue(loaded.transfer(id, second))

        assertEquals(second, loaded.byId(id)!!.leader)
        assertEquals(listOf(leader, second), loaded.byId(id)!!.members)
    }

    @Test
    fun `invited players see the new name`() {
        val red = teams.create("Red Rockets", leader).id
        teams.invite(red, third)
        val told = mutableListOf<Collection<UUID>>()
        teams.onChange { told += it }

        assertTrue(teams.rename(red, "Blue Rockets"))

        assertEquals("Blue Rockets", teams.byId(red)!!.name)
        assertEquals(listOf(listOf(leader, third)), told)
        assertFalse(teams.rename(UUID.randomUUID(), "Other"))
    }

    @Test
    fun `several teams can invite a player without a team, once each`() {
        val red = teams.create("Red Rockets", leader).id
        val blue = teams.create("Blue Lagoon", second).id

        assertTrue(teams.invite(red, third))
        assertFalse(teams.invite(red, third))
        assertTrue(teams.invite(blue, third))
        // Already in a team
        assertFalse(teams.invite(red, second))
        assertFalse(teams.invite(UUID.randomUUID(), third))

        assertEquals(listOf(red, blue), teams.invitationsOf(third).map { it.id })
        assertNull(teams.of(third))
    }

    @Test
    fun `joining drops the other invitations`() {
        val red = teams.create("Red Rockets", leader).id
        val blue = teams.create("Blue Lagoon", second).id
        teams.invite(red, third)
        teams.invite(blue, third)

        assertTrue(teams.join(blue, third))

        assertEquals(listOf(second, third), teams.of(third)!!.members)
        assertTrue(teams.invitationsOf(third).isEmpty())
        assertFalse(teams.join(red, third))
    }

    @Test
    fun `operators add players without an invitation, unless they have a team`() {
        val red = teams.create("Red Rockets", leader).id
        val blue = teams.create("Blue Lagoon", second).id
        teams.invite(blue, third)

        assertTrue(teams.add(red, third))
        assertFalse(teams.add(red, second))
        assertFalse(teams.add(UUID.randomUUID(), UUID.randomUUID()))

        assertEquals(listOf(leader, third), teams.byId(red)!!.members)
        assertTrue(teams.byId(blue)!!.invited.isEmpty())
    }

    @Test
    fun `tells who joins and leaves a team, before it is deleted`() {
        val events = mutableListOf<String>()
        teams.onJoin { player, _ -> events += "join ${name(player)}" }
        teams.onLeave { player, _ -> events += "leave ${name(player)}" }
        teams.onDelete { events += "delete" }
        teams.onChange { events += "change" }

        val red = teams.create("Red Rockets", leader)
        teams.add(red.id, second)
        teams.add(red.id, third)
        teams.kick(red.id, third)
        teams.leave(leader)
        teams.disband(red.id)

        assertEquals(
            listOf(
                "join leader", "change", "join second", "change", "join third", "change",
                "leave third", "change", "leave leader", "change", "leave second", "change", "delete",
            ),
            events,
        )
    }

    private fun name(player: UUID) = when (player) {
        leader -> "leader"
        second -> "second"
        else -> "third"
    }

    @Test
    fun `a disbanded team takes its invitations with it`() {
        val red = teams.create("Red Rockets", leader)
        teams.invite(red.id, third)
        val told = mutableListOf<Collection<UUID>>()
        teams.onChange { told += it }

        assertEquals(red.id, teams.disband(red.id)?.id)

        assertNull(teams.of(leader))
        assertTrue(teams.invitationsOf(third).isEmpty())
        assertEquals(listOf(listOf(leader, third)), told)
        assertNull(teams.disband(red.id))
    }

    @Test
    fun `only invited players can join`() {
        val red = teams.create("Red Rockets", leader).id

        assertFalse(teams.join(red, third))
        assertNull(teams.of(third))
    }

    @Test
    fun `creating a team drops the invitations`() {
        val red = teams.create("Red Rockets", leader).id
        teams.invite(red, third)

        teams.create("Green Day", third)

        assertTrue(teams.byId(red)!!.invited.isEmpty())
    }

    @Test
    fun `an invitation can be cancelled or declined once`() {
        val red = teams.create("Red Rockets", leader).id
        teams.invite(red, third)

        assertTrue(teams.uninvite(red, third))
        assertFalse(teams.uninvite(red, third))
        assertTrue(teams.invitationsOf(third).isEmpty())
    }

    @Test
    fun `invitations go with a deleted team`() {
        val red = teams.create("Red Rockets", leader).id
        teams.invite(red, third)

        teams.leave(leader)

        assertTrue(teams.invitationsOf(third).isEmpty())
    }

    @Test
    fun `invited players are told about their invitations`() {
        val red = teams.create("Red Rockets", leader).id
        val told = mutableListOf<Collection<UUID>>()
        teams.onChange { told += it }

        teams.invite(red, third)
        teams.uninvite(red, third)
        teams.invite(red, third)
        teams.join(red, third)

        assertEquals(listOf(listOf(leader, third), listOf(leader, third), listOf(leader, third), listOf(leader, third)), told)
    }

    @Test
    fun `players who have a team are no longer invited when loading`() {
        val loaded = Teams.load(saved(
            team(members = listOf(leader), invited = listOf(second, third)),
            team(members = listOf(second)),
        ))

        assertEquals(listOf(third), loaded.of(leader)!!.invited)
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
        invited: List<UUID> = emptyList(),
    ) = CompoundTag().apply {
        putString("id", id)
        putString("name", name)
        putString("leader", (leader ?: members.firstOrNull() ?: UUID.randomUUID()).toString())
        put("members", ListTag().apply {
            members.forEach { add(StringTag.valueOf(it.toString())) }
            if (extra != null) add(StringTag.valueOf(extra))
        })
        put("invited", ListTag().apply { invited.forEach { add(StringTag.valueOf(it.toString())) } })
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
