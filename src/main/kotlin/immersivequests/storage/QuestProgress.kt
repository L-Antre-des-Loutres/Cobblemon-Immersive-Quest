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

/** The quests each player has completed, saved in the world's `data` folder. */
class QuestProgress : SavedData() {
    private val completed = mutableMapOf<UUID, MutableSet<ResourceLocation>>()

    /** Called with the player whose progress changed, to tell their game about it. */
    var onChange: (UUID) -> Unit = {}

    /** In the order they were completed. Can include quests that are no longer in a datapack. */
    fun completedBy(player: UUID): Set<ResourceLocation> = completed[player].orEmpty()

    /** Returns false if the player had already completed it. */
    fun complete(player: UUID, quest: ResourceLocation): Boolean = complete(player, listOf(quest))

    /** Returns false if the player had already completed all of them. */
    fun complete(player: UUID, quests: Collection<ResourceLocation>): Boolean {
        val added = completed.getOrPut(player) { mutableSetOf() }.addAll(quests)
        if (added) changed(player)
        return added
    }

    /** Returns false if the player had no progress. */
    fun reset(player: UUID): Boolean {
        val removed = completed.remove(player) != null
        if (removed) changed(player)
        return removed
    }

    /** Returns false if the player had not completed it. */
    fun reset(player: UUID, quest: ResourceLocation): Boolean = reset(player, setOf(quest))

    /** Returns false if the player had not completed any of them. */
    fun reset(player: UUID, quests: Set<ResourceLocation>): Boolean {
        val remaining = completed[player] ?: return false
        val removed = remaining.removeAll(quests)
        if (remaining.isEmpty()) completed.remove(player)
        if (removed) changed(player)
        return removed
    }

    private fun changed(player: UUID) {
        setDirty()
        onChange(player)
    }

    override fun save(tag: CompoundTag, registries: HolderLookup.Provider): CompoundTag {
        val players = CompoundTag()
        completed.forEach { (player, quests) ->
            val ids = quests.mapTo(ListTag()) { StringTag.valueOf(it.toString()) }
            players.put(player.toString(), CompoundTag().apply { put(COMPLETED, ids) })
        }
        tag.put(PLAYERS, players)
        return tag
    }

    companion object {
        private const val PLAYERS = "players"
        private const val COMPLETED = "completed"

        // No data fixer: those only update Minecraft's own files
        private val FACTORY = Factory(::QuestProgress, { tag, _ -> load(tag) }, null)

        /** The progress of every player in the world, loaded the first time it is needed. */
        fun of(server: MinecraftServer): QuestProgress =
            server.overworld().dataStorage.computeIfAbsent(FACTORY, "${ImmersiveQuests.MOD_ID}_progress")

        // Skips damaged entries: if loading failed, Minecraft would start empty and overwrite everyone's progress
        internal fun load(tag: CompoundTag) = QuestProgress().apply {
            val players = tag.getCompound(PLAYERS)
            players.allKeys.forEach { key ->
                val player = parsePlayer(key) ?: return@forEach
                val ids = players.getCompound(key).getList(COMPLETED, Tag.TAG_STRING.toInt())
                completed[player] = ids.mapNotNullTo(mutableSetOf()) { parseQuest(it.asString, key) }
            }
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
