package immersivequests.storage

import immersivequests.ImmersiveQuests
import immersivequests.model.Claim
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.saveddata.SavedData
import java.util.UUID

/** The chunks each team protects, in the order they were claimed, saved in the world's `data` folder. A chunk belongs to one team at most. */
class Claims : SavedData() {
    private val owners = linkedMapOf<Claim, UUID>()

    private val changeListeners = mutableListOf<(UUID) -> Unit>()

    /** [listener] is called with the team whose claims changed. */
    fun onChange(listener: (UUID) -> Unit) {
        changeListeners += listener
    }

    /** The team that claims this chunk, or null if it is free. */
    fun owner(claim: Claim): UUID? = owners[claim]

    /** The team's chunks, in the order they were claimed. */
    fun of(team: UUID): List<Claim> = owners.filterValues { it == team }.keys.toList()

    /** Returns false if the chunk already belongs to a team. The limit must have been checked before. */
    fun claim(claim: Claim, team: UUID): Boolean {
        if (claim in owners) return false
        owners[claim] = team
        changed(team)
        return true
    }

    /** Frees the chunk. Returns the team it belonged to, or null if it was free. */
    fun unclaim(claim: Claim): UUID? {
        val team = owners.remove(claim) ?: return null
        changed(team)
        return team
    }

    /** Frees every chunk of a team that no longer exists. */
    fun forgetTeam(team: UUID) {
        if (owners.values.removeAll { it == team }) changed(team)
    }

    private fun changed(team: UUID) {
        setDirty()
        changeListeners.forEach { it(team) }
    }

    override fun save(tag: CompoundTag, registries: HolderLookup.Provider): CompoundTag {
        tag.put(CLAIMS, owners.entries.mapTo(ListTag()) { (claim, team) ->
            CompoundTag().apply {
                putString(TEAM, team.toString())
                putString(DIMENSION, claim.dimension.toString())
                putInt(X, claim.x)
                putInt(Z, claim.z)
            }
        })
        return tag
    }

    companion object {
        private const val CLAIMS = "claims"
        private const val TEAM = "team"
        private const val DIMENSION = "dimension"
        private const val X = "x"
        private const val Z = "z"

        // No data fixer: those only update Minecraft's own files.
        // Minecraft accepts null there, but the mark saying so is lost in the renamed game files
        @Suppress("TYPE_MISMATCH_BASED_ON_JAVA_ANNOTATIONS")
        private val FACTORY = Factory(::Claims, { tag, _ -> load(tag) }, null)

        /** The claims of the world, loaded the first time they are needed. */
        fun of(server: MinecraftServer): Claims = server.overworld().dataStorage.computeIfAbsent(FACTORY, "${ImmersiveQuests.MOD_ID}_claims")

        // Skips damaged claims: if loading failed, Minecraft would start empty and every base would lose its protection
        internal fun load(tag: CompoundTag) = Claims().apply {
            tag.getList(CLAIMS, Tag.TAG_COMPOUND.toInt()).forEach { entry ->
                val saved = entry as CompoundTag
                val team = try {
                    UUID.fromString(saved.getString(TEAM))
                } catch (_: IllegalArgumentException) {
                    null
                }
                val dimension = ResourceLocation.tryParse(saved.getString(DIMENSION))
                if (team == null || dimension == null || !saved.contains(X) || !saved.contains(Z)) {
                    ImmersiveQuests.LOGGER.error(ImmersiveQuests.message("team.skipped_claim", saved.toString()).string)
                    return@forEach
                }
                owners.putIfAbsent(Claim(dimension, saved.getInt(X), saved.getInt(Z)), team)
            }
        }
    }
}
