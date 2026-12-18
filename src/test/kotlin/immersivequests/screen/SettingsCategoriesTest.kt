package immersivequests.screen

import immersivequests.TestMinecraft
import net.minecraft.network.chat.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class SettingsCategoriesTest {
    private class Category(name: String) : SettingsCategory {
        override val title: Component = Component.literal(name)
    }

    @Test
    fun `categories appear in their tab in order`() {
        val registry = SettingsRegistry()
        val sound = Category("Sound")
        val display = Category("Display")

        registry.register(SettingsTab.CLIENT, sound)
        registry.register(SettingsTab.CLIENT, display)

        assertEquals(listOf(sound, display), registry.categories(SettingsTab.CLIENT))
        assertTrue(registry.categories(SettingsTab.SERVER).isEmpty())
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun start() = TestMinecraft.start()
    }
}
