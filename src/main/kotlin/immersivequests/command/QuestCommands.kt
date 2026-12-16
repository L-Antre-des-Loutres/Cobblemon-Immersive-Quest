package immersivequests.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.context.CommandContext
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

object QuestCommands {
    private const val PLAYER = "player"
    private const val QUEST = "quest"
    private const val FORCE = "force"

    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.register(
            Commands.literal("immersivequests")
                .requires { it.hasPermission(Commands.LEVEL_GAMEMASTERS) }
                .then(Commands.literal("list").executes { list(it.source) })
                .then(
                    Commands.literal("complete").then(
                        playerArgument().then(
                            Commands.argument(QUEST, ResourceLocationArgument.id())
                                .suggests { _, builder ->
                                    SharedSuggestionProvider.suggestResource(QuestManager.library.quests.map { it.id }, builder)
                                }
                                .executes { complete(it, force = false) }
                                .then(Commands.literal(FORCE).executes { complete(it, force = true) })
                        )
                    )
                )
                .then(Commands.literal("progress").then(playerArgument().executes(::progress)))
                .then(Commands.literal("reset").then(playerArgument().executes(::reset)))
        )
    }

    // Also finds players who are offline
    private fun playerArgument() = Commands.argument(PLAYER, GameProfileArgument.gameProfile())

    private fun list(source: CommandSourceStack): Int {
        val library = QuestManager.library
        describe(library).forEach { line -> source.sendSuccess({ line }, false) }
        return library.quests.size
    }

    private fun complete(context: CommandContext<CommandSourceStack>, force: Boolean): Int {
        val source = context.source
        val id = ResourceLocationArgument.getId(context, QUEST)
        val library = QuestManager.library
        val quest = library.quests.find { it.id == id }
        if (quest == null) {
            source.sendFailure(ImmersiveQuests.message("progress.unknown_quest", id.toString()))
            return 0
        }

        val progress = QuestProgress.of(source.server)
        return GameProfileArgument.getGameProfiles(context, PLAYER).count { player ->
            val refusal = refusal(player.name, quest, progress.completedBy(player.id), library, force)
            if (refusal == null) {
                progress.complete(player.id, id)
                source.sendSuccess({ ImmersiveQuests.message("progress.completed", player.name, quest.title) }, true)
            } else source.sendFailure(refusal)
            refusal == null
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
        val source = context.source
        val progress = QuestProgress.of(source.server)
        return GameProfileArgument.getGameProfiles(context, PLAYER).count { player ->
            val changed = progress.reset(player.id)
            if (changed) source.sendSuccess({ ImmersiveQuests.message("progress.reset", player.name) }, true)
            else source.sendFailure(ImmersiveQuests.message("progress.empty", player.name))
            changed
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
            add(quest?.let(::describe) ?: ImmersiveQuests.message("progress.not_loaded", id.toString()))
        }
    }

    private fun describe(quest: Quest): Component =
        Component.literal("- ").append(quest.title).append(" (${quest.id})")
}
