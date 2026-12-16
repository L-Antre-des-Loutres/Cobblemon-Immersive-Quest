package immersivequests.loader

import immersivequests.ImmersiveQuests
import immersivequests.model.LoadProblem
import immersivequests.model.QuestLibrary
import immersivequests.script.DialogueCheck
import net.minecraft.resources.FileToIdConverter
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import java.io.IOException

object QuestManager {
    private val CHAPTER_FILES = FileToIdConverter.json("${ImmersiveQuests.MOD_ID}/chapters")
    private val QUEST_FILES = FileToIdConverter.json("${ImmersiveQuests.MOD_ID}/quests")
    private val DIALOGUE_FILES = FileToIdConverter.json("dialogues")

    @Volatile
    var library = QuestLibrary(emptyList(), emptyList(), emptyList())
        private set

    fun reload(resources: ResourceManager) {
        val unreadable = mutableListOf<LoadProblem>()
        val loaded = QuestLoader.load(
            readTexts(resources, CHAPTER_FILES, unreadable),
            readTexts(resources, QUEST_FILES, unreadable),
        )
        val dialogueProblems = DialogueCheck.findProblems(readTexts(resources, DIALOGUE_FILES, unreadable), loaded.quests)
        library = QuestLibrary(loaded.chapters, loaded.quests, unreadable + loaded.problems + dialogueProblems)

        library.problems.forEach { ImmersiveQuests.LOGGER.error(it.toString()) }
        library.severalStoriesWarning()?.let { ImmersiveQuests.LOGGER.warn(it.string) }
        ImmersiveQuests.LOGGER.info("Loaded {} chapters and {} quests", library.chapters.size, library.quests.size)
    }

    private fun readTexts(
        resources: ResourceManager,
        files: FileToIdConverter,
        unreadable: MutableList<LoadProblem>,
    ): Map<ResourceLocation, String> = buildMap {
        files.listMatchingResources(resources).forEach { (path, resource) ->
            val id = files.fileToId(path)
            try {
                put(id, resource.openAsReader().use { it.readText() })
            } catch (e: IOException) {
                unreadable += LoadProblem(id, ImmersiveQuests.message("problem.unreadable_file", e.message.orEmpty()))
            }
        }
    }
}
