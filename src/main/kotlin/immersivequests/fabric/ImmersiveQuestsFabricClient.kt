package immersivequests.fabric

import immersivequests.screen.PlaceholderQuests
import immersivequests.screen.QuestInterfaceScreen
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper

object ImmersiveQuestsFabricClient : ClientModInitializer {
    override fun onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(QuestInterfaceScreen.OPEN_KEY)

        ClientTickEvents.END_CLIENT_TICK.register { client ->
            while (QuestInterfaceScreen.OPEN_KEY.consumeClick()) {
                if (client.screen == null) client.setScreen(QuestInterfaceScreen(PlaceholderQuests.library))
            }
        }
    }
}
