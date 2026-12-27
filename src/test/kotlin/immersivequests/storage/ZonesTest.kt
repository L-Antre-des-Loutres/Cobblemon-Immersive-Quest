package immersivequests.storage

import immersivequests.TestMinecraft
import immersivequests.model.ClaimSetting
import net.minecraft.core.RegistryAccess
import net.minecraft.nbt.CompoundTag
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class ZonesTest {
    private val zones = Zones()

    private fun reloaded() = Zones.load(zones.save(CompoundTag(), RegistryAccess.EMPTY))

    @Test
    fun `every world has a default zone, which cannot be deleted`() {
        assertEquals(listOf("Server"), zones.all.map { it.name })
        assertFalse(zones.delete(Zones.DEFAULT))
        assertEquals(listOf("Server"), Zones.load(CompoundTag()).all.map { it.name })

        zones.rename(Zones.DEFAULT, "Spawn")
        assertEquals(listOf("Spawn"), reloaded().all.map { it.name })
    }

    @Test
    fun `a new zone allows everything but containers and animals`() {
        val forbidden = ClaimSetting.entries - zones.create("Arena").allowed
        assertEquals(listOf(ClaimSetting.CONTAINERS, ClaimSetting.ANIMALS), forbidden)
    }

    @Test
    fun `zones are the same after saving and loading`() {
        val arena = zones.create("Arena")
        ClaimSetting.entries.forEach { zones.setAllowed(arena.id, it, false) }
        assertFalse(zones.setAllowed(arena.id, ClaimSetting.DOORS, false))
        assertTrue(zones.setAllowed(Zones.DEFAULT, ClaimSetting.ANIMALS, true))

        val loaded = reloaded()
        assertEquals(zones.all.toList(), loaded.all.toList())
        assertTrue(loaded.named("arena")!!.allowed.isEmpty())
        assertTrue(loaded.delete(arena.id))
        assertNull(loaded.named("Arena"))
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
