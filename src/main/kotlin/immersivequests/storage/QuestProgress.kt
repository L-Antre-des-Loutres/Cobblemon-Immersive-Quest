package immersivequests.storage

import immersivequests.ImmersiveQuests
import immersivequests.model.Team
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.IntTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.saveddata.SavedData
import java.util.UUID

/**
 * The quests each player has accepted and completed, and their counts in tasks and steps, saved in the world's `data` folder.
 * A shared side quest is accepted and counted by the player's team, if they have one, so every member works on the same progress;
 * completing it completes it for every member. Completed quests always belong to each player.
 */
class QuestProgress : SavedData() {
    private class Progress {
        val accepted = mutableSetOf<ResourceLocation>()
        /** Always empty for a team. */
        val completed = mutableSetOf<ResourceLocation>()
        /** By quest, then by task or step name. Only quests in progress. */
        val counts = mutableMapOf<ResourceLocation, MutableMap<String, Int>>()

        fun isEmpty() = accepted.isEmpty() && completed.isEmpty() && counts.isEmpty()
    }

    private val players = mutableMapOf<UUID, Progress>()

    /** The unfinished shared side quests of each team. */
    private val teams = mutableMapOf<UUID, Progress>()

    /** The player's team, or null. Set when the server starts. */
    var teamOf: (UUID) -> Team? = { null }

    /** Whether a side quest is shared by teams. Set when the server starts. */
    var isShared: (ResourceLocation) -> Boolean = { false }

    /** Called with the player whose progress changed, to tell their game about it. */
    var onChange: (UUID) -> Unit = {}

    /** Called with the player, the quest, the task or step name and its new count, after it changed. For a team, once for each member. */
    var onCounted: (UUID, ResourceLocation, String, Int) -> Unit = { _, _, _, _ -> }

    /** Called once for each quest a player newly completes, however it was completed. */
    var onCompleted: (UUID, ResourceLocation) -> Unit = { _, _ -> }

    /** Where the player's progress in this quest is kept, and who works on it. */
    private inner class Owner(player: UUID, quest: ResourceLocation) {
        val team = if (isShared(quest)) teamOf(player) else null
        val map = if (team == null) players else teams
        val id = team?.id ?: player
        /** Everyone working on it. */
        val workers = team?.members ?: listOf(player)

        fun progress(): Progress? = map[id]

        fun progressOrNew(): Progress = map.getOrPut(id, ::Progress)

        fun removeIfEmpty() {
            if (map[id]?.isEmpty() == true) map.remove(id)
        }
    }

    /**
     * The player's own progress, without the shared quests their team works on instead, followed by those,
     * except the ones the player completed before joining.
     */
    private fun <T> visible(player: UUID, read: (Progress) -> Collection<T>, quest: (T) -> ResourceLocation): List<T> {
        val team = teamOf(player)
        val own = players[player]?.let(read).orEmpty().filter { team == null || !isShared(quest(it)) }
        val completed = completedBy(player)
        val shared = team?.let { teams[it.id] }?.let(read).orEmpty().filter { isShared(quest(it)) && quest(it) !in completed }
        return own + shared
    }

    fun countsOf(player: UUID, quest: ResourceLocation): Map<String, Int> = Owner(player, quest).progress()?.counts?.get(quest).orEmpty()

    fun countsBy(player: UUID): Map<ResourceLocation, Map<String, Int>> =
        visible(player, { it.counts.entries }, { it.key }).associate { it.key to it.value }

    /** Adds [amount] to a count, never above [target]. Returns false if nothing changed. */
    fun add(player: UUID, quest: ResourceLocation, name: String, amount: Int, target: Int): Boolean {
        val owner = Owner(player, quest)
        val progress = owner.progressOrNew()
        val counts = progress.counts.getOrPut(quest, ::mutableMapOf)
        val before = counts[name] ?: 0
        val after = minOf(before + amount, target)
        if (after <= before) {
            if (counts.isEmpty()) progress.counts.remove(quest)
            owner.removeIfEmpty()
            return false
        }
        counts[name] = after
        changed(owner.workers)
        owner.workers.forEach { onCounted(it, quest, name, after) }
        return true
    }

    /** Not completed yet, in the order they were accepted, the team's shared ones last. Can include quests that are no longer in a datapack. */
    fun acceptedBy(player: UUID): Set<ResourceLocation> = visible(player, { it.accepted }, { it }).toCollection(LinkedHashSet())

    /** In the order they were completed. Can include quests that are no longer in a datapack. */
    fun completedBy(player: UUID): Set<ResourceLocation> = players[player]?.completed.orEmpty()

    /** For a shared quest, accepts it for the whole team. Returns false if the player had already accepted or completed it. */
    fun accept(player: UUID, quest: ResourceLocation): Boolean {
        if (quest in completedBy(player)) return false
        val owner = Owner(player, quest)
        val added = owner.progressOrNew().accepted.add(quest)
        if (added) changed(owner.workers) else owner.removeIfEmpty()
        return added
    }

    /** Clears a quest the player accepted, for the whole team if it is shared, so it can be accepted again. Returns false if it was not accepted. */
    fun abandon(player: UUID, quest: ResourceLocation): Boolean {
        val owner = Owner(player, quest)
        val progress = owner.progress() ?: return false
        if (!progress.accepted.remove(quest)) return false
        progress.counts.remove(quest)
        owner.removeIfEmpty()
        changed(owner.workers)
        return true
    }

    /** Returns false if the player had already completed it. */
    fun complete(player: UUID, quest: ResourceLocation): Boolean = complete(player, listOf(quest))

    /**
     * A shared quest is completed for every member of the player's team, even offline, and its team progress is cleared.
     * Returns false if nobody newly completed any of them.
     */
    fun complete(player: UUID, quests: Collection<ResourceLocation>): Boolean {
        val newlyCompleted = mutableListOf<Pair<UUID, ResourceLocation>>()
        val changedPlayers = mutableSetOf<UUID>()
        quests.distinct().forEach { quest ->
            val owner = Owner(player, quest)
            owner.progress()?.let {
                it.accepted.remove(quest)
                it.counts.remove(quest)
            }
            owner.removeIfEmpty()
            owner.workers.forEach { member ->
                val memberProgress = players.getOrPut(member, ::Progress)
                // The member's own progress, from before they joined the team
                memberProgress.accepted.remove(quest)
                memberProgress.counts.remove(quest)
                if (memberProgress.completed.add(quest)) {
                    newlyCompleted += member to quest
                    changedPlayers += member
                }
            }
        }
        if (newlyCompleted.isEmpty()) return false
        changed(changedPlayers)
        newlyCompleted.forEach { (member, quest) -> onCompleted(member, quest) }
        return true
    }

    /** Also clears what the player's team has accepted and counted in shared quests. Returns false if there was no progress. */
    fun reset(player: UUID): Boolean {
        val team = teamOf(player)
        val removed = players.remove(player) != null
        val teamRemoved = team != null && teams.remove(team.id) != null
        if (teamRemoved) changed(team!!.members) else if (removed) changed(listOf(player))
        return removed || teamRemoved
    }

    /** Returns false if the player had not accepted or completed it. */
    fun reset(player: UUID, quest: ResourceLocation): Boolean = reset(player, setOf(quest))

    /**
     * Also clears what the player's team has accepted and counted in these quests, if shared.
     * Returns false if the player had not accepted or completed any of them.
     */
    fun reset(player: UUID, quests: Set<ResourceLocation>): Boolean {
        val changedPlayers = mutableSetOf<UUID>()
        players[player]?.let { if (clear(it, quests)) changedPlayers += player }
        players[player]?.takeIf { it.isEmpty() }?.let { players.remove(player) }
        val team = teamOf(player)
        val teamProgress = team?.let { teams[it.id] }
        if (teamProgress != null && clear(teamProgress, quests.filter(isShared).toSet())) {
            changedPlayers += team.members
            if (teamProgress.isEmpty()) teams.remove(team.id)
        }
        changed(changedPlayers)
        return changedPlayers.isNotEmpty()
    }

    private fun clear(progress: Progress, quests: Set<ResourceLocation>): Boolean {
        val wasAccepted = progress.accepted.removeAll(quests)
        val wasCompleted = progress.completed.removeAll(quests)
        val wasCounted = quests.map { progress.counts.remove(it) != null }.any { it }
        return wasAccepted || wasCompleted || wasCounted
    }

    /**
     * The player's own progress in shared quests goes to the team they joined or created.
     * When both worked on the same quest, the highest count of each task or step is kept.
     */
    fun joined(player: UUID, team: UUID) {
        val own = players[player] ?: return
        val quests = (own.accepted + own.counts.keys).filter(isShared).toSet()
        if (quests.isEmpty()) return
        val teamProgress = teams.getOrPut(team, ::Progress)
        quests.forEach { quest ->
            if (own.accepted.remove(quest)) teamProgress.accepted += quest
            own.counts.remove(quest)?.let { merge(it, teamProgress, quest) }
        }
        if (own.isEmpty()) players.remove(player)
        changed(teamOf(player)?.members ?: listOf(player))
    }

    /**
     * A player who left a team, was kicked or lost it keeps a copy of its shared progress, to go on alone.
     * The team keeps its own, unless it no longer exists.
     */
    fun left(player: UUID, team: UUID) {
        val teamProgress = teams[team] ?: return
        val completed = completedBy(player)
        val quests = (teamProgress.accepted + teamProgress.counts.keys).filter { it !in completed }
        if (quests.isEmpty()) return
        val own = players.getOrPut(player, ::Progress)
        quests.forEach { quest ->
            if (quest in teamProgress.accepted) own.accepted += quest
            teamProgress.counts[quest]?.let { merge(it, own, quest) }
        }
        changed(listOf(player))
    }

    /** Keeps the highest of both counts of each task or step. */
    private fun merge(counts: Map<String, Int>, into: Progress, quest: ResourceLocation) {
        val target = into.counts.getOrPut(quest, ::mutableMapOf)
        counts.forEach { (name, count) -> target.merge(name, count, ::maxOf) }
    }

    /** Drops the shared progress of a team that no longer exists. */
    fun forgetTeam(team: UUID) {
        if (teams.remove(team) != null) setDirty()
    }

    private fun changed(players: Collection<UUID>) {
        if (players.isEmpty()) return
        setDirty()
        players.forEach(onChange)
    }

    override fun save(tag: CompoundTag, registries: HolderLookup.Provider): CompoundTag {
        tag.put(PLAYERS, save(players))
        tag.put(TEAMS, save(teams))
        return tag
    }

    private fun save(owners: Map<UUID, Progress>) = CompoundTag().apply {
        owners.forEach { (owner, progress) ->
            put(owner.toString(), CompoundTag().apply {
                put(ACCEPTED, saveIds(progress.accepted))
                put(COMPLETED, saveIds(progress.completed))
                put(COUNTS, CompoundTag().apply {
                    progress.counts.forEach { (quest, counts) ->
                        put(quest.toString(), CompoundTag().apply { counts.forEach { (name, count) -> put(name, IntTag.valueOf(count)) } })
                    }
                })
            })
        }
    }

    private fun saveIds(quests: Set<ResourceLocation>) = quests.mapTo(ListTag()) { StringTag.valueOf(it.toString()) }

    companion object {
        private const val PLAYERS = "players"
        private const val TEAMS = "teams"
        private const val ACCEPTED = "accepted"
        private const val COMPLETED = "completed"
        private const val COUNTS = "counts"

        // No data fixer: those only update Minecraft's own files.
        // Minecraft accepts null there, but the mark saying so is lost in the renamed game files
        @Suppress("TYPE_MISMATCH_BASED_ON_JAVA_ANNOTATIONS")
        private val FACTORY = Factory(::QuestProgress, { tag, _ -> load(tag) }, null)

        /** The progress of every player in the world, loaded the first time it is needed. */
        fun of(server: MinecraftServer): QuestProgress =
            server.overworld().dataStorage.computeIfAbsent(FACTORY, "${ImmersiveQuests.MOD_ID}_progress")

        // Skips damaged entries: if loading failed, Minecraft would start empty and overwrite everyone's progress
        internal fun load(tag: CompoundTag) = QuestProgress().apply {
            load(tag.getCompound(PLAYERS), players)
            // Missing in worlds saved before shared side quests
            load(tag.getCompound(TEAMS), teams)
        }

        private fun load(saved: CompoundTag, owners: MutableMap<UUID, Progress>) {
            saved.allKeys.forEach { key ->
                val owner = parsePlayer(key) ?: return@forEach
                owners[owner] = Progress().apply {
                    loadIds(saved.getCompound(key), ACCEPTED, key, accepted)
                    loadIds(saved.getCompound(key), COMPLETED, key, completed)
                    // Missing in worlds saved before tasks and steps
                    val savedCounts = saved.getCompound(key).getCompound(COUNTS)
                    savedCounts.allKeys.forEach { quest ->
                        val id = parseQuest(quest, key) ?: return@forEach
                        val names = savedCounts.getCompound(quest)
                        counts[id] = names.allKeys.associateWithTo(mutableMapOf()) { names.getInt(it) }
                    }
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
