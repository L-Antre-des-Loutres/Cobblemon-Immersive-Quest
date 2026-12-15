package immersivequests.fabric

import immersivequests.model.QuestLibrary
import immersivequests.network.QuestLibraryPayload
import immersivequests.screen.QuestInterfaceScreen
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking

object ImmersiveQuestsFabricClient : ClientModInitializer {
    private val NO_QUESTS = QuestLibrary(emptyList(), emptyList(), emptyList())

    /** The quests sent by the server the player is on. */
    private var library = NO_QUESTS

    override fun onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(QuestInterfaceScreen.OPEN_KEY)

        ClientPlayNetworking.registerGlobalReceiver(QuestLibraryPayload.TYPE) { payload, _ -> library = payload.library }
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ -> library = NO_QUESTS }

        ClientTickEvents.END_CLIENT_TICK.register { client ->
            while (QuestInterfaceScreen.OPEN_KEY.consumeClick()) {
                if (client.screen == null) client.setScreen(QuestInterfaceScreen(library))
            }
        }
    }
}
