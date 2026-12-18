package immersivequests.model

import immersivequests.ImmersiveQuests
import net.minecraft.core.SectionPos
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation

/** Where a team's base is, placed by its leader: the block they stood in, in a [dimension] such as `minecraft:overworld`. */
data class Base(val dimension: ResourceLocation, val x: Int, val y: Int, val z: Int) {
    /** The chunk the base is in. */
    val chunk: Claim get() = Claim(dimension, SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))

    /** Like "minecraft:overworld 120, 64, -35". */
    fun describe(): Component = ImmersiveQuests.message("team.base_position", dimension.toString(), x, y, z)
}
