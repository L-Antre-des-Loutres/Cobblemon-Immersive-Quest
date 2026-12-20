package immersivequests.model

import immersivequests.ImmersiveQuests
import net.minecraft.network.chat.MutableComponent

/**
 * What a team can let players outside it do in its claims. Breaking and placing blocks is never allowed.
 * [key] is its name in commands, saves and the network.
 */
enum class ClaimSetting(val key: String) {
    /** Doors, trapdoors and fence gates. */
    DOORS("doors"),
    /** Buttons, levers, pressure plates and tripwires. */
    CONTROLS("controls"),
    /** Chests, barrels, shulker boxes, furnaces, hoppers and every other block that holds items, ender chests included. */
    CONTAINERS("containers"),
    /** Crafting tables, anvils, enchanting tables, grindstones, stonecutters, looms, smithing and cartography tables. */
    WORKSTATIONS("workstations"),
    /** Cobblemon's PCs and healing machines. */
    COBBLEMON("cobblemon"),
    /** Hitting animals and fish, or using them: shearing, milking, riding, leashing. */
    ANIMALS("animals");

    fun displayName(): MutableComponent = ImmersiveQuests.message("team.claim_setting.$key")

    companion object {
        /** Null if no setting has this name. */
        fun of(key: String): ClaimSetting? = entries.firstOrNull { it.key == key }
    }
}
