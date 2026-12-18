package immersivequests.model

import net.minecraft.network.chat.Component

/** A task or a step of a quest. [id] is how commands and conversations name it. */
data class Objective(
    val id: String,
    val text: Component,
    /** Null when a data pack, another mod or a conversation ticks it. */
    val goal: Goal? = null,
    /** How many times it must be ticked or counted. */
    val count: Int = 1,
)
