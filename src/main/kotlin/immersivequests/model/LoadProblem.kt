package immersivequests.model

import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.resources.ResourceLocation

data class LoadProblem(
    val file: ResourceLocation,
    val message: Component
) {
    fun describe(): MutableComponent = Component.literal("$file: ").append(message)

    override fun toString(): String = describe().string
}
