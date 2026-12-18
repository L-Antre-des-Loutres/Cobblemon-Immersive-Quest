package immersivequests.storage

import immersivequests.ImmersiveQuests
import immersivequests.model.Team
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.saveddata.SavedData
import java.util.UUID

/** Every team of the world, in the order they were created, saved in the world's `data` folder. A player is in one team at most. */
class Teams : SavedData() {
    private val teams = linkedMapOf<UUID, Team>()

    /** Called with the players whose team changed, to tell their game about it: the creator, or everyone who was in the team someone left. */
    var onChange: (Collection<UUID>) -> Unit = {}

    val all: Collection<Team> get() = teams.values

    fun byId(id: UUID): Team? = teams[id]

    /** The player's team, or null if they have none. */
    fun of(player: UUID): Team? = teams.values.find { player in it.members }

    /** The team with this name, ignoring case. */
    fun named(name: String): Team? = teams.values.find { it.name.equals(name, ignoreCase = true) }

    /** Makes [leader] the only member of a new team. The name and the player must have been checked before. */
    fun create(name: String, leader: UUID): Team {
        val team = Team(UUID.randomUUID(), name, leader, listOf(leader))
        teams[team.id] = team
        setDirty()
        onChange(team.members)
        return team
    }

    /**
     * Takes the player out of their team. The oldest member leads when the leader leaves, and the team is deleted when its last member leaves.
     * Returns the team as it was before, or null if the player had none.
     */
    fun leave(player: UUID): Team? {
        val team = of(player) ?: return null
        val members = team.members - player
        if (members.isEmpty()) teams.remove(team.id)
        else teams[team.id] = team.copy(leader = if (team.leader == player) members.first() else team.leader, members = members)
        setDirty()
        onChange(team.members)
        return team
    }

    override fun save(tag: CompoundTag, registries: HolderLookup.Provider): CompoundTag {
        tag.put(TEAMS, teams.values.mapTo(ListTag()) { team ->
            CompoundTag().apply {
                putString(ID, team.id.toString())
                putString(NAME, team.name)
                putString(LEADER, team.leader.toString())
                put(MEMBERS, team.members.mapTo(ListTag()) { StringTag.valueOf(it.toString()) })
            }
        })
        return tag
    }

    companion object {
        private const val TEAMS = "teams"
        private const val ID = "id"
        private const val NAME = "name"
        private const val LEADER = "leader"
        private const val MEMBERS = "members"

        // No data fixer: those only update Minecraft's own files.
        // Minecraft accepts null there, but the mark saying so is lost in the renamed game files
        @Suppress("TYPE_MISMATCH_BASED_ON_JAVA_ANNOTATIONS")
        private val FACTORY = Factory(::Teams, { tag, _ -> load(tag) }, null)

        /** The teams of the world, loaded the first time they are needed. */
        fun of(server: MinecraftServer): Teams = server.overworld().dataStorage.computeIfAbsent(FACTORY, "${ImmersiveQuests.MOD_ID}_teams")

        // Skips damaged teams and members: if loading failed, Minecraft would start empty and overwrite every team
        internal fun load(tag: CompoundTag) = Teams().apply {
            tag.getList(TEAMS, Tag.TAG_COMPOUND.toInt()).forEach { entry ->
                val saved = entry as CompoundTag
                val id = parse(saved.getString(ID))
                val name = saved.getString(NAME)
                // A player found in an earlier team stays there
                val members = saved.getList(MEMBERS, Tag.TAG_STRING.toInt()).mapNotNull { parse(it.asString) }
                    .distinct().filter { member -> teams.values.none { member in it.members } }
                if (id == null || id in teams || name.isBlank() || members.isEmpty()) {
                    ImmersiveQuests.LOGGER.error(ImmersiveQuests.message("team.skipped_team", saved.toString()).string)
                    return@forEach
                }
                val leader = parse(saved.getString(LEADER))?.takeIf { it in members } ?: members.first()
                teams[id] = Team(id, name, leader, members)
            }
        }

        private fun parse(id: String): UUID? = try {
            UUID.fromString(id)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
