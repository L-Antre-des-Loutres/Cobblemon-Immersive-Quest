package immersivequests.fabric

import immersivequests.ImmersiveQuests
import immersivequests.command.QuestCommands
import immersivequests.command.TeamCommands
import immersivequests.goal.Announcements
import immersivequests.goal.PokemonGoals
import immersivequests.loader.QuestManager
import immersivequests.model.Quest
import immersivequests.network.AbandonQuestPayload
import immersivequests.network.QuestLibraryPayload
import immersivequests.network.QuestProgressPayload
import immersivequests.script.QuestFunctions
import immersivequests.storage.Claims
import immersivequests.storage.QuestProgress
import immersivequests.storage.Teams
import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.fabricmc.fabric.api.resource.ResourceManagerHelper
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.resources.ResourceManager
import java.util.UUID

object ImmersiveQuestsFabric : ModInitializer {
    override fun onInitialize() {
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(QuestReloadListener)
        CommandRegistrationCallback.EVENT.register { dispatcher, _, _ ->
            QuestCommands.register(dispatcher)
            TeamCommands.register(dispatcher)
        }
        QuestFunctions.register()
        PokemonGoals.register()

        PayloadTypeRegistry.playS2C().register(QuestLibraryPayload.TYPE, QuestLibraryPayload.CODEC)
        PayloadTypeRegistry.playS2C().register(QuestProgressPayload.TYPE, QuestProgressPayload.CODEC)
        PayloadTypeRegistry.playC2S().register(AbandonQuestPayload.TYPE, AbandonQuestPayload.CODEC)
        ServerPlayNetworking.registerGlobalReceiver(AbandonQuestPayload.TYPE) { payload, context -> abandon(context.player(), payload) }
        TeamNetworking.register()
        ZoneNetworking.register()
        ClaimProtection.register()
        ServerPlayConnectionEvents.JOIN.register { handler, _, _ -> sendQuests(handler.player) }
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register { server, _, _ -> server.playerList.players.forEach(::sendQuests) }
        ServerLifecycleEvents.SERVER_STARTED.register { server ->
            val progress = QuestProgress.of(server)
            val teams = Teams.of(server)
            progress.teamOf = teams::of
            progress.isShared = { id -> QuestManager.library.quests.any { it.id == id && it.shared } }
            progress.onChange = { id -> server.playerList.getPlayer(id)?.let(::sendQuests) }
            // Joining or leaving a team changes which shared side quests a player sees
            teams.onChange { players -> players.forEach { id -> server.playerList.getPlayer(id)?.let(::sendQuests) } }
            // Teams calls these before deleting a team, so its last members still get their copy
            teams.onJoin(progress::joined)
            teams.onLeave(progress::left)
            teams.onDelete(progress::forgetTeam)
            teams.onDelete(Claims.of(server)::forgetTeam)
            // Above the hotbar. When several come at once, the last one stays: the quest after its last step
            fun announce(id: UUID, quest: ResourceLocation, text: (Quest) -> Component?) {
                val player = server.playerList.getPlayer(id) ?: return
                val found = QuestManager.library.quests.find { it.id == quest } ?: return
                text(found)?.let { player.displayClientMessage(it, true) }
            }
            progress.onCounted = { id, quest, name, count -> announce(id, quest) { Announcements.counted(it, name, count) } }
            progress.onCompleted = { id, quest -> announce(id, quest, Announcements::completed) }
        }

        ImmersiveQuests.LOGGER.info("Cobblemon Immersive Quests loaded")
    }

    /** Sends what the player has unlocked, accepted and completed, never what is still secret. */
    private fun sendQuests(player: ServerPlayer) {
        val progress = QuestProgress.of(player.server)
        // A copy, because in single player the interface would share the set the server changes
        val completed = progress.completedBy(player.uuid).toSet()
        val library = QuestManager.library.sentTo(progress.acceptedBy(player.uuid), completed)
        send(player, QuestLibraryPayload(library))
        // Only for quests the player receives, and copies for the same reason
        val sent = library.quests.map { it.id }.toSet()
        val counts = progress.countsBy(player.uuid).filterKeys { it in sent }.mapValues { it.value.toMap() }
        send(player, QuestProgressPayload(completed, counts))
    }

    /** Asked from the Quest Interface. Abandoning sends the player their quests again. Only the leader abandons a shared quest of their team. */
    private fun abandon(player: ServerPlayer, payload: AbandonQuestPayload) {
        val progress = QuestProgress.of(player.server)
        val team = Teams.of(player.server).of(player.uuid)
        val shared = QuestManager.library.quests.any { it.id == payload.quest && it.shared }
        if (shared && team != null && team.leader != player.uuid) return
        // A modified game could ask for any quest
        if (QuestManager.library.isAbandonable(payload.quest, progress.acceptedBy(player.uuid))) progress.abandon(player.uuid, payload.quest)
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
