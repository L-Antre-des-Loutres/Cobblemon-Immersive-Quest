package immersivequests.model

/** How a quest with tasks or steps ends. */
enum class CompleteAt {
    /** As soon as every task and step is done. */
    LAST_STEP,

    /** When a conversation completes it, after checking that every task and step is done. */
    NPC,
}
