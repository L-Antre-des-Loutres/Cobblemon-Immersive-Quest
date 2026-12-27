package immersivequests.command

import com.mojang.authlib.GameProfile
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.context.StringRange
import com.mojang.brigadier.suggestion.Suggestion
import com.mojang.brigadier.suggestion.Suggestions
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import immersivequests.ImmersiveQuests
import immersivequests.goal.QuestTicker
import immersivequests.loader.QuestManager
import immersivequests.model.Chapter
import immersivequests.model.ObjectiveState
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import immersivequests.model.QuestLibrary.Companion.SIDE_QUESTS
import immersivequests.storage.QuestProgress
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.commands.arguments.EntityArgument
import net.minecraft.commands.arguments.GameProfileArgument
import net.minecraft.commands.arguments.ResourceLocationArgument
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.resources.ResourceLocation
import java.util.concurrent.CompletableFuture

object QuestCommands {
    private const val PACK = "datapack"
    private const val CHAPTER = "chapter"
    private const val PLAYER = "player"
    private const val SELECTOR = "selector"
    private const val QUEST = "quest"
    private const val FORCE = "force"
    private const val NAME = "name"
    private const val AMOUNT = "amount"
    private const val ALL = "all"

    // These are read as quest IDs, so that they can be suggested first and the quests in order
    private val ALL_ID = ResourceLocation.withDefaultNamespace(ALL)
    private val SIDE_QUESTS_ID = ResourceLocation.withDefaultNamespace(SIDE_QUESTS)

    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.register(
            Commands.literal("immersivequests")
                .requires { it.hasPermission(Commands.LEVEL_GAMEMASTERS) }
                .then(Commands.literal("list").then(packAndChapter(::list)))
                .then(playerCommand("accept") { then(sideQuestArgument().executes(::accept)) })
                .then(playerCommand("abandon") { then(sideQuestArgument().executes(::abandon)) })
                .then(playerCommand("complete") {
                    then(
                        questArgument()
                            .executes { complete(it, force = false) }
                            .then(Commands.literal(FORCE).executes { complete(it, force = true) })
                    )
                })
                .then(playerCommand("tick") {
                    then(
                        questArgument().then(
                            nameArgument()
                                .executes { tick(it, amount = 1, force = false) }
                                .then(Commands.literal(FORCE).executes { tick(it, amount = 1, force = true) })
                                .then(
                                    Commands.argument(AMOUNT, IntegerArgumentType.integer(1))
                                        .executes { tick(it, IntegerArgumentType.getInteger(it, AMOUNT), force = false) }
                                        .then(Commands.literal(FORCE).executes { tick(it, IntegerArgumentType.getInteger(it, AMOUNT), force = true) })
                                )
                        )
                    )
                })
                .then(playerCommand("progress") {
                    executes { progress(it, pack = null, chapter = null) }
                    then(packAndChapter(::progress))
                })
                .then(playerCommand("reset") { then(questArgument().executes(::reset)) })
                .then(TeamAdminCommands.command())
                .then(ClaimCommands.admin())
                .then(ZoneCommands.command())
        )
    }

    /** A command about one or more players, followed by [rest]. */
    internal fun playerCommand(name: String, rest: ArgumentBuilder<CommandSourceStack, *>.() -> Unit) = Commands.literal(name).thenPlayers(rest)

    /**
     * One or more players, also offline, followed by [rest]. Read them with [players].
     * Minecraft has no argument for both offline players and "@s", so the second one is used when the first refuses the text.
     */
    internal fun <T : ArgumentBuilder<CommandSourceStack, T>> T.thenPlayers(rest: ArgumentBuilder<CommandSourceStack, *>.() -> Unit): T =
        then(Commands.argument(PLAYER, GameProfileArgument.gameProfile()).apply(rest))
            .then(Commands.argument(SELECTOR, EntityArgument.players()).apply(rest))

    internal fun players(context: CommandContext<CommandSourceStack>): Collection<GameProfile> =
        if (context.nodes.any { it.node.name == SELECTOR }) EntityArgument.getPlayers(context, SELECTOR).map { it.gameProfile }
        else GameProfileArgument.getGameProfiles(context, PLAYER)

    /** A datapack, then an optional chapter. [run] gets null for "all" and for a chapter that was left out. */
    private fun packAndChapter(run: (CommandContext<CommandSourceStack>, String?, String?) -> Int) =
        packArgument()
            .executes { run(it, nameOrNull(it, PACK), null) }
            .then(chapterArgument().executes { run(it, nameOrNull(it, PACK), nameOrNull(it, CHAPTER)) })

    private fun packArgument() = Commands.argument(PACK, StringArgumentType.word())
        .suggests { _, builder -> CompletableFuture.completedFuture(suggestPacks(QuestManager.library, builder)) }

    // Greedy, because the name of a chapter in a subfolder contains "/"
    private fun chapterArgument() = Commands.argument(CHAPTER, StringArgumentType.greedyString())
        .suggests { context, builder ->
            CompletableFuture.completedFuture(suggestChapters(QuestManager.library, nameOrNull(context, PACK), builder))
        }

    /** The datapack or chapter that was typed, or null for "all". */
    private fun nameOrNull(context: CommandContext<CommandSourceStack>, argument: String): String? =
        StringArgumentType.getString(context, argument).takeIf { it != ALL }

    private fun questArgument() = Commands.argument(QUEST, ResourceLocationArgument.id())
        .suggests { _, builder -> CompletableFuture.completedFuture(suggestQuests(QuestManager.library, builder)) }

    private fun sideQuestArgument() = Commands.argument(QUEST, ResourceLocationArgument.id())
        .suggests { _, builder -> CompletableFuture.completedFuture(suggestSideQuests(QuestManager.library, builder)) }

    // The names of the tasks and steps of the quest typed before, in the order of the file
    private fun nameArgument() = Commands.argument(NAME, StringArgumentType.word())
        .suggests { context, builder ->
            val id = runCatching { ResourceLocationArgument.getId(context, QUEST) }.getOrNull()
            val quest = QuestManager.library.quests.find { it.id == id }
            SharedSuggestionProvider.suggest(quest?.objectives?.map { it.id }.orEmpty(), builder)
        }

    /** "all", then every datapack. */
    internal fun suggestPacks(library: QuestLibrary, builder: SuggestionsBuilder): Suggestions =
        suggestNames(library.packs, builder)

    /** "all", then "side_quests" if this pack has any, then its chapters in the order of the story. */
    internal fun suggestChapters(library: QuestLibrary, pack: String?, builder: SuggestionsBuilder): Suggestions {
        val selected = library.from(pack)
        val sideQuests = if (selected.sideQuests.isEmpty()) emptyList() else listOf(SIDE_QUESTS)
        return suggestNames(sideQuests + selected.chapters.map { it.id.path }, builder)
    }

    private fun suggestNames(names: List<String>, builder: SuggestionsBuilder): Suggestions {
        val texts = (listOf(ALL) + names).distinct()
        return inOrder(builder, texts.filter { SharedSuggestionProvider.matchesSubStr(builder.remainingLowerCase, it) })
    }

    /** "all", then "side_quests" if there are any, then the quests in the order of the story, then each side quest. */
    internal fun suggestQuests(library: QuestLibrary, builder: SuggestionsBuilder): Suggestions {
        val typed = builder.remainingLowerCase
        return inOrder(builder, buildList {
            if (ALL.startsWith(typed)) add(ALL)
            if (library.sideQuests.isNotEmpty() && SIDE_QUESTS.startsWith(typed)) add(SIDE_QUESTS)
            SharedSuggestionProvider.filterResources(library.storyThenSide, typed, { it.id }) { add(it.id.toString()) }
        })
    }

    internal fun suggestSideQuests(library: QuestLibrary, builder: SuggestionsBuilder): Suggestions =
        inOrder(builder, buildList {
            SharedSuggestionProvider.filterResources(library.sideQuests, builder.remainingLowerCase, { it.id }) { add(it.id.toString()) }
        })

    /** Keeps the order of [texts]. The builder itself would sort them alphabetically. */
    private fun inOrder(builder: SuggestionsBuilder, texts: List<String>): Suggestions {
        val range = StringRange.between(builder.start, builder.input.length)
        return Suggestions(range, texts.map { Suggestion(range, it) })
    }

    private fun list(context: CommandContext<CommandSourceStack>, pack: String?, chapter: String?): Int {
        val library = QuestManager.library
        val refusal = selectionRefusal(library, pack, chapter)
        if (refusal != null) {
            context.source.sendFailure(refusal)
            return 0
        }

        describe(library, pack, chapter).forEach { line -> context.source.sendSuccess({ line }, false) }
        return library.from(pack, chapter).quests.size
    }

    /** Why this pack or chapter cannot be shown, or null if it can. */
    internal fun selectionRefusal(library: QuestLibrary, pack: String?, chapter: String?): Component? = when {
        library.packs.isEmpty() -> ImmersiveQuests.message("list.empty")
        pack != null && pack !in library.packs -> ImmersiveQuests.message("list.unknown_pack", pack)
        chapter == SIDE_QUESTS ->
            if (library.from(pack, chapter).sideQuests.isNotEmpty()) null
            else if (pack == null) ImmersiveQuests.message("list.no_side_quests_anywhere")
            else ImmersiveQuests.message("list.no_side_quests", pack)
        chapter != null && library.from(pack, chapter).chapters.isEmpty() ->
            if (pack == null) ImmersiveQuests.message("list.unknown_chapter_anywhere", chapter)
            else ImmersiveQuests.message("list.unknown_chapter", pack, chapter)
        else -> null
    }

    private fun accept(context: CommandContext<CommandSourceStack>): Int {
        val quest = loadedQuest(context) ?: return 0
        return changeProgress(context, { ImmersiveQuests.message("progress.accepted", it, quest.title) }) { player, progress ->
            val refusal = acceptRefusal(player.name, quest, progress.completedBy(player.id), progress.acceptedBy(player.id))
            if (refusal == null) progress.accept(player.id, quest.id)
            refusal
        }
    }

    /** Why this quest cannot be accepted, or null if it can. */
    internal fun acceptRefusal(
        player: String,
        quest: Quest,
        completed: Set<ResourceLocation>,
        accepted: Set<ResourceLocation>,
    ): Component? = when {
        quest.chapter != null -> ImmersiveQuests.message("progress.not_a_side_quest", quest.title)
        quest.id in completed -> ImmersiveQuests.message("progress.already_completed", player, quest.title)
        quest.id in accepted -> ImmersiveQuests.message("progress.already_accepted", player, quest.title)
        else -> null
    }

    /** Also abandons side quests whose creator does not let players abandon them. */
    private fun abandon(context: CommandContext<CommandSourceStack>): Int {
        val quest = loadedQuest(context) ?: return 0
        return changeProgress(context, { ImmersiveQuests.message("progress.abandoned", it, quest.title) }) { player, progress ->
            val refusal = abandonRefusal(player.name, quest, progress.completedBy(player.id), progress.acceptedBy(player.id))
            if (refusal == null) progress.abandon(player.id, quest.id)
            refusal
        }
    }

    /** Why this quest cannot be abandoned, or null if it can. */
    internal fun abandonRefusal(
        player: String,
        quest: Quest,
        completed: Set<ResourceLocation>,
        accepted: Set<ResourceLocation>,
    ): Component? = when {
        quest.chapter != null -> ImmersiveQuests.message("progress.not_a_side_quest_abandon", quest.title)
        quest.id in completed -> ImmersiveQuests.message("progress.already_completed", player, quest.title)
        quest.id !in accepted -> ImmersiveQuests.message("progress.not_accepted_abandon", player, quest.title)
        else -> null
    }

    /** The quest that was typed. Says so and returns null if it is not loaded. */
    private fun loadedQuest(context: CommandContext<CommandSourceStack>): Quest? {
        val id = ResourceLocationArgument.getId(context, QUEST)
        val quest = QuestManager.library.quests.find { it.id == id }
        if (quest == null) context.source.sendFailure(ImmersiveQuests.message("progress.unknown_quest", id.toString()))
        return quest
    }

    private fun tick(context: CommandContext<CommandSourceStack>, amount: Int, force: Boolean): Int {
        val quest = loadedQuest(context) ?: return 0
        val name = StringArgumentType.getString(context, NAME)
        val text = quest.objectives.find { it.id == name }?.text ?: Component.literal(name)
        return changeProgress(context, { ImmersiveQuests.message("progress.ticked", it, text, quest.title) }) { player, progress ->
            tickRefusal(player.name, quest, name, QuestTicker.tick(quest, name, amount, force, player.id, progress, QuestManager.library))
        }
    }

    /** Why nothing was ticked, or null if it was. */
    internal fun tickRefusal(player: String, quest: Quest, name: String, result: QuestTicker.Result): Component? {
        val text = quest.objectives.find { it.id == name }?.text ?: Component.literal(name)
        return when (result) {
            QuestTicker.Result.TICKED -> null
            QuestTicker.Result.UNKNOWN_NAME -> ImmersiveQuests.message("progress.unknown_name", quest.title, name)
            QuestTicker.Result.ALREADY_COMPLETED -> ImmersiveQuests.message("progress.already_completed", player, quest.title)
            QuestTicker.Result.NOT_WORKABLE -> ImmersiveQuests.message("progress.not_workable", player, quest.title, FORCE)
            QuestTicker.Result.NOT_CURRENT -> ImmersiveQuests.message("progress.not_current", player, text, FORCE)
            QuestTicker.Result.ALREADY_DONE -> ImmersiveQuests.message("progress.already_done", player, text)
        }
    }

    private fun complete(context: CommandContext<CommandSourceStack>, force: Boolean): Int {
        val id = ResourceLocationArgument.getId(context, QUEST)
        val library = QuestManager.library
        if (id == ALL_ID) return completeAll(context, library.storyThenSide, "list.empty", "all")
        if (id == SIDE_QUESTS_ID) {
            return completeAll(context, library.sideQuests, "list.no_side_quests_anywhere", "side_quests")
        }

        val quest = loadedQuest(context) ?: return 0
        return changeProgress(context, { ImmersiveQuests.message("progress.completed", it, quest.title) }) { player, progress ->
            val counts = progress.countsOf(player.id, quest.id)
            val refusal = refusal(player.name, quest, progress.completedBy(player.id), progress.acceptedBy(player.id), library, force, counts)
            if (refusal == null) progress.complete(player.id, id)
            refusal
        }
    }

    /** Also completes locked quests. [empty] and [group] are parts of message names. */
    private fun completeAll(context: CommandContext<CommandSourceStack>, quests: List<Quest>, empty: String, group: String): Int {
        if (quests.isEmpty()) {
            context.source.sendFailure(ImmersiveQuests.message(empty))
            return 0
        }

        return changeProgress(context, { ImmersiveQuests.message("progress.completed_$group", it) }) { player, progress ->
            if (progress.complete(player.id, quests.map { it.id })) null
            else ImmersiveQuests.message("progress.already_completed_$group", player.name)
        }
    }

    /**
     * Runs [change] for each player of the command and says how it went. [change] returns why nothing changed, or null.
     * Returns the number of players whose progress changed.
     */
    private fun changeProgress(
        context: CommandContext<CommandSourceStack>,
        success: (String) -> Component,
        change: (GameProfile, QuestProgress) -> Component?,
    ): Int {
        val source = context.source
        val progress = QuestProgress.of(source.server)
        return players(context).count { player ->
            val failure = change(player, progress)
            if (failure == null) source.sendSuccess({ success(player.name) }, true) else source.sendFailure(failure)
            failure == null
        }
    }

    /** Why this quest cannot be completed, or null if it can. */
    internal fun refusal(
        player: String,
        quest: Quest,
        completed: Set<ResourceLocation>,
        accepted: Set<ResourceLocation>,
        library: QuestLibrary,
        force: Boolean,
        counts: Map<String, Int> = emptyMap(),
    ): Component? = when {
        quest.id in completed -> ImmersiveQuests.message("progress.already_completed", player, quest.title)
        force -> null
        quest.chapter == null && quest.id !in accepted -> ImmersiveQuests.message("progress.not_accepted", player, quest.title, FORCE)
        !library.isAvailable(quest.id, completed) -> ImmersiveQuests.message("progress.locked", player, quest.title, FORCE)
        !quest.isFinished(counts) -> ImmersiveQuests.message("progress.steps_not_done", player, quest.title, FORCE)
        else -> null
    }

    private fun progress(context: CommandContext<CommandSourceStack>, pack: String?, chapter: String?): Int {
        val source = context.source
        val library = QuestManager.library
        // Without a pack or chapter, the player's quests can be shown even if nothing is loaded
        val refusal = if (pack == null && chapter == null) null else selectionRefusal(library, pack, chapter)
        if (refusal != null) {
            source.sendFailure(refusal)
            return 0
        }

        val selected = library.from(pack, chapter).quests
        val progress = QuestProgress.of(source.server)
        return players(context).sumOf { player ->
            val completed = progress.completedBy(player.id)
            describeProgress(player.name, completed, library, pack, chapter, progress.acceptedBy(player.id), progress.countsBy(player.id))
                .forEach { line -> source.sendSuccess({ line }, false) }
            selected.count { it.id in completed }
        }
    }

    private fun reset(context: CommandContext<CommandSourceStack>): Int {
        val id = ResourceLocationArgument.getId(context, QUEST)
        if (id == ALL_ID) {
            return changeProgress(context, { ImmersiveQuests.message("progress.reset", it) }) { player, progress ->
                if (progress.reset(player.id)) null else ImmersiveQuests.message("progress.no_progress", player.name)
            }
        }

        if (id == SIDE_QUESTS_ID) {
            val sideQuests = QuestManager.library.sideQuests.map { it.id }.toSet()
            return changeProgress(context, { ImmersiveQuests.message("progress.reset_side_quests", it) }) { player, progress ->
                if (progress.reset(player.id, sideQuests)) null else ImmersiveQuests.message("progress.no_side_quests", player.name)
            }
        }

        // Also works for a quest that is no longer in a datapack
        val title = QuestManager.library.quests.find { it.id == id }?.title ?: Component.literal(id.toString())
        return changeProgress(context, { ImmersiveQuests.message("progress.reset_quest", it, title) }) { player, progress ->
            if (progress.reset(player.id, id)) null else ImmersiveQuests.message("progress.no_quest_progress", player.name, title)
        }
    }

    internal fun describe(library: QuestLibrary, pack: String?, chapter: String? = null): List<Component> = buildList {
        val listed = library.from(pack, chapter)
        listed.chapters.forEach {
            add(describe(it))
            listed.questsIn(it.id).forEach { quest -> add(describe(quest)) }
        }
        if (listed.sideQuests.isNotEmpty()) {
            add(ImmersiveQuests.message("list.side_quests"))
            listed.sideQuests.forEach { add(describe(it)) }
        }

        val problems = listed.problems
        if (problems.isNotEmpty()) {
            val heading =
                if (problems.size == 1) ImmersiveQuests.message("list.one_problem")
                else ImmersiveQuests.message("list.several_problems", problems.size)
            add(heading.withStyle(ChatFormatting.RED))
            problems.forEach { add(it.describe().withStyle(ChatFormatting.RED)) }
        }

        library.severalStoriesWarning()?.let { add(it.withStyle(ChatFormatting.YELLOW)) }
    }

    /** How many quests are completed in each chapter, or the state of each quest if one chapter or the side quests were chosen. */
    internal fun describeProgress(
        player: String,
        completed: Set<ResourceLocation>,
        library: QuestLibrary,
        pack: String? = null,
        chapter: String? = null,
        accepted: Set<ResourceLocation> = emptySet(),
        counts: Map<ResourceLocation, Map<String, Int>> = emptyMap(),
    ): List<Component> = buildList {
        val selected = library.from(pack, chapter)
        val unlocked = (library.visibleTo(completed).quests.filter { !it.locked } + library.sideQuests).map { it.id }.toSet()
        fun count(quests: List<Quest>) = quests.count { it.id in completed }
        fun addQuests(name: MutableComponent, quests: List<Quest>) {
            // Gray in the summary, so the numbers stand out
            if (chapter == null) name.withStyle(ChatFormatting.GRAY)
            val numbers = Component.literal("${count(quests)}/${quests.size}")
            if (quests.isNotEmpty() && count(quests) == quests.size) numbers.withStyle(ChatFormatting.GREEN)
            add(Component.empty().append(name.append(": ")).append(numbers))

            if (chapter != null) quests.forEach { quest ->
                val (state, color) = when (quest.id) {
                    in completed -> "completed" to ChatFormatting.GREEN
                    in accepted -> "accepted" to ChatFormatting.YELLOW
                    in unlocked -> "available" to ChatFormatting.WHITE
                    else -> "locked" to ChatFormatting.GRAY
                }
                add(describe(quest).append(": ").append(ImmersiveQuests.message("progress.state_$state").withStyle(color)))
                // A quest the player cannot work on yet shows its tasks and steps in gray
                val workable = quest.id in completed || quest.id in accepted || (quest.chapter != null && quest.id in unlocked)
                addAll(describeObjectives(quest, counts[quest.id].orEmpty(), quest.id in completed, workable))
            }
        }

        if (chapter == null) {
            // A chapter without quests cannot be completed, so it is not counted
            val chapters = selected.chapters.map { selected.questsIn(it.id) }.filter { it.isNotEmpty() }
            val done = chapters.count { quests -> count(quests) == quests.size }
            add(ImmersiveQuests.message("progress.heading", player, done, chapters.size))
        } else {
            add(ImmersiveQuests.message("progress.chapter_heading", player))
        }
        selected.chapters.forEach { addQuests(describe(it), selected.questsIn(it.id)) }
        if (selected.sideQuests.isNotEmpty()) addQuests(ImmersiveQuests.message("list.side_quests"), selected.sideQuests)

        // The chapter of a quest that is not loaded is unknown
        if (chapter != null) return@buildList
        val loaded = library.quests.map { it.id }.toSet()
        (completed + accepted).filter { it !in loaded && (pack == null || it.namespace == pack) }.sortedBy { it.toString() }.forEach {
            add(ImmersiveQuests.message("progress.not_loaded", it.toString()).withStyle(ChatFormatting.GRAY))
        }
    }

    /** `[x]` and `[ ]` for tasks, `-` for steps, green when done, white when being worked on, gray when not reached yet. */
    private fun describeObjectives(quest: Quest, counts: Map<String, Int>, completed: Boolean, workable: Boolean) =
        quest.objectives.map { objective ->
            val state = quest.stateOf(objective, counts, completed)
            val done = state == ObjectiveState.DONE
            val text = if (objective.count > 1) {
                val count = if (done) objective.count else (counts[objective.id] ?: 0).coerceAtMost(objective.count)
                ImmersiveQuests.message("progress.counter", objective.text, count, objective.count)
            } else objective.text
            val key = when {
                objective !in quest.tasks -> "progress.step"
                done -> "progress.task_done"
                else -> "progress.task"
            }
            val color = when {
                done -> ChatFormatting.GREEN
                state == ObjectiveState.CURRENT && workable -> ChatFormatting.WHITE
                else -> ChatFormatting.GRAY
            }
            ImmersiveQuests.message(key, text).withStyle(color)
        }

    private fun describe(chapter: Chapter): MutableComponent =
        Component.empty().append(chapter.title).append(" (${chapter.id})")

    // Gray, so the chapter above stands out
    private fun describe(quest: Quest): MutableComponent =
        Component.literal("- ").append(quest.title).append(" (${quest.id})").withStyle(ChatFormatting.GRAY)
}
