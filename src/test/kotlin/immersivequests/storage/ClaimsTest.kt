package immersivequests.storage

import immersivequests.TestMinecraft
import immersivequests.model.Claim
import net.minecraft.core.RegistryAccess
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class ClaimsTest {
    private val claims = Claims()
    private val red = UUID.randomUUID()
    private val blue = UUID.randomUUID()
    private val home = Claim(ResourceLocation.withDefaultNamespace("overworld"), 3, -5)
    private val outpost = Claim(ResourceLocation.withDefaultNamespace("the_nether"), 3, -5)

    @Test
    fun `a chunk belongs to one team at most`() {
        assertTrue(claims.claim(home, red))
        assertFalse(claims.claim(home, blue))

        assertEquals(red, claims.owner(home))
        assertNull(claims.owner(outpost))
        assertTrue(claims.isDirty)
    }

    @Test
    fun `the same position in another dimension is another chunk`() {
        claims.claim(home, red)
        claims.claim(outpost, blue)

        assertEquals(listOf(home), claims.of(red))
        assertEquals(listOf(outpost), claims.of(blue))
    }

    @Test
    fun `closed dimensions are the same after saving and loading`() {
        assertTrue(claims.setClosed(outpost.dimension, true))
        assertFalse(claims.setClosed(outpost.dimension, true))
        assertFalse(claims.setClosed(home.dimension, false))

        val loaded = Claims.load(claims.save(CompoundTag(), RegistryAccess.EMPTY))
        assertEquals(setOf(outpost.dimension), loaded.closedDimensions)
        assertTrue(loaded.setClosed(outpost.dimension, false))
        // Saved before dimensions could be closed
        assertTrue(Claims.load(CompoundTag()).closedDimensions.isEmpty())
    }

    @Test
    fun `freeing a chunk tells its team`() {
        val told = mutableListOf<UUID>()
        claims.onChange { told += it }
        claims.claim(home, red)

        assertEquals(red, claims.unclaim(home))
        assertNull(claims.unclaim(home))
        assertEquals(listOf(red, red), told)
    }

    @Test
    fun `a deleted team frees all its chunks`() {
        claims.claim(home, red)
        claims.claim(outpost, red)

        claims.forgetTeam(red)

        assertTrue(claims.of(red).isEmpty())
        assertNull(claims.owner(home))
    }

    @Test
    fun `claims are the same after saving and loading, damaged ones skipped`() {
        claims.claim(outpost, red)
        claims.claim(home, blue)
        val saved = claims.save(CompoundTag(), RegistryAccess.EMPTY)
        saved.getList("claims", 10).add(CompoundTag().apply { putString("team", "not a team") })

        val loaded = Claims.load(saved)

        assertEquals(listOf(outpost), loaded.of(red))
        assertEquals(blue, loaded.owner(home))
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
