package immersivequests.storage

import immersivequests.TestMinecraft
import net.minecraft.core.RegistryAccess
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class QuestProgressTest {
    private val progress = QuestProgress()
    private val player = UUID.randomUUID()
    private val otherPlayer = UUID.randomUUID()

    @Test
    fun `new player has completed nothing`() {
        assertTrue(progress.completedBy(player).isEmpty())
    }

    @Test
    fun `completing a quest only counts for that player`() {
        assertTrue(progress.complete(player, id("first")))

        assertEquals(setOf(id("first")), progress.completedBy(player))
        assertTrue(progress.completedBy(otherPlayer).isEmpty())
    }

    @Test
    fun `a quest is completed only once`() {
        progress.complete(player, id("first"))
        progress.isDirty = false

        assertFalse(progress.complete(player, id("first")))
        assertFalse(progress.isDirty)
    }

    @Test
    fun `a quest is accepted only once and only by that player`() {
        assertTrue(progress.accept(player, id("first")))
        assertTrue(progress.isDirty)

        assertFalse(progress.accept(player, id("first")))
        assertEquals(setOf(id("first")), progress.acceptedBy(player))
        assertTrue(progress.acceptedBy(otherPlayer).isEmpty())
    }

    @Test
    fun `completed quest is no longer accepted`() {
        progress.accept(player, id("first"))
        progress.accept(player, id("second"))

        assertTrue(progress.complete(player, id("first")))

        assertEquals(setOf(id("second")), progress.acceptedBy(player))
        assertFalse(progress.accept(player, id("first")))
    }

    @Test
    fun `abandoning only clears an accepted quest of that player`() {
        progress.accept(player, id("first"))
        progress.accept(otherPlayer, id("first"))
        progress.complete(player, id("done"))

        assertTrue(progress.abandon(player, id("first")))
        assertFalse(progress.abandon(player, id("first")))
        assertFalse(progress.abandon(player, id("done")))

        assertTrue(progress.acceptedBy(player).isEmpty())
        assertEquals(setOf(id("done")), progress.completedBy(player))
        assertEquals(setOf(id("first")), progress.acceptedBy(otherPlayer))
        // It can be accepted again
        assertTrue(progress.accept(player, id("first")))
    }

    @Test
    fun `count stops at its target`() {
        assertTrue(progress.add(player, id("side"), "apricorns", 2, 3))
        assertTrue(progress.add(player, id("side"), "apricorns", 5, 3))
        assertFalse(progress.add(player, id("side"), "apricorns", 1, 3))

        assertEquals(mapOf("apricorns" to 3), progress.countsOf(player, id("side")))
        assertTrue(progress.countsOf(otherPlayer, id("side")).isEmpty())
    }

    @Test
    fun `abandoning clears counts`() {
        progress.accept(player, id("side"))
        progress.add(player, id("side"), "apricorns", 1, 3)

        progress.abandon(player, id("side"))
        progress.accept(player, id("side"))

        assertTrue(progress.countsOf(player, id("side")).isEmpty())
    }

    @Test
    fun `completing and resetting clear counts`() {
        progress.add(player, id("first"), "talk", 1, 1)
        progress.add(player, id("second"), "talk", 1, 1)
        progress.add(player, id("third"), "talk", 1, 1)

        progress.complete(player, id("first"))
        assertTrue(progress.reset(player, id("second")))

        assertEquals(setOf(id("third")), progress.countsBy(player).keys)
        progress.reset(player)
        assertTrue(progress.countsBy(player).isEmpty())
    }

    @Test
    fun `old saves without counts still load`() {
        val saved = CompoundTag()
        val players = CompoundTag()
        players.put(player.toString(), CompoundTag().apply {
            put("completed", ListTag().apply { add(StringTag.valueOf(id("first").toString())) })
        })
        saved.put("players", players)

        val loaded = QuestProgress.load(saved)

        assertEquals(setOf(id("first")), loaded.completedBy(player))
        assertTrue(loaded.countsBy(player).isEmpty())
    }

    @Test
    fun `counts are the same after saving and loading`() {
        progress.add(player, id("side"), "apricorns", 2, 3)
        progress.add(player, id("lake/side"), "talk", 1, 1)

        val loaded = QuestProgress.load(progress.save(CompoundTag(), RegistryAccess.EMPTY))

        assertEquals(mapOf(id("side") to mapOf("apricorns" to 2), id("lake/side") to mapOf("talk" to 1)), loaded.countsBy(player))
    }

    @Test
    fun `counting and completing are announced once`() {
        val counted = mutableListOf<String>()
        val completed = mutableListOf<ResourceLocation>()
        progress.onCounted = { _, quest, name, count -> counted += "${quest.path}/$name=$count" }
        progress.onCompleted = { _, quest -> completed += quest }

        progress.add(player, id("side"), "apricorns", 3, 3)
        progress.add(player, id("side"), "apricorns", 1, 3)
        progress.complete(player, id("first"))
        progress.complete(player, listOf(id("first"), id("second")))

        assertEquals(listOf("side/apricorns=3"), counted)
        assertEquals(listOf(id("first"), id("second")), completed)
    }

    @Test
    fun `reset also clears accepted quests`() {
        progress.accept(player, id("first"))
        progress.accept(player, id("second"))

        assertTrue(progress.reset(player, id("first")))
        assertEquals(setOf(id("second")), progress.acceptedBy(player))
        assertTrue(progress.reset(player))
        assertTrue(progress.acceptedBy(player).isEmpty())
    }

    @Test
    fun `progress saved before quests could be accepted still loads`() {
        progress.complete(player, id("first"))
        val saved = progress.save(CompoundTag(), RegistryAccess.EMPTY)
        saved.getCompound("players").getCompound(player.toString()).remove("accepted")

        val loaded = QuestProgress.load(saved)

        assertEquals(setOf(id("first")), loaded.completedBy(player))
        assertTrue(loaded.acceptedBy(player).isEmpty())
    }

    @Test
    fun `reset only clears that player`() {
        progress.complete(player, id("first"))
        progress.complete(otherPlayer, id("first"))

        assertTrue(progress.reset(player))

        assertTrue(progress.completedBy(player).isEmpty())
        assertEquals(setOf(id("first")), progress.completedBy(otherPlayer))
        assertFalse(progress.reset(player))
    }

    @Test
    fun `resetting several quests keeps the others`() {
        progress.complete(player, listOf(id("first"), id("second"), id("third")))

        assertTrue(progress.reset(player, setOf(id("first"), id("second"), id("never_completed"))))
        assertFalse(progress.reset(player, setOf(id("first"), id("second"))))
        assertEquals(setOf(id("third")), progress.completedBy(player))
    }

    @Test
    fun `resetting one quest keeps the others`() {
        progress.complete(player, listOf(id("first"), id("second")))

        assertTrue(progress.reset(player, id("first")))
        assertFalse(progress.reset(player, id("first")))
        assertEquals(setOf(id("second")), progress.completedBy(player))

        assertTrue(progress.reset(player, id("second")))
        assertFalse(progress.reset(player))
    }

    @Test
    fun `completing several quests is one change`() {
        var changes = 0
        progress.onChange = { changes++ }
        progress.complete(player, id("first"))

        assertTrue(progress.complete(player, listOf(id("first"), id("second"))))
        assertFalse(progress.complete(player, listOf(id("first"), id("second"))))
        assertEquals(2, changes)
    }

    @Test
    fun `changes are marked for saving`() {
        progress.complete(player, id("first"))
        assertTrue(progress.isDirty)

        progress.isDirty = false
        progress.reset(player)
        assertTrue(progress.isDirty)
    }

    @Test
    fun `announces changes only`() {
        val changed = mutableListOf<UUID>()
        progress.onChange = { changed += it }

        progress.complete(player, id("first"))
        progress.complete(player, id("first"))
        assertEquals(listOf(player), changed)

        progress.reset(player)
        progress.reset(player)
        assertEquals(listOf(player, player), changed)
    }

    @Test
    fun `progress is the same after saving and loading`() {
        progress.complete(player, id("second"))
        progress.complete(player, id("first"))
        progress.complete(otherPlayer, id("lake/third"))
        progress.accept(player, id("side_b"))
        progress.accept(player, id("side_a"))

        val loaded = QuestProgress.load(progress.save(CompoundTag(), RegistryAccess.EMPTY))

        assertEquals(listOf(id("second"), id("first")), loaded.completedBy(player).toList())
        assertEquals(setOf(id("lake/third")), loaded.completedBy(otherPlayer))
        assertEquals(listOf(id("side_b"), id("side_a")), loaded.acceptedBy(player).toList())
    }

    @Test
    fun `damaged entries do not erase the rest`() {
        progress.complete(player, id("first"))
        progress.complete(otherPlayer, id("second"))
        val saved = progress.save(CompoundTag(), RegistryAccess.EMPTY)
        val players = saved.getCompound("players")
        players.getCompound(player.toString()).getList("completed", Tag.TAG_STRING.toInt()).add(0, StringTag.valueOf("Not an ID"))
        players.put("not a player", CompoundTag())

        val loaded = QuestProgress.load(saved)

        assertEquals(setOf(id("first")), loaded.completedBy(player))
        assertEquals(setOf(id("second")), loaded.completedBy(otherPlayer))
    }

    private fun id(path: String) = ResourceLocation.fromNamespaceAndPath("my_pack", path)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
