package immersivequests.model

import net.minecraft.core.BlockPos
import net.minecraft.core.SectionPos
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.level.Level

/** A chunk a team protects, in a [dimension] such as `minecraft:overworld`. [x] and [z] are chunk positions: block positions divided by 16. */
data class Claim(val dimension: ResourceLocation, val x: Int, val z: Int) {
    /** The block at the chunk's north-west corner. */
    val blockX: Int get() = SectionPos.sectionToBlockCoord(x)
    val blockZ: Int get() = SectionPos.sectionToBlockCoord(z)

    companion object {
        /** The chunk this block is in. */
        fun at(level: Level, pos: BlockPos) =
            Claim(level.dimension().location(), SectionPos.blockToSectionCoord(pos.x), SectionPos.blockToSectionCoord(pos.z))
    }
}
