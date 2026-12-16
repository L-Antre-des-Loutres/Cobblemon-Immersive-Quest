package immersivequests.model

import immersivequests.ImmersiveQuests

/** How a chapter or quest appears in the list before the player unlocks it. */
enum class WhenLocked {
    TITLE,
    UNKNOWN,
    HIDDEN;

    companion object {
        /** Take the place of what the player must not know yet. */
        internal val UNKNOWN_ID = ImmersiveQuests.id("unknown")
        internal val UNKNOWN_TITLE = ImmersiveQuests.message("interface.unknown")
    }
}
