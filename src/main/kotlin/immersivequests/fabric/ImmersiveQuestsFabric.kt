package immersivequests.fabric

import immersivequests.ImmersiveQuests
import immersivequests.command.QuestCommands
import immersivequests.loader.QuestManager
import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.fabricmc.fabric.api.resource.ResourceManagerHelper
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.resources.ResourceManager

object ImmersiveQuestsFabric : ModInitializer {
    override fun onInitialize() {
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(QuestReloadListener)
        CommandRegistrationCallback.EVENT.register { dispatcher, _, _ -> QuestCommands.register(dispatcher) }

        ImmersiveQuests.LOGGER.info("Cobblemon Immersive Quests loaded")
    }

    private object QuestReloadListener : SimpleSynchronousResourceReloadListener {
        override fun getFabricId() = ImmersiveQuests.id("quests")

        override fun onResourceManagerReload(resources: ResourceManager) = QuestManager.reload(resources)
    }
}
