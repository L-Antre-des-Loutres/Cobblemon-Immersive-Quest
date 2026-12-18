package immersivequests.fabric

import immersivequests.model.QuestLibrary
import immersivequests.network.AbandonQuestPayload
import immersivequests.network.QuestLibraryPayload
import immersivequests.network.QuestProgressPayload
import immersivequests.screen.QuestInterfaceScreen
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.Minecraft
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
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ ->
            library = NO_QUESTS
            completed = emptySet()
            counts = emptyMap()
        }

        ClientTickEvents.END_CLIENT_TICK.register { client ->
            while (QuestInterfaceScreen.OPEN_KEY.consumeClick()) {
                if (client.screen == null) client.setScreen(QuestInterfaceScreen(library, completed, counts, ::abandon))
            }
        }
    }
}
