package immersivequests.goal

import immersivequests.TestMinecraft
import immersivequests.model.Objective
import immersivequests.model.Quest
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.TextColor
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class AnnouncementsTest {
    private val quest = Quest(
        ResourceLocation.fromNamespaceAndPath("my_pack", "help_elder"), Component.literal("Help the Elder"), Component.literal("Story"), null, 0,
        tasks = listOf(Objective("find_apricorns", Component.literal("Find 3 Apricorns"), count = 3)),
        steps = listOf(Objective("talk", Component.literal("Talk to the Elder"))),
    )

    @Test
    fun `count is shown in white until done, then the text in green`() {
        val counting = Announcements.counted(quest, "find_apricorns", 1)!!
        assertEquals("Find 3 Apricorns (1/3)", counting.string)
        assertEquals(TextColor.fromRgb(0xFFFFFF), counting.style.color)

        val done = Announcements.counted(quest, "find_apricorns", 3)!!
        assertEquals("Find 3 Apricorns", done.string)
        assertEquals(TextColor.fromRgb(0x55F450), done.style.color)
    }

    @Test
    fun `no counter when the target is 1`() {
        assertEquals("Talk to the Elder", Announcements.counted(quest, "talk", 1)?.string)
    }

    @Test
    fun `unknown name announces nothing`() {
        assertNull(Announcements.counted(quest, "gone", 1))
    }

    @Test
    fun `completed quest is announced`() {
        assertEquals("Quest completed: Help the Elder", Announcements.completed(quest).string)
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun startMinecraft() = TestMinecraft.start()
    }
}
