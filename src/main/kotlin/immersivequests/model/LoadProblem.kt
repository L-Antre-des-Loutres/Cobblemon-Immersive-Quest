package immersivequests.model

import net.minecraft.resources.ResourceLocation

data class LoadProblem(
    val file: ResourceLocation,
    val message: String
) {
    override fun toString() = "$file: $message"
}
