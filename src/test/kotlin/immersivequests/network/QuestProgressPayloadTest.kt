package immersivequests.network

import io.netty.buffer.Unpooled
import net.minecraft.core.RegistryAccess
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class QuestProgressPayloadTest {
    @Test
    fun `player receives the same completed quests and counts`() {
        val counts = mapOf(id("my_pack:help") to mapOf("talk" to 1, "find_apricorns" to 2), id("my_pack:other") to mapOf("x" to 5))
        val sent = QuestProgressPayload(setOf(id("my_pack:first"), id("other_pack:lake/second")), counts)

        val buffer = RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY)
        QuestProgressPayload.CODEC.encode(buffer, sent)

        assertEquals(sent, QuestProgressPayload.CODEC.decode(buffer))
    }

    private fun id(id: String) = ResourceLocation.parse(id)
}
