package immersivequests.screen

import immersivequests.ImmersiveQuests
import net.minecraft.resources.ResourceLocation

/** The tabs of the settings page: the player's own options, and the server's. */
enum class SettingsTab {
    CLIENT,
    SERVER;

    val title = ImmersiveQuests.message("interface.tab_${name.lowercase()}")

    /** The image of the page with this tab selected. Players who are not [admin] get the Client image without the Server tab. */
    fun image(admin: Boolean): ResourceLocation {
        val name = when {
            this == SERVER -> "settings_menu_server"
            admin -> "settings_menu_client_admin"
            else -> "settings_menu_client_not_admin"
        }
        return ImmersiveQuests.id("textures/gui/$FOLDER/$name.png")
    }

    companion object {
        internal const val FOLDER = "tablet_settings_menu"

        /** The tabs a player can see, in order. Server is for admins only. */
        fun shown(admin: Boolean) = if (admin) listOf(CLIENT, SERVER) else listOf(CLIENT)

        /** [tab] if the player can still see it, or Client, for a player who stopped being an admin. */
        fun kept(tab: SettingsTab, admin: Boolean) = if (tab in shown(admin)) tab else CLIENT
    }
}
