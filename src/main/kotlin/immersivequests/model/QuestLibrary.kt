package immersivequests.model

import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.resources.ResourceLocation

class QuestLibrary(
    val chapters: List<Chapter>,
    val quests: List<Quest>,
    val problems: List<LoadProblem>)
{
    fun questsIn(chapter: ResourceLocation): List<Quest> = quests.filter { it.chapter == chapter }

    fun severalStoriesWarning(): MutableComponent? {
        val packs = chapters.map { it.id.namespace }.distinct().sorted()
        if (packs.size < 2) return null

        return Component.translatable("cobblemon_immersive_quests.warning.several_stories", packs.joinToString())
    }
}
