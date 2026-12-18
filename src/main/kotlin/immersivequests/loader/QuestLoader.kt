package immersivequests.loader

import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonPrimitive
import com.mojang.serialization.JsonOps
import immersivequests.ImmersiveQuests
import com.google.gson.JsonArray
import immersivequests.model.Chapter
import immersivequests.model.CompleteAt
import immersivequests.model.Goal
import immersivequests.model.LoadProblem
import immersivequests.model.Objective
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import immersivequests.model.WhenLocked
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentSerialization
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.GsonHelper

object QuestLoader {
    private val STORY_FIELDS = listOf("chapter", "order", "when_locked")
    private const val CAN_ABANDON = "can_abandon"
    private const val SHARED = "shared"
    private const val COMPLETE_AT = "complete_at"
    private val NAME = Regex("[a-z0-9_.-]+")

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
            if (quest.chapter != null && quest.chapter !in loadedChapters) {
                val problem = if (quest.chapter in chapterFiles) "broken_chapter" else "unknown_chapter"
                throw InvalidFileException(problem, quest.chapter.toString())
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
            problems += LoadProblem(id, e.problem)
            null
        }
    }

    private fun readChapter(id: ResourceLocation, json: JsonObject) =
        Chapter(id, json.text("title"), json.order(), json.whenLocked())

    private fun readQuest(id: ResourceLocation, json: JsonObject): Quest {
        val side = json.boolean("side_quest")
        if (side) STORY_FIELDS.find(json::has)?.let { throw InvalidFileException("not_for_side_quests", it) }
        else listOf(CAN_ABANDON, SHARED).find(json::has)?.let { throw InvalidFileException("not_for_story_quests", it) }

        val chapter = if (side) null else json.id("chapter")
        val tasks = json.objectives("tasks")
        val steps = json.objectives("steps")
        (tasks + steps).groupBy { it.id }.entries.find { it.value.size > 1 }?.let { throw InvalidFileException("duplicate_name", it.key) }
        val completeAt = json.completeAt()
        if (json.has(COMPLETE_AT) && tasks.isEmpty() && steps.isEmpty()) throw InvalidFileException("complete_at_without_steps", COMPLETE_AT)

        return Quest(
            id, json.text("title"), json.text("text"), chapter, json.order(), json.whenLocked(),
            canAbandon = json.boolean(CAN_ABANDON, default = true),
            shared = json.boolean(SHARED),
            tasks = tasks,
            steps = steps,
            completeAt = completeAt,
        )
    }

    private fun JsonObject.objectives(field: String): List<Objective> {
        val value = get(field) ?: return emptyList()
        val entries = (value as? JsonArray)?.map { it as? JsonObject } ?: throw InvalidFileException("invalid_list", field)
        return entries.map { it?.let(::readObjective) ?: throw InvalidFileException("invalid_list", field) }
    }

    private fun readObjective(json: JsonObject): Objective {
        val value = json.get("id") ?: throw InvalidFileException("missing_field", "id")
        val id = (value as? JsonPrimitive)?.takeIf { it.isString }?.asString
        // Without "/", so commands can read it as one word
        if (id == null || !NAME.matches(id)) throw InvalidFileException("invalid_name", id ?: value.toString())

        val goals = Goal.Kind.entries.filter { json.has(it.name.lowercase()) }
        if (goals.size > 1) throw InvalidFileException("several_goals", id)
        val goal = goals.singleOrNull()?.let { kind ->
            val field = kind.name.lowercase()
            val pokemon = (json.get(field) as? JsonPrimitive)?.takeIf { it.isString }?.asString?.takeIf { it.isNotBlank() }
                ?: throw InvalidFileException("invalid_goal", field)
            Goal(kind, pokemon)
        }
        return Objective(id, json.text("text"), goal, json.count())
    }

    private fun JsonObject.count(): Int {
        val value = get("count") ?: return 1
        return (value as? JsonPrimitive)?.takeIf { it.isNumber }?.asString?.toIntOrNull()?.takeIf { it >= 1 }
            ?: throw InvalidFileException("invalid_count", "count")
    }

    private fun JsonObject.completeAt(): CompleteAt {
        val value = get(COMPLETE_AT) ?: return CompleteAt.LAST_STEP
        return CompleteAt.entries.find { value == JsonPrimitive(it.name.lowercase()) }
            ?: throw InvalidFileException("invalid_complete_at", COMPLETE_AT)
    }

    private fun parse(text: String): JsonObject = try {
        // Prevent invisible marks at the start of a file
        GsonHelper.parse(text.removePrefix("\uFEFF"))
    } catch (e: JsonParseException) {
        throw InvalidFileException("invalid_json", e.message.orEmpty())
    }

    private fun JsonObject.text(field: String): Component {
        val value = get(field) ?: throw InvalidFileException("missing_field", field)
        return ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, value).result()
            .orElseThrow { InvalidFileException("invalid_text", field) }
    }

    private fun JsonObject.id(field: String): ResourceLocation {
        val value = get(field) ?: throw InvalidFileException("missing_field", field)
        return (value as? JsonPrimitive)?.takeIf { it.isString }?.let { ResourceLocation.tryParse(it.asString) }
            ?: throw InvalidFileException("invalid_id", field)
    }

    private fun JsonObject.boolean(field: String, default: Boolean = false): Boolean {
        val value = get(field) ?: return default
        return (value as? JsonPrimitive)?.takeIf { it.isBoolean }?.asBoolean
            ?: throw InvalidFileException("invalid_boolean", field)
    }

    private fun JsonObject.order(): Int {
        val value = get("order") ?: return 0
        return (value as? JsonPrimitive)?.takeIf { it.isNumber }?.asString?.toIntOrNull()
            ?: throw InvalidFileException("invalid_number", "order")
    }

    private fun JsonObject.whenLocked(): WhenLocked {
        val value = get("when_locked") ?: return WhenLocked.HIDDEN
        return WhenLocked.entries.find { value == JsonPrimitive(it.name.lowercase()) }
            ?: throw InvalidFileException("invalid_when_locked", "when_locked")
    }

    private class InvalidFileException(key: String, value: String) : Exception(key) {
        val problem = ImmersiveQuests.message("problem.$key", value)
    }
}
