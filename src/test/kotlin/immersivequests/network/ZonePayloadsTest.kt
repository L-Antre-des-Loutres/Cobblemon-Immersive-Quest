package immersivequests.network

import immersivequests.TestMinecraft
import immersivequests.fabric.ZoneNetworking
import immersivequests.model.Claim
import immersivequests.model.ClaimSetting
import immersivequests.model.ZoneInfo
import io.netty.buffer.Unpooled
import net.minecraft.core.RegistryAccess
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.util.UUID

class ZonePayloadsTest {
    private val overworld = ResourceLocation.withDefaultNamespace("overworld")

    @Test
    fun `operators receive the same zones`() {
        val sent = ZonesPayload(listOf(ZoneInfo(UUID.randomUUID(), "Spawn", 25, setOf(ClaimSetting.DOORS)), ZoneInfo(UUID.randomUUID(), "Arène", 0, emptySet())))

        assertEquals(sent, sentThrough(ZonesPayload.CODEC, sent))
    }

    @Test
    fun `server receives the same requests`() {
        ZoneRequestPayload.Action.entries.forEach { action ->
            listOf(null, UUID.randomUUID()).forEach { zone ->
                val sent = ZoneRequestPayload(action, zone, "Spawn")
                assertEquals(sent, sentThrough(ZoneRequestPayload.CODEC, sent))
            }
        }
    }

    @Test
    fun `a square of chunks is read, unless it is wrong or too wide`() {
        assertEquals(listOf(Claim(overworld, 3, -5)), ZoneNetworking.parseSquare("minecraft:overworld 3 -5 0"))
        assertEquals(25, ZoneNetworking.parseSquare("minecraft:overworld 3 -5 2")?.distinct()?.size)
        listOf("", "minecraft:overworld 3 -5", "minecraft:overworld 3 -5 17", "minecraft:overworld 3 -5 -1", "minecraft:overworld a 0 0", "Not:valid 3 -5 0")
            .forEach { assertNull(ZoneNetworking.parseSquare(it), it) }
    }

    private fun <T : Any> sentThrough(codec: StreamCodec<RegistryFriendlyByteBuf, T>, payload: T): T {
        val buffer = RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY)
        codec.encode(buffer, payload)
        return codec.decode(buffer)
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun start() = TestMinecraft.start()
    }
}
