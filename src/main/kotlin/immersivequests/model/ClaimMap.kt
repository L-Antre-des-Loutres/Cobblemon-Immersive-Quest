package immersivequests.model

import java.util.UUID

/** Who claims the chunks around [center], where the player stands, for the tablet: the teams and zones there, and their chunks. */
data class ClaimMap(val center: Claim, val owners: List<Owner>) {
    /** A team or a zone, with its [chunks] of the map only. [color] is RGB, or null for none. */
    data class Owner(val id: UUID, val name: String, val color: Int?, val chunks: List<Claim>)

    companion object {
        /** How many chunks the map shows on each side of the centre. */
        const val RADIUS_X = 10
        const val RADIUS_Z = 4

        /** The chunks of the map, row by row from the north-west. */
        fun chunks(center: Claim): List<Claim> = (-RADIUS_Z..RADIUS_Z).flatMap { z ->
            (-RADIUS_X..RADIUS_X).map { x -> Claim(center.dimension, center.x + x, center.z + z) }
        }

        fun of(center: Claim, owner: (Claim) -> ClaimOwner?): ClaimMap {
            val claimed = chunks(center).mapNotNull { chunk -> owner(chunk)?.let { it to chunk } }.groupBy({ it.first }, { it.second })
            return ClaimMap(center, claimed.map { (owner, chunks) ->
                when (owner) {
                    is Team -> Owner(owner.id, owner.name, owner.color, chunks)
                    is Zone -> Owner(owner.id, owner.name, null, chunks)
                }
            })
        }
    }
}
