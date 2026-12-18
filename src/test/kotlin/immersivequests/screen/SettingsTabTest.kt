package immersivequests.screen

import immersivequests.TestMinecraft
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class SettingsTabTest {
    @Test
    fun `the client image has no server tab for players`() {
        assertEquals("settings_menu_client_not_admin.png", SettingsTab.CLIENT.image(false).path.substringAfterLast('/'))
        assertEquals("settings_menu_client_admin.png", SettingsTab.CLIENT.image(true).path.substringAfterLast('/'))
        assertEquals("settings_menu_server.png", SettingsTab.SERVER.image(true).path.substringAfterLast('/'))
    }

    @Test
    fun `players only get the client tab`() {
        assertEquals(listOf(SettingsTab.CLIENT), SettingsTab.shown(false))
    }

    @Test
    fun `admins get both tabs`() {
        assertEquals(listOf(SettingsTab.CLIENT, SettingsTab.SERVER), SettingsTab.shown(true))
    }

    @Test
    fun `a player who is no longer admin goes back to Client`() {
        assertEquals(SettingsTab.CLIENT, SettingsTab.kept(SettingsTab.SERVER, false))
        assertEquals(SettingsTab.SERVER, SettingsTab.kept(SettingsTab.SERVER, true))
        assertEquals(SettingsTab.CLIENT, SettingsTab.kept(SettingsTab.CLIENT, false))
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun start() = TestMinecraft.start()
    }
}
