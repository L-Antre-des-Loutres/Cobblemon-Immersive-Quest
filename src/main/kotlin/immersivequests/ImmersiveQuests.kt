package immersivequests

import net.minecraft.resources.ResourceLocation
import org.slf4j.Logger
import org.slf4j.LoggerFactory

object ImmersiveQuests {
    const val MOD_ID = "cobblemon_immersive_quests"

    val LOGGER: Logger = LoggerFactory.getLogger(MOD_ID)

    fun id(path: String): ResourceLocation = ResourceLocation.fromNamespaceAndPath(MOD_ID, path)
}
