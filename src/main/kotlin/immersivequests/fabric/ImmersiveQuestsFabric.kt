package immersivequests.fabric

import immersivequests.ImmersiveQuests
import net.fabricmc.api.ModInitializer

object ImmersiveQuestsFabric : ModInitializer {
    override fun onInitialize() {
        ImmersiveQuests.LOGGER.info("Cobblemon Immersive Quests loaded")
    }
}
