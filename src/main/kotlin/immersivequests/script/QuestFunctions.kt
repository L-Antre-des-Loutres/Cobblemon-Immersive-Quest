package immersivequests.script

import com.bedrockk.molang.runtime.MoParams
import com.bedrockk.molang.runtime.value.MoValue
import com.cobblemon.mod.common.api.molang.function.PlayerMoLangFunctions
import immersivequests.ImmersiveQuests
import immersivequests.loader.QuestManager
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import immersivequests.storage.QuestProgress
import net.minecraft.server.level.ServerPlayer
import java.util.UUID

/** What quest creators can use in Cobblemon's dialogue files: `q.player.immersivequests_complete_quest('my_pack:my_quest')` */
object QuestFunctions {
    fun register() {
        PlayerMoLangFunctions.custom.add { player ->
            if (player is ServerPlayer) functions(player.uuid, { QuestProgress.of(player.server) }, { QuestManager.library })
            else emptyMap()
        }
    }

    // Looked up on each use: Cobblemon keeps the functions while the player is online, even after /reload
    internal fun functions(
        player: UUID,
        progress: () -> QuestProgress,
        library: () -> QuestLibrary,
    ): Map<String, (MoParams) -> Any> {
        fun function(name: String, action: (Quest) -> Boolean): Pair<String, (MoParams) -> Any> =
            name to { params -> findQuest(name, params, library())?.let(action) ?: false }

        fun isAvailable(quest: Quest) = library().isAvailable(quest.id, progress().completedBy(player))

        // Prefixed, because every mod shares the same list of player functions
        return mapOf(
            function("immersivequests_is_quest_completed") { it.id in progress().completedBy(player) },
            function("immersivequests_is_quest_available") { isAvailable(it) },
            // Returns false, and changes nothing, if the quest is locked or already completed
            function("immersivequests_complete_quest") { isAvailable(it) && progress().complete(player, it.id) },
        )
    }

    private fun findQuest(function: String, params: MoParams, library: QuestLibrary): Quest? {
        val id = if (params.contains(0)) params.get<MoValue>(0).asString() else ""
        val quest = library.quests.find { it.id.toString() == id }
        if (quest == null) ImmersiveQuests.LOGGER.error(ImmersiveQuests.message("script.unknown_quest", function, id).string)
        return quest
    }
}
