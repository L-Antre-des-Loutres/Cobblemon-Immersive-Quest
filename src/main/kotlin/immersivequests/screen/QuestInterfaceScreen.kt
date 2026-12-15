package immersivequests.screen

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.systems.RenderSystem
import immersivequests.ImmersiveQuests
import immersivequests.model.QuestLibrary
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import kotlin.math.sign

class QuestInterfaceScreen(private val library: QuestLibrary) : Screen(ImmersiveQuests.message("interface.title")) {
    private var chapter = library.chapters.firstOrNull()
    private var quest = chapter?.let { library.questsIn(it.id).firstOrNull() }
    private val quests get() = chapter?.let { library.questsIn(it.id) }.orEmpty()

    // How far each column is scrolled, in pixels
    private var chapterScroll = 0
    private var questScroll = 0
    private var textScroll = 0

    // Drawn by render, so they can be cut off at the edges of their column
    private val rows = mutableListOf<QuestRow>()

    // Centred on the screen inside the border, so a wide border can be cut off at the sides
    private val left get() = (width - SCREEN_WIDTH) / 2 - SCREEN_X
    private val top get() = (height - HEIGHT) / 2

    override fun init() {
        rows.clear()
        library.chapters.forEachIndexed { index, entry ->
            addRow(CHAPTERS, index, chapterScroll, entry.title, entry == chapter) {
                chapter = entry
                quest = library.questsIn(entry.id).firstOrNull()
                questScroll = 0
                textScroll = 0
            }
        }

        quests.forEachIndexed { index, entry ->
            addRow(QUESTS, index, questScroll, entry.title, entry == quest) {
                quest = entry
                textScroll = 0
            }
        }
    }

    private fun addRow(column: Column, index: Int, scroll: Int, title: Component, selected: Boolean, select: () -> Unit) {
        val y = top + COLUMN_TOP + index * QuestRow.HEIGHT - scroll
        rows += addWidget(QuestRow(left + column.x, y, column.width, title, selected) {
            select()
            rebuildWidgets()
        })
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (!inColumns(mouseY)) return false
        val x = mouseX - left
        // One step per wheel notch, also for touchpads that send small amounts
        val direction = -scrollY.sign.toInt()
        // The last line can scroll up to the top of its column
        when {
            CHAPTERS.contains(x) ->
                chapterScroll = (chapterScroll + direction * QuestRow.HEIGHT).coerceIn(0, maxOf(0, library.chapters.size - 1) * QuestRow.HEIGHT)
            QUESTS.contains(x) ->
                questScroll = (questScroll + direction * QuestRow.HEIGHT).coerceIn(0, maxOf(0, quests.size - 1) * QuestRow.HEIGHT)
            DETAILS.contains(x) ->
                textScroll = (textScroll + direction * TEXT_STEP).coerceIn(0, maxOf(0, detailsHeight() - font.lineHeight))
            else -> return false
        }
        rebuildWidgets()
        return true
    }

    // Rows cut off at the top or bottom of a column cannot be clicked there
    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int) =
        inColumns(mouseY) && super.mouseClicked(mouseX, mouseY, button)

    private fun inColumns(mouseY: Double) = mouseY - top in COLUMN_TOP.toDouble()..(COLUMN_TOP + COLUMN_HEIGHT).toDouble()

    override fun renderBackground(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        graphics.image(SCREEN_IMAGE)
        graphics.box(SCREEN_X, HEADER_Y, SCREEN_WIDTH, HEADER_HEIGHT, HEADER)
        listOf(CHAPTERS, QUESTS, DETAILS).forEach {
            graphics.box(it.x, COLUMN_TOP, it.width, COLUMN_HEIGHT, PANEL)
        }
        graphics.image(BORDER)
    }

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        super.render(graphics, mouseX, mouseY, delta)

        graphics.enableScissor(left + SCREEN_X, top + COLUMN_TOP, left + SCREEN_X + SCREEN_WIDTH, top + COLUMN_TOP + COLUMN_HEIGHT)
        rows.forEach { it.render(graphics, mouseX, mouseY, delta) }
        graphics.disableScissor()

        graphics.drawString(font, title, left + CHAPTERS.x, top + TITLE_Y, TEXT)
        chapter?.let { graphics.drawString(font, it.title, left + QUESTS.x, top + TITLE_Y, TEXT) }

        val x = left + DETAILS.x + PADDING
        val y = top + COLUMN_TOP + PADDING
        val shown = quest
        if (shown == null) {
            graphics.drawWordWrap(font, ImmersiveQuests.message("interface.no_quests"), x, y, TEXT_WIDTH, FADED_TEXT)
            return
        }

        graphics.enableScissor(x, y, x + TEXT_WIDTH, top + COLUMN_TOP + COLUMN_HEIGHT - PADDING)
        val title = shown.title.copy().withStyle { it.withBold(true) }
        val titleHeight = font.wordWrapHeight(title, TEXT_WIDTH)
        graphics.drawWordWrap(font, title, x, y - textScroll, TEXT_WIDTH, TEXT)
        graphics.drawWordWrap(font, shown.text, x, y - textScroll + titleHeight + PADDING, TEXT_WIDTH, TEXT)
        graphics.disableScissor()
    }

    private fun detailsHeight(): Int {
        val shown = quest ?: return 0
        val title = shown.title.copy().withStyle { it.withBold(true) }
        return font.wordWrapHeight(title, TEXT_WIDTH) + PADDING + font.wordWrapHeight(shown.text, TEXT_WIDTH)
    }

    private fun GuiGraphics.image(texture: ResourceLocation) {
        // Needed for partly see-through pixels
        RenderSystem.enableBlend()
        blit(texture, left, top, 0f, 0f, WIDTH, HEIGHT, WIDTH, HEIGHT)
        RenderSystem.disableBlend()
    }

    private fun GuiGraphics.box(x: Int, y: Int, width: Int, height: Int, color: Int) =
        fill(left + x, top + y, left + x + width, top + y + height, color)

    override fun keyPressed(key: Int, scanCode: Int, modifiers: Int): Boolean {
        val inventory = Minecraft.getInstance().options.keyInventory
        if (OPEN_KEY.matches(key, scanCode) || inventory.matches(key, scanCode)) {
            onClose()
            return true
        }
        return super.keyPressed(key, scanCode, modifiers)
    }

    override fun added() = playSound("open")

    override fun onClose() {
        playSound("close")
        super.onClose()
    }

    private fun playSound(name: String) = Minecraft.getInstance().soundManager.play(pokedexSound(name))

    override fun isPauseScreen() = false

    private class Column(val x: Int, val width: Int) {
        fun contains(screenX: Double) = screenX >= x && screenX < x + width
    }

    companion object {
        val OPEN_KEY = KeyMapping(
            "${ImmersiveQuests.MOD_ID}.key.open_interface",
            InputConstants.KEY_J,
            "${ImmersiveQuests.MOD_ID}.key.category",
        )

        private val BORDER = ImmersiveQuests.id("textures/gui/quest_interface_border.png")
        private val SCREEN_IMAGE = ImmersiveQuests.id("textures/gui/quest_interface_screen.png")

        private const val WIDTH = 544
        private const val HEIGHT = 224
        private const val SCREEN_X = 87
        private const val SCREEN_WIDTH = 370
        private const val HEADER_Y = 19
        private const val HEADER_HEIGHT = 15
        private const val TITLE_Y = 23
        private const val COLUMN_TOP = 37
        private const val COLUMN_HEIGHT = 169
        private const val PADDING = 5

        private val CHAPTERS = Column(91, 80)
        private val QUESTS = Column(175, 106)
        private val DETAILS = Column(285, 168)
        private val TEXT_WIDTH = DETAILS.width - 2 * PADDING
        private const val TEXT_STEP = 18

        private const val HEADER = 0xFF2F87A3.toInt()
        private const val PANEL = 0xFF27647C.toInt()
        private const val TEXT = 0xFFFFFFFF.toInt()
        private const val FADED_TEXT = 0xFFB5D3DC.toInt()

        internal fun pokedexSound(name: String): SimpleSoundInstance {
            val id = ResourceLocation.fromNamespaceAndPath("cobblemon", "item.pokedex.$name")
            return SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(id), 1f)
        }
    }
}
