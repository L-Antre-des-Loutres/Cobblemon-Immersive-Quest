package immersivequests

import net.minecraft.SharedConstants
import net.minecraft.commands.CommandSource
import net.minecraft.commands.CommandSourceStack
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FormattedText
import net.minecraft.server.Bootstrap
import net.minecraft.util.GsonHelper
import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3

object TestMinecraft {
    private val texts = javaClass.getResourceAsStream("/assets/cobblemon_immersive_quests/lang/en_us.json")!!
        .reader().use { GsonHelper.parse(it) }

    /** Starts the parts of Minecraft the tests need, with the mod's English texts. */
    fun start() {
        SharedConstants.tryDetectVersion()
        Bootstrap.bootStrap()
        Language.inject(ModLanguage)
    }

    /**
     * Someone running commands, without a world or a server: enough to check which commands they can use.
     * Minecraft accepts null there, but the mark saying so is lost in the renamed game files.
     */
    @Suppress("NULLABILITY_MISMATCH_BASED_ON_JAVA_ANNOTATIONS")
    fun commandSource(permission: Int) =
        CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, permission, "Test", Component.literal("Test"), null, null)

    private object ModLanguage : Language() {
        override fun getOrDefault(key: String, default: String) = texts.get(key)?.asString ?: default

        override fun has(key: String) = texts.has(key)

        override fun isDefaultRightToLeft() = false

        override fun getVisualOrder(text: FormattedText) = throw UnsupportedOperationException()
    }
}
