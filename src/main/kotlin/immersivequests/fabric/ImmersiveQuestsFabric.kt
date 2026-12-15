package immersivequests.fabric

import immersivequests.ImmersiveQuests
import immersivequests.command.QuestCommands
import immersivequests.loader.QuestManager
import immersivequests.network.QuestLibraryPayload
import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.fabricmc.fabric.api.resource.ResourceManagerHelper
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.resources.ResourceManager

object ImmersiveQuestsFabric : ModInitializer {
    override fun onInitialize() {
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(QuestReloadListener)
        CommandRegistrationCallback.EVENT.register { dispatcher, _, _ -> QuestCommands.register(dispatcher) }

        PayloadTypeRegistry.playS2C().register(QuestLibraryPayload.TYPE, QuestLibraryPayload.CODEC)
        ServerPlayConnectionEvents.JOIN.register { handler, _, _ -> sendQuests(handler.player) }
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register { server, _, _ -> server.playerList.players.forEach(::sendQuests) }

        ImmersiveQuests.LOGGER.info("Cobblemon Immersive Quests loaded")
    }

    private fun sendQuests(player: ServerPlayer) {
        // Players without the mod cannot receive quests
        if (ServerPlayNetworking.canSend(player, QuestLibraryPayload.TYPE)) {
            ServerPlayNetworking.send(player, QuestLibraryPayload(QuestManager.library))
        }
    }

    private object QuestReloadListener : SimpleSynchronousResourceReloadListener {
        override fun getFabricId() = ImmersiveQuests.id("quests")

        override fun onResourceManagerReload(resources: ResourceManager) = QuestManager.reload(resources)
    }
}
