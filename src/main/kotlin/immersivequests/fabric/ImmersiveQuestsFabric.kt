package immersivequests.fabric

import immersivequests.ImmersiveQuests
import immersivequests.command.QuestCommands
import immersivequests.loader.QuestManager
import immersivequests.network.QuestLibraryPayload
import immersivequests.network.QuestProgressPayload
import immersivequests.script.QuestFunctions
import immersivequests.storage.QuestProgress
import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.fabricmc.fabric.api.resource.ResourceManagerHelper
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.resources.ResourceManager

object ImmersiveQuestsFabric : ModInitializer {
    override fun onInitialize() {
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(QuestReloadListener)
        CommandRegistrationCallback.EVENT.register { dispatcher, _, _ -> QuestCommands.register(dispatcher) }
        QuestFunctions.register()

        PayloadTypeRegistry.playS2C().register(QuestLibraryPayload.TYPE, QuestLibraryPayload.CODEC)
        PayloadTypeRegistry.playS2C().register(QuestProgressPayload.TYPE, QuestProgressPayload.CODEC)
        ServerPlayConnectionEvents.JOIN.register { handler, _, _ -> sendQuests(handler.player) }
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register { server, _, _ -> server.playerList.players.forEach(::sendQuests) }
        ServerLifecycleEvents.SERVER_STARTED.register { server ->
            QuestProgress.of(server).onChange = { id -> server.playerList.getPlayer(id)?.let(::sendQuests) }
        }

        ImmersiveQuests.LOGGER.info("Cobblemon Immersive Quests loaded")
    }

    /** Sends what the player has unlocked, accepted and completed, never what is still secret. */
    private fun sendQuests(player: ServerPlayer) {
        val progress = QuestProgress.of(player.server)
        // A copy, because in single player the interface would share the set the server changes
        val completed = progress.completedBy(player.uuid).toSet()
        send(player, QuestLibraryPayload(QuestManager.library.sentTo(progress.acceptedBy(player.uuid), completed)))
        send(player, QuestProgressPayload(completed))
    }

    private fun send(player: ServerPlayer, payload: CustomPacketPayload) {
        // Players without the mod cannot receive quests
        if (ServerPlayNetworking.canSend(player, payload.type())) ServerPlayNetworking.send(player, payload)
    }

    private object QuestReloadListener : SimpleSynchronousResourceReloadListener {
        override fun getFabricId() = ImmersiveQuests.id("quests")

        override fun onResourceManagerReload(resources: ResourceManager) = QuestManager.reload(resources)
    }
}
