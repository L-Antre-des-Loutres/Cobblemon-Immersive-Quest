package immersivequests.screen

import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.systems.RenderSystem
import immersivequests.ImmersiveQuests
import immersivequests.model.Emblem
import immersivequests.model.TeamInfo
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.PlayerFaceRenderer
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.client.resources.DefaultPlayerSkin
import net.minecraft.client.resources.PlayerSkin
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.FastColor
import net.minecraft.world.level.block.entity.SkullBlockEntity
import java.util.UUID

/** What stands for a team in the tablet: the emblem its leader drew, or else the leader's head. */
object TeamIcon {
    /** The emblem each team had when its texture was made, by team. */
    private val emblems = mutableMapOf<UUID, Emblem>()

    /** Draws it as a square of [size] pixels: a multiple of [Emblem.SIZE], so every pixel of the emblem shows and has the same size. */
    fun draw(graphics: GuiGraphics, team: TeamInfo, x: Int, y: Int, size: Int) {
        val emblem = team.emblem ?: return drawHead(graphics, team.leader, x, y, size)
        // Needed for the fade-in
        RenderSystem.enableBlend()
        graphics.blit(texture(team.id, emblem), x, y, size, size, 0f, 0f, Emblem.SIZE, Emblem.SIZE, Emblem.SIZE, Emblem.SIZE)
        RenderSystem.disableBlend()
    }

    /** Draws the head of a player as a square of [size] pixels, a multiple of 8. */
    fun drawHead(graphics: GuiGraphics, player: UUID, x: Int, y: Int, size: Int) {
        RenderSystem.enableBlend()
        PlayerFaceRenderer.draw(graphics, skin(player), x, y, size)
        RenderSystem.disableBlend()
    }

    /** Of a player who is offline too: the game looks it up once, and shows a default one meanwhile. */
    private fun skin(player: UUID): PlayerSkin {
        val client = Minecraft.getInstance()
        client.connection?.getPlayerInfo(player)?.let { return it.skin }
        val profile = SkullBlockEntity.fetchGameProfile(player).getNow(null)?.orElse(null) ?: return DefaultPlayerSkin.get(player)
        return client.skinManager.getInsecureSkin(profile)
    }

    // One texture per team, made again when the emblem changes: the game then frees the old one
    private fun texture(team: UUID, emblem: Emblem): ResourceLocation {
        val id = ImmersiveQuests.id("emblem/$team")
        if (emblems[team] != emblem) {
            val image = NativeImage(Emblem.SIZE, Emblem.SIZE, false)
            for (y in 0 until Emblem.SIZE) for (x in 0 until Emblem.SIZE) image.setPixelRGBA(x, y, FastColor.ABGR32.fromArgb32(emblem.pixel(x, y)))
            Minecraft.getInstance().textureManager.register(id, DynamicTexture(image))
            emblems[team] = emblem
        }
        return id
    }
}
