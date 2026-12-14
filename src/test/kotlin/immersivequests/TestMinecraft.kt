package immersivequests

import net.minecraft.SharedConstants
import net.minecraft.locale.Language
import net.minecraft.network.chat.FormattedText
import net.minecraft.server.Bootstrap
import net.minecraft.util.GsonHelper

object TestMinecraft {
    private val texts = javaClass.getResourceAsStream("/assets/cobblemon_immersive_quests/lang/en_us.json")!!
        .reader().use { GsonHelper.parse(it) }

    /** Starts the parts of Minecraft the tests need, with the mod's English texts. */
    fun start() {
        SharedConstants.tryDetectVersion()
        Bootstrap.bootStrap()
        Language.inject(ModLanguage)
    }

    private object ModLanguage : Language() {
        override fun getOrDefault(key: String, default: String) = texts.get(key)?.asString ?: default

        override fun has(key: String) = texts.has(key)

        override fun isDefaultRightToLeft() = false

        override fun getVisualOrder(text: FormattedText) = throw UnsupportedOperationException()
    }
}
