package immersivequests.script

import com.bedrockk.molang.runtime.MoParams
import com.bedrockk.molang.runtime.value.MoValue
import com.cobblemon.mod.common.api.molang.function.PlayerMoLangFunctions
import immersivequests.ImmersiveQuests
import immersivequests.loader.QuestManager
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import immersivequests.storage.QuestProgress
import net.minecraft.Util
import net.minecraft.server.level.ServerPlayer
import java.util.UUID

/** What quest creators can use in Cobblemon's dialogue files: `q.player.immersivequests_complete_quest('my_pack:my_quest')` */
object QuestFunctions {
    /** The functions that only make sense for side quests. */
    internal val sideQuestNames =
        setOf("immersivequests_accept_quest", "immersivequests_is_quest_accepted", "immersivequests_abandon_quest")

    val names: Set<String> = functions(Util.NIL_UUID, ::QuestProgress, { QuestLibrary(emptyList(), emptyList(), emptyList()) }).keys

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
        fun function(name: String, action: (Quest, MoParams) -> Boolean): Pair<String, (MoParams) -> Any> =
            name to { params -> findQuest(name, params, library())?.let { action(it, params) } ?: false }

        fun isAvailable(quest: Quest) = library().isAvailable(quest.id, progress().completedBy(player))

        // Prefixed, because every mod shares the same list of player functions
        return mapOf(
            function("immersivequests_is_quest_completed") { quest, _ -> quest.id in progress().completedBy(player) },
            // False until a side quest is accepted, and again once it is completed
            function("immersivequests_is_quest_accepted") { quest, _ -> quest.id in progress().acceptedBy(player) },
            // A side quest is available until it is accepted
            function("immersivequests_is_quest_available") { quest, _ ->
                isAvailable(quest) && quest.id !in progress().acceptedBy(player)
            },
            // Returns false if nothing changed
            function("immersivequests_accept_quest") { quest, _ ->
                if (quest.chapter == null) progress().accept(player, quest.id)
                else {
                    ImmersiveQuests.LOGGER.warn(ImmersiveQuests.message("script.story_quest", quest.id.toString()).string)
                    false
                }
            },
            // Also abandons a side quest whose creator does not let players abandon it. Returns false if nothing changed
            function("immersivequests_abandon_quest") { quest, _ ->
                if (quest.chapter == null) progress().abandon(player, quest.id)
                else {
                    ImmersiveQuests.LOGGER.warn(ImmersiveQuests.message("script.story_quest_abandon", quest.id.toString()).string)
                    false
                }
            },
            // A second parameter, true, also completes a quest that is locked or not accepted. Returns false if nothing changed
            function("immersivequests_complete_quest") { quest, params ->
                val force = params.contains(1) && params.get<MoValue>(1).asDouble() != 0.0
                val completed = quest.id in progress().completedBy(player)
                val problem = when {
                    force || completed -> null
                    quest.chapter == null && quest.id !in progress().acceptedBy(player) -> "not_accepted"
                    !isAvailable(quest) -> "locked_quest"
                    else -> null
                }
                if (problem == null) progress().complete(player, quest.id)
                else {
                    ImmersiveQuests.LOGGER.warn(ImmersiveQuests.message("script.$problem", quest.id.toString()).string)
                    false
                }
            },
        )
    }

    private fun findQuest(function: String, params: MoParams, library: QuestLibrary): Quest? {
        val id = if (params.contains(0)) params.get<MoValue>(0).asString() else ""
        val quest = library.quests.find { it.id.toString() == id }
        if (quest == null) ImmersiveQuests.LOGGER.error(ImmersiveQuests.message("script.unknown_quest", function, id).string)
        return quest
    }
}
