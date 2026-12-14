package immersivequests.model

import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation

data class Chapter(
    val id: ResourceLocation,
    val title: Component,
    val order: Int
)
