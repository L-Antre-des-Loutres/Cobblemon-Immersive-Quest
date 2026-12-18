package immersivequests.screen

import immersivequests.ImmersiveQuests
import net.minecraft.network.chat.Component

/** The player's own team. Empty for now. */
object MyTeamSection : TeamSection {
    override val title: Component = ImmersiveQuests.message("interface.team_my_team")
}
