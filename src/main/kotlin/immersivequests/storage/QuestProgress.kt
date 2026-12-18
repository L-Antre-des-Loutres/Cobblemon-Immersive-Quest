package immersivequests.storage

import immersivequests.ImmersiveQuests
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.saveddata.SavedData
import java.util.UUID

/** The quests each player has accepted and completed, saved in the world's `data` folder. */
class QuestProgress : SavedData() {
    private class PlayerQuests {
        val accepted = mutableSetOf<ResourceLocation>()
        val completed = mutableSetOf<ResourceLocation>()
    }

    private val players = mutableMapOf<UUID, PlayerQuests>()

    /** Called with the player whose progress changed, to tell their game about it. */
    var onChange: (UUID) -> Unit = {}

    /** Not completed yet, in the order they were accepted. Can include quests that are no longer in a datapack. */
    fun acceptedBy(player: UUID): Set<ResourceLocation> = players[player]?.accepted.orEmpty()

    /** In the order they were completed. Can include quests that are no longer in a datapack. */
    fun completedBy(player: UUID): Set<ResourceLocation> = players[player]?.completed.orEmpty()

    /** Returns false if the player had already accepted or completed it. */
    fun accept(player: UUID, quest: ResourceLocation): Boolean {
        val quests = players.getOrPut(player, ::PlayerQuests)
        val added = quest !in quests.completed && quests.accepted.add(quest)
        if (added) changed(player)
        return added
    }

    /** Clears a quest the player accepted, so it can be accepted again. Returns false if they had not accepted it. */
    fun abandon(player: UUID, quest: ResourceLocation): Boolean {
        val quests = players[player] ?: return false
        if (!quests.accepted.remove(quest)) return false
        if (quests.accepted.isEmpty() && quests.completed.isEmpty()) players.remove(player)
        changed(player)
        return true
    }

    /** Returns false if the player had already completed it. */
    fun complete(player: UUID, quest: ResourceLocation): Boolean = complete(player, listOf(quest))

    /** Returns false if the player had already completed all of them. */
    fun complete(player: UUID, quests: Collection<ResourceLocation>): Boolean {
        val playerQuests = players.getOrPut(player, ::PlayerQuests)
        val added = playerQuests.completed.addAll(quests)
        playerQuests.accepted.removeAll(quests.toSet())
        if (added) changed(player)
        return added
    }

    /** Returns false if the player had no progress. */
    fun reset(player: UUID): Boolean {
        val removed = players.remove(player) != null
        if (removed) changed(player)
        return removed
    }

    /** Returns false if the player had not accepted or completed it. */
    fun reset(player: UUID, quest: ResourceLocation): Boolean = reset(player, setOf(quest))

    /** Returns false if the player had not accepted or completed any of them. */
    fun reset(player: UUID, quests: Set<ResourceLocation>): Boolean {
        val remaining = players[player] ?: return false
        val wasAccepted = remaining.accepted.removeAll(quests)
        val wasCompleted = remaining.completed.removeAll(quests)
        val removed = wasAccepted || wasCompleted
        if (remaining.accepted.isEmpty() && remaining.completed.isEmpty()) players.remove(player)
        if (removed) changed(player)
        return removed
    }

    private fun changed(player: UUID) {
        setDirty()
        onChange(player)
    }

    override fun save(tag: CompoundTag, registries: HolderLookup.Provider): CompoundTag {
        val saved = CompoundTag()
        players.forEach { (player, quests) ->
            saved.put(player.toString(), CompoundTag().apply {
                put(ACCEPTED, saveIds(quests.accepted))
                put(COMPLETED, saveIds(quests.completed))
            })
        }
        tag.put(PLAYERS, saved)
        return tag
    }

    private fun saveIds(quests: Set<ResourceLocation>) = quests.mapTo(ListTag()) { StringTag.valueOf(it.toString()) }

    companion object {
        private const val PLAYERS = "players"
        private const val ACCEPTED = "accepted"
        private const val COMPLETED = "completed"

        // No data fixer: those only update Minecraft's own files
        private val FACTORY = Factory(::QuestProgress, { tag, _ -> load(tag) }, null)

        /** The progress of every player in the world, loaded the first time it is needed. */
        fun of(server: MinecraftServer): QuestProgress =
            server.overworld().dataStorage.computeIfAbsent(FACTORY, "${ImmersiveQuests.MOD_ID}_progress")

        // Skips damaged entries: if loading failed, Minecraft would start empty and overwrite everyone's progress
        internal fun load(tag: CompoundTag) = QuestProgress().apply {
            val saved = tag.getCompound(PLAYERS)
            saved.allKeys.forEach { key ->
                val player = parsePlayer(key) ?: return@forEach
                players[player] = PlayerQuests().apply {
                    loadIds(saved.getCompound(key), ACCEPTED, key, accepted)
                    loadIds(saved.getCompound(key), COMPLETED, key, completed)
                }
            }
        }

        private fun loadIds(saved: CompoundTag, list: String, player: String, quests: MutableSet<ResourceLocation>) {
            saved.getList(list, Tag.TAG_STRING.toInt()).mapNotNullTo(quests) { parseQuest(it.asString, player) }
        }

        private fun parsePlayer(id: String): UUID? = try {
            UUID.fromString(id)
        } catch (_: IllegalArgumentException) {
            ImmersiveQuests.LOGGER.error(ImmersiveQuests.message("progress.invalid_player", id).string)
            null
        }

        private fun parseQuest(id: String, player: String): ResourceLocation? {
            val quest = ResourceLocation.tryParse(id)
            if (quest == null) ImmersiveQuests.LOGGER.error(ImmersiveQuests.message("progress.invalid_quest", id, player).string)
            return quest
        }
    }
}
