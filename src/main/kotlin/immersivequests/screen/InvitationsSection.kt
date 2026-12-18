package immersivequests.screen

import immersivequests.ImmersiveQuests
import net.minecraft.network.chat.Component

/** The invitations to join a team. Empty for now. */
object InvitationsSection : TeamSection {
    override val title: Component = ImmersiveQuests.message("interface.team_invitations")
}
