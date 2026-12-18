package immersivequests.fabric

import immersivequests.model.QuestLibrary
import immersivequests.model.TeamInfo
import immersivequests.network.AbandonQuestPayload
import immersivequests.network.CreateTeamPayload
import immersivequests.network.LeaveTeamPayload
import immersivequests.network.QuestLibraryPayload
import immersivequests.network.QuestProgressPayload
import immersivequests.network.TeamPayload
import immersivequests.network.TeamRefusalPayload
import immersivequests.screen.QuestInterfaceScreen
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation

object ImmersiveQuestsFabricClient : ClientModInitializer {
    private val NO_QUESTS = QuestLibrary(emptyList(), emptyList(), emptyList())

    /** The quests sent by the server the player is on. */
    private var library = NO_QUESTS

    /** The quests the player has completed on that server. */
    private var completed = emptySet<ResourceLocation>()

    /** The player's counts in tasks and steps, by quest then by name. */
    private var counts = emptyMap<ResourceLocation, Map<String, Int>>()

    private fun updateScreen(client: Minecraft) = (client.screen as? QuestInterfaceScreen)?.update(library, completed, counts)

    private fun abandon(quest: ResourceLocation) = ClientPlayNetworking.send(AbandonQuestPayload(quest))

    /** The player's team on that server, or null if they have none. For the team page, rebuilt each time it changes. */
    var team: TeamInfo? = null
        private set

    /** Why the server refused the last team request, until the next request. For the team page, rebuilt when it comes. */
    var teamRefusal: Component? = null
        private set

    /** Asks the server, which sends the new [team] or a [teamRefusal]. The server checks the name, so the page does not have to. */
    fun createTeam(name: String) {
        teamRefusal = null
        ClientPlayNetworking.send(CreateTeamPayload(name))
    }

    /** Asks the server, which sends the new [team]. Leaves at once: the page asks for a confirmation first, at least for the last member. */
    fun leaveTeam() {
        teamRefusal = null
        ClientPlayNetworking.send(LeaveTeamPayload)
    }

    private fun rebuildScreen(client: Minecraft) = (client.screen as? QuestInterfaceScreen)?.rebuild()

    override fun onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(QuestInterfaceScreen.OPEN_KEY)

        ClientPlayNetworking.registerGlobalReceiver(QuestLibraryPayload.TYPE) { payload, context ->
            library = payload.library
            updateScreen(context.client())
        }
        ClientPlayNetworking.registerGlobalReceiver(QuestProgressPayload.TYPE) { payload, context ->
            completed = payload.completed
            counts = payload.counts
            updateScreen(context.client())
        }
        ClientPlayNetworking.registerGlobalReceiver(TeamPayload.TYPE) { payload, context ->
            team = payload.team
            rebuildScreen(context.client())
        }
        ClientPlayNetworking.registerGlobalReceiver(TeamRefusalPayload.TYPE) { payload, context ->
            teamRefusal = payload.message
            rebuildScreen(context.client())
        }
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ ->
            library = NO_QUESTS
            completed = emptySet()
            counts = emptyMap()
            team = null
            teamRefusal = null
        }

        ClientTickEvents.END_CLIENT_TICK.register { client ->
            while (QuestInterfaceScreen.OPEN_KEY.consumeClick()) {
                if (client.screen == null) client.setScreen(QuestInterfaceScreen(library, completed, counts, ::abandon))
            }
        }
    }
}
