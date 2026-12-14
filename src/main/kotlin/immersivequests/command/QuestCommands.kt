package immersivequests.command

import com.mojang.brigadier.CommandDispatcher
import immersivequests.ImmersiveQuests
import immersivequests.loader.QuestManager
import immersivequests.model.QuestLibrary
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.network.chat.Component

object QuestCommands {
    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.register(
            Commands.literal("immersivequests")
                .requires { it.hasPermission(Commands.LEVEL_GAMEMASTERS) }
                .then(Commands.literal("list").executes { list(it.source) })
        )
    }

    private fun list(source: CommandSourceStack): Int {
        val library = QuestManager.library
        describe(library).forEach { line -> source.sendSuccess({ line }, false) }
        return library.quests.size
    }

    internal fun describe(library: QuestLibrary): List<Component> = buildList {
        library.chapters.forEach { chapter ->
            add(Component.empty().append(chapter.title).append(" (${chapter.id})"))
            library.questsIn(chapter.id).forEach { quest ->
                add(Component.literal("- ").append(quest.title).append(" (${quest.id})"))
            }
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
}
