package immersivequests.storage

import immersivequests.ImmersiveQuests
import immersivequests.model.ClaimSetting
import immersivequests.model.Zone
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.saveddata.SavedData
import java.util.UUID

/**
 * The zones of the server, in the order they were created, saved in the world's `data` folder. Their chunks are in [Claims].
 * There is always one, [DEFAULT]: it can be renamed, not deleted.
 */
class Zones : SavedData() {
    private val zones = linkedMapOf(DEFAULT to Zone(DEFAULT, ImmersiveQuests.message("zone.default_name").string))

    val all: Collection<Zone> get() = zones.values

    fun byId(id: UUID): Zone? = zones[id]

    /** The zone with this name, ignoring case. */
    fun named(name: String): Zone? = zones.values.find { it.name.equals(name, ignoreCase = true) }

    /** The name must have been checked before. */
    fun create(name: String): Zone = Zone(UUID.randomUUID(), name).also(::put)

    /** The name must have been checked before. Returns false if the zone does not exist. */
    fun rename(zone: UUID, name: String): Boolean {
        put((zones[zone] ?: return false).copy(name = name))
        return true
    }

    /** Lets players do this in the zone, or no longer. Returns false if the zone does not exist or nothing changes. */
    fun setAllowed(zone: UUID, setting: ClaimSetting, allowed: Boolean): Boolean {
        val changing = zones[zone] ?: return false
        if ((setting in changing.allowed) == allowed) return false
        put(changing.copy(allowed = if (allowed) changing.allowed + setting else changing.allowed - setting))
        return true
    }

    /** Its chunks must be freed too, with [Claims.forgetTeam]. Returns false if the zone does not exist or is the default one. */
    fun delete(zone: UUID): Boolean {
        if (zone == DEFAULT || zones.remove(zone) == null) return false
        setDirty()
        return true
    }

    private fun put(zone: Zone) {
        zones[zone.id] = zone
        setDirty()
    }

    override fun save(tag: CompoundTag, registries: HolderLookup.Provider): CompoundTag {
        tag.put(ZONES, zones.values.mapTo(ListTag()) { zone ->
            CompoundTag().apply {
                putString(ID, zone.id.toString())
                putString(NAME, zone.name)
                put(ALLOWED, zone.allowed.mapTo(ListTag()) { StringTag.valueOf(it.key) })
            }
        })
        return tag
    }

    companion object {
        /** The zone every world has. */
        val DEFAULT: UUID = UUID.fromString("5e7a1b2c-0000-4000-8000-000000000001")

        private const val ZONES = "zones"
        private const val ID = "id"
        private const val NAME = "name"
        private const val ALLOWED = "allowed"

        // No data fixer: those only update Minecraft's own files.
        // Minecraft accepts null there, but the mark saying so is lost in the renamed game files
        @Suppress("TYPE_MISMATCH_BASED_ON_JAVA_ANNOTATIONS")
        private val FACTORY = Factory(::Zones, { tag, _ -> load(tag) }, null)

        /** The zones of the world, loaded the first time they are needed. */
        fun of(server: MinecraftServer): Zones = server.overworld().dataStorage.computeIfAbsent(FACTORY, "${ImmersiveQuests.MOD_ID}_zones")

        // Skips damaged zones: if loading failed, Minecraft would start empty and overwrite every zone
        internal fun load(tag: CompoundTag) = Zones().apply {
            tag.getList(ZONES, Tag.TAG_COMPOUND.toInt()).forEach { entry ->
                val saved = entry as CompoundTag
                val id = try {
                    UUID.fromString(saved.getString(ID))
                } catch (_: IllegalArgumentException) {
                    null
                }
                val name = saved.getString(NAME)
                if (id == null || name.isBlank()) {
                    ImmersiveQuests.LOGGER.error(ImmersiveQuests.message("zone.skipped", saved.toString()).string)
                    return@forEach
                }
                // An unknown setting, from a newer version of the mod, is dropped
                zones[id] = Zone(id, name, saved.getList(ALLOWED, Tag.TAG_STRING.toInt()).mapNotNull { ClaimSetting.of(it.asString) }.toSet())
            }
        }
    }
}
