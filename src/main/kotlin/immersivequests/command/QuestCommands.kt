package immersivequests.command

import com.mojang.authlib.GameProfile
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.context.StringRange
import com.mojang.brigadier.suggestion.Suggestion
import com.mojang.brigadier.suggestion.Suggestions
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import immersivequests.ImmersiveQuests
import immersivequests.loader.QuestManager
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import immersivequests.storage.QuestProgress
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.commands.arguments.GameProfileArgument
import net.minecraft.commands.arguments.ResourceLocationArgument
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import java.util.concurrent.CompletableFuture

object QuestCommands {
    private const val PLAYER = "player"
    private const val QUEST = "quest"
    private const val FORCE = "force"
    private const val ALL = "all"

    // "all" is read as a quest ID, so that it can be suggested first and the quests in order
    private val ALL_ID = ResourceLocation.withDefaultNamespace(ALL)

    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.register(
            Commands.literal("immersivequests")
                .requires { it.hasPermission(Commands.LEVEL_GAMEMASTERS) }
                .then(Commands.literal("list").executes { list(it.source) })
                .then(
                    Commands.literal("complete").then(
                        playerArgument().then(
                            questArgument()
                                .executes { complete(it, force = false) }
                                .then(Commands.literal(FORCE).executes { complete(it, force = true) })
                        )
                    )
                )
                .then(Commands.literal("progress").then(playerArgument().executes(::progress)))
                .then(Commands.literal("reset").then(playerArgument().then(questArgument().executes(::reset))))
        )
    }

    // Also finds players who are offline
    private fun playerArgument() = Commands.argument(PLAYER, GameProfileArgument.gameProfile())

    private fun questArgument() = Commands.argument(QUEST, ResourceLocationArgument.id())
        .suggests { _, builder -> CompletableFuture.completedFuture(suggestQuests(QuestManager.library, builder)) }

    /** "all", then the quests in the order of the story. The builder itself would sort them alphabetically. */
    internal fun suggestQuests(library: QuestLibrary, builder: SuggestionsBuilder): Suggestions {
        val typed = builder.remainingLowerCase
        val range = StringRange.between(builder.start, builder.input.length)
        val texts = buildList {
            if (ALL.startsWith(typed)) add(ALL)
            SharedSuggestionProvider.filterResources(library.story, typed, { it.id }) { add(it.id.toString()) }
        }
        return Suggestions(range, texts.map { Suggestion(range, it) })
    }

    private fun list(source: CommandSourceStack): Int {
        val library = QuestManager.library
        describe(library).forEach { line -> source.sendSuccess({ line }, false) }
        return library.quests.size
    }

    private fun complete(context: CommandContext<CommandSourceStack>, force: Boolean): Int {
        val id = ResourceLocationArgument.getId(context, QUEST)
        val library = QuestManager.library
        if (id == ALL_ID) return completeAll(context, library)

        val quest = library.quests.find { it.id == id }
        if (quest == null) {
            context.source.sendFailure(ImmersiveQuests.message("progress.unknown_quest", id.toString()))
            return 0
        }

        return changeProgress(context, { ImmersiveQuests.message("progress.completed", it, quest.title) }) { player, progress ->
            val refusal = refusal(player.name, quest, progress.completedBy(player.id), library, force)
            if (refusal == null) progress.complete(player.id, id)
            refusal
        }
    }

    private fun completeAll(context: CommandContext<CommandSourceStack>, library: QuestLibrary): Int {
        val quests = library.story.map { it.id }
        if (quests.isEmpty()) {
            context.source.sendFailure(ImmersiveQuests.message("list.empty"))
            return 0
        }

        return changeProgress(context, { ImmersiveQuests.message("progress.completed_all", it) }) { player, progress ->
            if (progress.complete(player.id, quests)) null
            else ImmersiveQuests.message("progress.already_completed_all", player.name)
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
        return GameProfileArgument.getGameProfiles(context, PLAYER).count { player ->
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
        library: QuestLibrary,
        force: Boolean,
    ): Component? = when {
        quest.id in completed -> ImmersiveQuests.message("progress.already_completed", player, quest.title)
        !force && !library.isAvailable(quest.id, completed) -> ImmersiveQuests.message("progress.locked", player, quest.title, FORCE)
        else -> null
    }

    private fun progress(context: CommandContext<CommandSourceStack>): Int {
        val source = context.source
        val progress = QuestProgress.of(source.server)
        return GameProfileArgument.getGameProfiles(context, PLAYER).sumOf { player ->
            val completed = progress.completedBy(player.id)
            describeProgress(player.name, completed, QuestManager.library)
                .forEach { line -> source.sendSuccess({ line }, false) }
            completed.size
        }
    }

    private fun reset(context: CommandContext<CommandSourceStack>): Int {
        val id = ResourceLocationArgument.getId(context, QUEST)
        if (id == ALL_ID) {
            return changeProgress(context, { ImmersiveQuests.message("progress.reset", it) }) { player, progress ->
                if (progress.reset(player.id)) null else ImmersiveQuests.message("progress.empty", player.name)
            }
        }

        // Also works for a completed quest that is no longer in a datapack
        val title = QuestManager.library.quests.find { it.id == id }?.title ?: Component.literal(id.toString())
        return changeProgress(context, { ImmersiveQuests.message("progress.reset_quest", it, title) }) { player, progress ->
            if (progress.reset(player.id, id)) null else ImmersiveQuests.message("progress.not_completed", player.name, title)
        }
    }

    internal fun describe(library: QuestLibrary): List<Component> = buildList {
        library.chapters.forEach { chapter ->
            add(Component.empty().append(chapter.title).append(" (${chapter.id})"))
            library.questsIn(chapter.id).forEach { add(describe(it)) }
        }

        val problems = library.problems
        if (problems.isNotEmpty()) {
            val heading =
                if (problems.size == 1) ImmersiveQuests.message("list.one_problem")
                else ImmersiveQuests.message("list.several_problems", problems.size)
            add(heading.withStyle(ChatFormatting.RED))
            problems.forEach { add(it.describe().withStyle(ChatFormatting.RED)) }
        }

        library.severalStoriesWarning()?.let { add(it.withStyle(ChatFormatting.YELLOW)) }

        if (isEmpty()) add(ImmersiveQuests.message("list.empty"))
    }

    internal fun describeProgress(
        player: String,
        completed: Set<ResourceLocation>,
        library: QuestLibrary,
    ): List<Component> = buildList {
        if (completed.isEmpty()) {
            add(ImmersiveQuests.message("progress.empty", player))
            return@buildList
        }

        add(ImmersiveQuests.message("progress.heading", player))
        completed.forEach { id ->
            val quest = library.quests.find { it.id == id }
            add(quest?.let(::describe) ?: ImmersiveQuests.message("progress.not_loaded", id.toString()).withStyle(ChatFormatting.GRAY))
        }
    }

    // Gray, so the chapter or player above stands out
    private fun describe(quest: Quest): Component =
        Component.literal("- ").append(quest.title).append(" (${quest.id})").withStyle(ChatFormatting.GRAY)
}
