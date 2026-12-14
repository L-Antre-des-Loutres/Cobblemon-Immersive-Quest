package immersivequests.model

import net.minecraft.resources.ResourceLocation

class QuestLibrary(
    val chapters: List<Chapter>,
    val quests: List<Quest>,
    val problems: List<LoadProblem>)
{
    fun questsIn(chapter: ResourceLocation): List<Quest> = quests.filter { it.chapter == chapter }
}
