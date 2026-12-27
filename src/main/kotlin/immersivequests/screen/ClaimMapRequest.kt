package immersivequests.screen

import immersivequests.fabric.ImmersiveQuestsFabricClient
import immersivequests.model.Claim
import net.minecraft.client.Minecraft

/** Asks the server for the map of the claims when what it shows can have changed. One for each section with a map. */
class ClaimMapRequest {
    private var asked: Any? = null

    /** The next [update] asks again. */
    fun forget() {
        asked = null
    }

    /** To call every frame, with what the map depends on, such as where the player stands. */
    fun update(shown: Any) {
        if (shown == asked) return
        asked = shown
        ImmersiveQuestsFabricClient.requestClaimMap()
    }
}

/** The chunk the player stands in, or null out of a world. */
internal fun playerChunk(): Claim? = Minecraft.getInstance().player?.let { Claim.at(it.level(), it.blockPosition()) }
