package immersivequests.storage

import immersivequests.ImmersiveQuests
import immersivequests.model.Base
import immersivequests.model.ClaimSetting
import immersivequests.model.Emblem
import immersivequests.model.Team
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.saveddata.SavedData
import java.util.UUID

/**
 * Every team of the world, in the order they were created, with their pending invitations, saved in the world's `data` folder.
 * A player is in one team at most. Several teams can invite the same player, as long as they have no team.
 */
class Teams : SavedData() {
    private val teams = linkedMapOf<UUID, Team>()

    private val changeListeners = mutableListOf<(Collection<UUID>) -> Unit>()
    private val deleteListeners = mutableListOf<(UUID) -> Unit>()
    private val joinListeners = mutableListOf<(UUID, UUID) -> Unit>()
    private val leaveListeners = mutableListOf<(UUID, UUID) -> Unit>()

    /** [listener] is called with the player and the team they joined or created, before the change listeners. */
    fun onJoin(listener: (player: UUID, team: UUID) -> Unit) {
        joinListeners += listener
    }

    /**
     * [listener] is called with the player and the team they left, were kicked from or lost when it was disbanded,
     * before the change and delete listeners.
     */
    fun onLeave(listener: (player: UUID, team: UUID) -> Unit) {
        leaveListeners += listener
    }

    /** [listener] is called with the players whose team or invitations changed: the members and invited players of each team involved. */
    fun onChange(listener: (Collection<UUID>) -> Unit) {
        changeListeners += listener
    }

    /** [listener] is called with the id of each team that no longer exists, disbanded or left by its last member. */
    fun onDelete(listener: (UUID) -> Unit) {
        deleteListeners += listener
    }

    val all: Collection<Team> get() = teams.values

    fun byId(id: UUID): Team? = teams[id]

    /** The player's team, or null if they have none. */
    fun of(player: UUID): Team? = teams.values.find { player in it.members }

    /** The team with this name, ignoring case. */
    fun named(name: String): Team? = teams.values.find { it.name.equals(name, ignoreCase = true) }

    /** The teams that invited the player, in the order they were created. */
    fun invitationsOf(player: UUID): List<Team> = teams.values.filter { player in it.invited }

    /** Makes [leader] the only member of a new team, and drops their invitations. The name and the player must have been checked before. */
    fun create(name: String, leader: UUID): Team {
        val inviting = dropInvitations(leader)
        val team = Team(UUID.randomUUID(), name, leader, listOf(leader))
        teams[team.id] = team
        changed(inviting + team, joined = leader to team.id)
        return team
    }

    /**
     * Takes the player out of their team. The oldest member leads when the leader leaves, and the team is deleted with its invitations
     * when its last member leaves. Returns the team as it was before, or null if the player had none.
     */
    fun leave(player: UUID): Team? {
        val team = of(player) ?: return null
        val members = team.members - player
        if (members.isEmpty()) teams.remove(team.id)
        else teams[team.id] = team.copy(leader = if (team.leader == player) members.first() else team.leader, members = members)
        changed(listOf(team))
        return team
    }

    /** Takes a member other than the leader out of the team. Returns false if they are not one. */
    fun kick(team: UUID, player: UUID): Boolean {
        val kicking = teams[team] ?: return false
        if (player !in kicking.members || player == kicking.leader) return false
        teams[team] = kicking.copy(members = kicking.members - player)
        changed(listOf(kicking))
        return true
    }

    /** Makes another member the leader. Returns false if they are not a member, or already the leader. */
    fun transfer(team: UUID, player: UUID): Boolean {
        val transferring = teams[team] ?: return false
        if (player !in transferring.members || player == transferring.leader) return false
        teams[team] = transferring.copy(leader = player)
        changed(listOf(transferring))
        return true
    }

    /** The name must have been checked before. Returns false if the team does not exist. */
    fun rename(team: UUID, name: String): Boolean {
        val renaming = teams[team] ?: return false
        teams[team] = renaming.copy(name = name)
        changed(listOf(renaming))
        return true
    }

    /** Null shows the leader's head again. Returns false if the team does not exist or already has this emblem. */
    fun setEmblem(team: UUID, emblem: Emblem?): Boolean {
        val changing = teams[team] ?: return false
        if (changing.emblem == emblem) return false
        teams[team] = changing.copy(emblem = emblem)
        changed(listOf(changing))
        return true
    }

    /** Returns false if the team does not exist or already has its base there. */
    fun setBase(team: UUID, base: Base?): Boolean {
        val changing = teams[team] ?: return false
        if (changing.base == base) return false
        teams[team] = changing.copy(base = base)
        changed(listOf(changing))
        return true
    }

    /** Lets players outside the team do this in its claims, or no longer. Returns false if the team does not exist or nothing changes. */
    fun setAllowed(team: UUID, setting: ClaimSetting, allowed: Boolean): Boolean {
        val changing = teams[team] ?: return false
        if ((setting in changing.allowed) == allowed) return false
        teams[team] = changing.copy(allowed = if (allowed) changing.allowed + setting else changing.allowed - setting)
        changed(listOf(changing))
        return true
    }

    /** [color] is RGB, or null for none. Returns false if the team does not exist or already has this colour. */
    fun setColor(team: UUID, color: Int?): Boolean {
        val changing = teams[team] ?: return false
        if (changing.color == color) return false
        teams[team] = changing.copy(color = color)
        changed(listOf(changing))
        return true
    }

    /** Returns false if the team does not exist, or the player already has a team or was already invited by it. */
    fun invite(team: UUID, player: UUID): Boolean {
        val inviting = teams[team] ?: return false
        if (of(player) != null || player in inviting.invited) return false
        teams[team] = inviting.copy(invited = inviting.invited + player)
        changed(listOf(inviting))
        return true
    }

    /** Cancels or declines an invitation. Returns false if there was none. */
    fun uninvite(team: UUID, player: UUID): Boolean {
        val inviting = teams[team] ?: return false
        if (player !in inviting.invited) return false
        teams[team] = inviting.copy(invited = inviting.invited - player)
        changed(listOf(inviting))
        return true
    }

    /** Accepts an invitation: the player becomes the newest member and their other invitations are dropped. Returns false if they were not invited. */
    fun join(team: UUID, player: UUID): Boolean = teams[team]?.invited?.contains(player) == true && add(team, player)

    /** Like [join], without an invitation. Returns false if the team does not exist or the player already has a team. */
    fun add(team: UUID, player: UUID): Boolean {
        val joining = teams[team] ?: return false
        if (of(player) != null) return false
        val inviting = dropInvitations(player)
        val joined = teams.getValue(team)
        teams[team] = joined.copy(members = joined.members + player)
        changed(inviting + joining, joined = player to team)
        return true
    }

    /** Deletes the team with its invitations. Returns the team as it was, or null if it does not exist. */
    fun disband(team: UUID): Team? {
        val disbanded = teams.remove(team) ?: return null
        changed(listOf(disbanded))
        return disbanded
    }

    /** Returns the teams that had invited the player, as they were before. */
    private fun dropInvitations(player: UUID): List<Team> {
        val inviting = invitationsOf(player)
        inviting.forEach { teams[it.id] = it.copy(invited = it.invited - player) }
        return inviting
    }

    /**
     * Saves, and tells about everyone who was or is in these teams, or invited by them. [before] is how the teams were before the change,
     * [joined] the player who joined a team, with its id.
     */
    private fun changed(before: List<Team>, joined: Pair<UUID, UUID>? = null) {
        setDirty()
        joined?.let { (player, team) -> joinListeners.forEach { it(player, team) } }
        before.distinctBy { it.id }.forEach { team ->
            val left = team.members - teams[team.id]?.members.orEmpty().toSet()
            left.forEach { player -> leaveListeners.forEach { it(player, team.id) } }
        }
        val after = before.mapNotNull { teams[it.id] }
        val players = (before + after).flatMap { it.members + it.invited }.distinct()
        changeListeners.forEach { it(players) }
        before.filter { it.id !in teams }.map { it.id }.distinct().forEach { id -> deleteListeners.forEach { it(id) } }
    }

    override fun save(tag: CompoundTag, registries: HolderLookup.Provider): CompoundTag {
        tag.put(TEAMS, teams.values.mapTo(ListTag()) { team ->
            CompoundTag().apply {
                putString(ID, team.id.toString())
                putString(NAME, team.name)
                putString(LEADER, team.leader.toString())
                put(MEMBERS, saveIds(team.members))
                put(INVITED, saveIds(team.invited))
                team.emblem?.let { putIntArray(EMBLEM, it.pixels.toIntArray()) }
                team.color?.let { putInt(COLOR, it) }
                if (team.allowed.isNotEmpty()) put(ALLOWED, team.allowed.mapTo(ListTag()) { StringTag.valueOf(it.key) })
                team.base?.let { base ->
                    put(BASE, CompoundTag().apply {
                        putString(DIMENSION, base.dimension.toString())
                        putInt(X, base.x)
                        putInt(Y, base.y)
                        putInt(Z, base.z)
                    })
                }
            }
        })
        return tag
    }

    private fun saveIds(players: List<UUID>) = players.mapTo(ListTag()) { StringTag.valueOf(it.toString()) }

    companion object {
        private const val TEAMS = "teams"
        private const val ID = "id"
        private const val NAME = "name"
        private const val LEADER = "leader"
        private const val MEMBERS = "members"
        private const val INVITED = "invited"
        private const val EMBLEM = "emblem"
        private const val COLOR = "color"
        private const val BASE = "base"
        private const val ALLOWED = "allowed"
        private const val DIMENSION = "dimension"
        private const val X = "x"
        private const val Y = "y"
        private const val Z = "z"

        // No data fixer: those only update Minecraft's own files.
        // Minecraft accepts null there, but the mark saying so is lost in the renamed game files
        @Suppress("TYPE_MISMATCH_BASED_ON_JAVA_ANNOTATIONS")
        private val FACTORY = Factory(::Teams, { tag, _ -> load(tag) }, null)

        /** The teams of the world, loaded the first time they are needed. */
        fun of(server: MinecraftServer): Teams = server.overworld().dataStorage.computeIfAbsent(FACTORY, "${ImmersiveQuests.MOD_ID}_teams")

        // Skips damaged teams and players: if loading failed, Minecraft would start empty and overwrite every team
        internal fun load(tag: CompoundTag) = Teams().apply {
            tag.getList(TEAMS, Tag.TAG_COMPOUND.toInt()).forEach { entry ->
                val saved = entry as CompoundTag
                val id = parse(saved.getString(ID))
                val name = saved.getString(NAME)
                // A player found in an earlier team stays there
                val members = loadIds(saved, MEMBERS).filter { member -> teams.values.none { member in it.members } }
                if (id == null || id in teams || name.isBlank() || members.isEmpty()) {
                    ImmersiveQuests.LOGGER.error(ImmersiveQuests.message("team.skipped_team", saved.toString()).string)
                    return@forEach
                }
                val leader = parse(saved.getString(LEADER))?.takeIf { it in members } ?: members.first()
                // A damaged emblem goes back to the leader's head, rather than losing the team
                val emblem = if (!saved.contains(EMBLEM)) null else Emblem.of(saved.getIntArray(EMBLEM).toList())
                if (saved.contains(EMBLEM) && emblem == null) ImmersiveQuests.LOGGER.error(ImmersiveQuests.message("team.skipped_emblem", name).string)
                // Missing in worlds saved before invitations
                val color = if (saved.contains(COLOR)) saved.getInt(COLOR) and 0xFFFFFF else null
                teams[id] = Team(id, name, leader, members, loadIds(saved, INVITED), emblem, color, loadBase(saved.getCompound(BASE)),
                    // An unknown setting, from a newer version of the mod, is dropped
                    saved.getList(ALLOWED, Tag.TAG_STRING.toInt()).mapNotNull { ClaimSetting.of(it.asString) }.toSet())
            }
            // Only players without a team can be invited
            teams.values.toList().forEach { team -> teams[team.id] = team.copy(invited = team.invited.filter { of(it) == null }) }
        }

        // A damaged base is dropped: the leader can place it again
        private fun loadBase(saved: CompoundTag): Base? {
            val dimension = ResourceLocation.tryParse(saved.getString(DIMENSION)) ?: return null
            if (listOf(X, Y, Z).any { !saved.contains(it) }) return null
            return Base(dimension, saved.getInt(X), saved.getInt(Y), saved.getInt(Z))
        }

        private fun loadIds(saved: CompoundTag, list: String) = saved.getList(list, Tag.TAG_STRING.toInt()).mapNotNull { parse(it.asString) }.distinct()

        private fun parse(id: String): UUID? = try {
            UUID.fromString(id)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
