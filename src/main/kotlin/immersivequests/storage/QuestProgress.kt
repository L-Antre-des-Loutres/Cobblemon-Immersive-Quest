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

    /** In the order they were completed. Can include quests that are no longer in a datapack. */
    fun completedBy(player: UUID): Set<ResourceLocation> = completed[player].orEmpty()

    /** Returns false if the player had already completed it. */
    fun complete(player: UUID, quest: ResourceLocation): Boolean {
        val added = completed.getOrPut(player) { mutableSetOf() }.add(quest)
        if (added) setDirty()
        return added
    }

    /** Returns false if the player had no progress. */
    fun reset(player: UUID): Boolean {
        val removed = completed.remove(player) != null
        if (removed) setDirty()
        return removed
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

        internal fun load(tag: CompoundTag) = QuestProgress().apply {
            val players = tag.getCompound(PLAYERS)
            players.allKeys.forEach { player ->
                val ids = players.getCompound(player).getList(COMPLETED, Tag.TAG_STRING.toInt())
                completed[UUID.fromString(player)] = ids.mapTo(mutableSetOf()) { ResourceLocation.parse(it.asString) }
            }
        }
    }
}
