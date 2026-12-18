package immersivequests.network

import io.netty.buffer.Unpooled
import net.minecraft.core.RegistryAccess
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AbandonQuestPayloadTest {
    @Test
    fun `server receives the same quest`() {
        val sent = AbandonQuestPayload(ResourceLocation.parse("my_pack:lake/side"))

        val buffer = RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY)
        AbandonQuestPayload.CODEC.encode(buffer, sent)

        assertEquals(sent, AbandonQuestPayload.CODEC.decode(buffer))
    }
}
