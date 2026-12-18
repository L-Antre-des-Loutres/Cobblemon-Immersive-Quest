package immersivequests.network

import immersivequests.TestMinecraft
import immersivequests.model.Chapter
import immersivequests.model.CompleteAt
import immersivequests.model.Goal
import immersivequests.model.LoadProblem
import immersivequests.model.Objective
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import io.netty.buffer.Unpooled
import net.minecraft.ChatFormatting
import net.minecraft.core.RegistryAccess
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class QuestLibraryPayloadTest {
    @Test
    fun `players receive the same chapters and quests`() {
        val chapter = Chapter(id("my_pack:chapter_1"), Component.translatable("my_pack.chapter_1"), 2)
        val quest = Quest(
            id("my_pack:first_steps"),
            Component.literal("First steps").withStyle(ChatFormatting.GOLD),
            Component.literal("Talk to the professor."),
            chapter.id,
            -1,
            locked = true,
        )
        val sideQuest = Quest(id("my_pack:side"), Component.literal("Side"), Component.literal("Text"), chapter = null, order = 0, canAbandon = false, shared = true)
        val sent = QuestLibrary(listOf(chapter), listOf(quest, sideQuest), emptyList())

        val received = sendAndReceive(sent)

        assertEquals(sent.chapters, received.chapters)
        assertEquals(sent.quests, received.quests)
    }

    @Test
    fun `players receive tasks and steps without their goals`() {
        val catch = Objective("catch_water", Component.literal("Catch 2 Water-type Pokémon"), Goal(Goal.Kind.CATCH, "type=water"), 2)
        val talk = Objective("talk", Component.literal("Talk").withStyle(ChatFormatting.AQUA))
        val quest = Quest(
            id("my_pack:help"), Component.literal("Help"), Component.literal("Text"), chapter = null, order = 0,
            tasks = listOf(catch), steps = listOf(talk), completeAt = CompleteAt.NPC,
        )

        val received = sendAndReceive(QuestLibrary(emptyList(), listOf(quest), emptyList())).quests.single()

        assertEquals(quest.copy(tasks = listOf(catch.copy(goal = null))), received)
    }

    @Test
    fun `players do not receive loading problems`() {
        val problem = LoadProblem(id("my_pack:bad"), Component.literal("broken"))

        val received = sendAndReceive(QuestLibrary(emptyList(), emptyList(), listOf(problem)))

        assertTrue(received.problems.isEmpty())
    }

    private fun sendAndReceive(library: QuestLibrary): QuestLibrary {
        val buffer = RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY)
        QuestLibraryPayload.CODEC.encode(buffer, QuestLibraryPayload(library))
        return QuestLibraryPayload.CODEC.decode(buffer).library
    }

    private fun id(id: String) = ResourceLocation.parse(id)

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
