package immersivequests.model

import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation

data class Chapter(
    val id: ResourceLocation,
    val title: Component,
    val order: Int,
    val whenLocked: WhenLocked = WhenLocked.HIDDEN,
    val locked: Boolean = false,
) {
    /** What a player sees before unlocking it, or null if nothing. */
    fun lock(): Chapter? = when (whenLocked) {
        WhenLocked.TITLE -> copy(locked = true)
        WhenLocked.UNKNOWN -> copy(id = WhenLocked.UNKNOWN_ID, title = WhenLocked.UNKNOWN_TITLE, locked = true)
        WhenLocked.HIDDEN -> null
    }
}
