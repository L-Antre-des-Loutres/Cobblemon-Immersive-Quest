package immersivequests.loader

import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonPrimitive
import com.mojang.serialization.JsonOps
import immersivequests.model.Chapter
import immersivequests.model.LoadProblem
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentSerialization
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.GsonHelper

object QuestLoader {
    fun load(
        chapterFiles: Map<ResourceLocation, String>,
        questFiles: Map<ResourceLocation, String>,
    ): QuestLibrary {
        val problems = mutableListOf<LoadProblem>()
        val chapters = readFiles(chapterFiles, problems, ::readChapter)
            .sortedWith(compareBy({ it.order }, { it.id }))

        val loadedChapters = chapters.map { it.id }.toSet()
        val quests = readFiles(questFiles, problems) { id, json ->
            val quest = readQuest(id, json)
            if (quest.chapter !in loadedChapters) {
                val reason = if (quest.chapter in chapterFiles) "could not be loaded" else "does not exist"
                throw InvalidFileException("chapter \"${quest.chapter}\" $reason")
            }
            quest
        }.sortedWith(compareBy({ it.order }, { it.id }))

        return QuestLibrary(chapters, quests, problems)
    }

    private fun <T> readFiles(
        files: Map<ResourceLocation, String>,
        problems: MutableList<LoadProblem>,
        readFile: (ResourceLocation, JsonObject) -> T,
    ): List<T> = files.mapNotNull { (id, text) ->
        try {
            readFile(id, parse(text))
        } catch (e: InvalidFileException) {
            problems += LoadProblem(id, e.message)
            null
        }
    }

    private fun readChapter(id: ResourceLocation, json: JsonObject) =
        Chapter(id, json.text("title"), json.order())

    private fun readQuest(id: ResourceLocation, json: JsonObject) =
        Quest(id, json.text("title"), json.text("text"), json.id("chapter"), json.order())

    private fun parse(text: String): JsonObject = try {
        // Prevent invisible marks at the start of a file
        GsonHelper.parse(text.removePrefix("\uFEFF"))
    } catch (e: JsonParseException) {
        throw InvalidFileException("not valid JSON: ${e.message}")
    }

    private fun JsonObject.text(field: String): Component {
        val value = get(field) ?: throw InvalidFileException("\"$field\" is missing")
        return ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, value).result()
            .orElseThrow { InvalidFileException("\"$field\" is not valid text") }
    }

    private fun JsonObject.id(field: String): ResourceLocation {
        val value = get(field) ?: throw InvalidFileException("\"$field\" is missing")
        return (value as? JsonPrimitive)?.takeIf { it.isString }?.let { ResourceLocation.tryParse(it.asString) }
            ?: throw InvalidFileException("\"$field\" is not a valid ID")
    }

    private fun JsonObject.order(): Int {
        val value = get("order") ?: return 0
        return (value as? JsonPrimitive)?.takeIf { it.isNumber }?.asString?.toIntOrNull()
            ?: throw InvalidFileException("\"order\" must be a whole number")
    }

    private class InvalidFileException(override val message: String) : Exception(message)
}
