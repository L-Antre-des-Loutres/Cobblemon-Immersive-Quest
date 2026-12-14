package immersivequests.model

import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation

data class Quest(
    val id: ResourceLocation,
    val title: Component,
    val text: Component,
    val chapter: ResourceLocation,
    val order: Int,
)
