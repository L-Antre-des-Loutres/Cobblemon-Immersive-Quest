package immersivequests.screen

import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import net.minecraft.util.StringDecomposer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QuestRowTest {
    @Test
    fun `one color replaces every color of the creator`() {
        val title = Component.literal("Find ").withStyle(ChatFormatting.RED)
            .append(Component.literal("the ").withStyle(ChatFormatting.GOLD))
            .append(Component.translatable("%s", Component.literal("stone").withStyle(ChatFormatting.AQUA)))
            .append("§9 now")

        val recolored = title.recolored(QuestInterfaceScreen.COMPLETED_TEXT)

        assertEquals("Find the stone now", recolored.string)
        assertEquals(setOf<Int?>(0x55F450), styles(recolored).map { it.color?.value }.toSet())
    }

    @Test
    fun `other styles are kept`() {
        val title = Component.literal("Thunder").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD, ChatFormatting.ITALIC)

        assertTrue(styles(title.recolored(QuestInterfaceScreen.LOCKED_TEXT)).all { it.isBold && it.isItalic })
    }

    @Test
    fun `locked rows show a lock`() {
        assertEquals(Icons.LOCKED, rowIcon(locked = true, checkmark = false))
    }

    @Test
    fun `completed quests show a checkmark`() {
        assertEquals(Icons.CHECKMARK, rowIcon(locked = false, checkmark = true))
    }

    @Test
    fun `other rows show no icon`() {
        assertEquals(null, rowIcon(locked = false, checkmark = false))
    }

    // As Minecraft reads them when drawing the text
    private fun styles(text: Component) = buildList<Style> {
        StringDecomposer.iterateFormatted(text, Style.EMPTY) { _, style, _ -> add(style) }
    }
}
