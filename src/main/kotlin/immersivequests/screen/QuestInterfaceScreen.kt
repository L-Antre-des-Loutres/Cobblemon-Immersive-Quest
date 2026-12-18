package immersivequests.screen

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.systems.RenderSystem
import immersivequests.ImmersiveQuests
import immersivequests.model.ObjectiveState
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import net.minecraft.Util
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import kotlin.math.pow
import kotlin.math.sign

class QuestInterfaceScreen(
    private var library: QuestLibrary,
    private var completed: Set<ResourceLocation>,
    /** The player's counts in tasks and steps, by quest then by name. */
    private var counts: Map<ResourceLocation, Map<String, Int>>,
    /** Asks the server, which sends the quests again once it is done. */
    private val abandon: (ResourceLocation) -> Unit,
) : Screen(ImmersiveQuests.message("interface.title")) {
    private var tab = Tab.STORY

    // Opens on the active quest, or on the last one when the story is finished
    private var quest = library.activeQuest(completed) ?: library.story.lastOrNull()
    private var chapter = library.chapters.find { it.id == quest?.chapter } ?: library.chapters.firstOrNull()
    private val quests get() = chapter?.let { library.questsIn(it.id) }.orEmpty()

    // The server sends the newest accepted quest first
    private var sideQuest = library.sideQuests.firstOrNull()
    private val shown get() = if (tab == Tab.STORY) quest else sideQuest

    // After a first click on the abandon button
    private var confirming = false
    private val canAbandon get() = tab == Tab.SIDE && sideQuest?.let { quest ->
        // The player only receives side quests they accepted or completed
        library.isAbandonable(quest.id, library.sideQuests.map { it.id }.filter { it !in completed }.toSet())
    } == true

    // How far each column is scrolled, in pixels
    private var chapterScroll = scrollTo(library.chapters.indexOf(chapter), library.chapters.size)
    private var questScroll = scrollTo(quests.indexOf(quest), quests.size)
    private var textScroll = 0
    private var sideScroll = 0
    private var sideTextScroll = 0

    // Drawn by render, so they can fade in
    private val buttons = mutableListOf<AbstractButton>()

    private var openedAt = 0L

    // Centred on the screen inside the border, so a wide border can be cut off at the sides
    private val left get() = (width - SCREEN_WIDTH) / 2 - SCREEN_X
    private val top get() = (height - HEIGHT) / 2

    private val textWidth get() = tab.details.width - 2 * PADDING
    // Leaves room for the abandon button between the title and its icon
    private val titleWidth get() = textWidth - ICON_WIDTH - PADDING - if (canAbandon) AbandonButton.maxWidth() + PADDING else 0

    // On the line of the title, left of its icon and centred on it, scrolling with them
    private val abandonRight get() = left + tab.details.x + PADDING + textWidth - ICON_WIDTH - PADDING
    private val abandonTop get() = top + COLUMN_TOP + PADDING - ICON_RISE - 1 - sideTextScroll

    override fun init() {
        buttons.clear()
        Tab.entries.forEachIndexed { index, entry ->
            buttons += addWidget(QuestTab(left + CHAPTERS.x + index * QuestTab.WIDTH, top + TABS_Y, entry.title, entry == tab) {
                tab = entry
                confirming = false
                rebuildWidgets()
            })
        }
        if (tab == Tab.STORY) addStoryRows() else addSideRows()
        if (canAbandon) addAbandonButton()
        addMenuButtons()
    }

    // Placed where the images of the tabs draw them
    private fun addMenuButtons() {
        buttons += addWidget(MenuButton(left + QUESTS_BUTTON_X, top + MENU_Y, MENU_WIDTH, MENU_HEIGHT, menuLabel("quests")))
        buttons += addWidget(MenuButton(left + TEAMS_BUTTON_X, top + MENU_Y, MENU_WIDTH, MENU_HEIGHT, menuLabel("teams")))
        buttons += addWidget(
            MenuButton(left + SETTINGS_X, top + MENU_Y, SETTINGS_SIZE, SETTINGS_SIZE, menuLabel("settings"), tooltip = true),
        )
    }

    private fun menuLabel(name: String) = ImmersiveQuests.message("interface.menu_$name")

    private fun addAbandonButton() {
        val button = AbandonButton(abandonRight, abandonTop, confirming) {
            val quest = sideQuest
            if (confirming && quest != null) abandon(quest.id)
            confirming = !confirming
            rebuildWidgets()
        }
        // One step of scrolling takes the whole line of the title out of view, and the button with it
        button.visible = sideTextScroll == 0
        buttons += addWidget(button)
    }

    /** New quests or progress from the server while the screen is open. What was selected stays selected if it is still there. */
    fun update(library: QuestLibrary, completed: Set<ResourceLocation>, counts: Map<ResourceLocation, Map<String, Int>>) {
        this.library = library
        this.completed = completed
        this.counts = counts
        quest = library.quests.find { it.id == quest?.id } ?: library.activeQuest(completed) ?: library.story.lastOrNull()
        chapter = library.chapters.find { it.id == chapter?.id } ?: library.chapters.find { it.id == quest?.chapter } ?: library.chapters.firstOrNull()
        val stillThere = library.sideQuests.find { it.id == sideQuest?.id }
        if (stillThere == null) sideTextScroll = 0
        sideQuest = stillThere ?: library.sideQuests.firstOrNull()
        sideScroll = sideScroll.coerceAtMost(maxOf(0, library.sideQuests.size - 2) * QuestRow.HEIGHT)
        confirming = false
        rebuildWidgets()
    }

    private fun addStoryRows() {
        library.chapters.forEachIndexed { index, entry ->
            val done = library.isChapterCompleted(entry.id, completed)
            addRow(CHAPTERS, index, library.chapters.size, chapterScroll, entry.title, entry == chapter, entry.locked, done) {
                chapter = entry
                quest = library.activeQuestIn(entry.id, completed) ?: quests.firstOrNull()
                questScroll = scrollTo(quests.indexOf(quest), quests.size)
                textScroll = 0
            }
        }

        quests.forEachIndexed { index, entry ->
            val done = entry.id in completed
            addRow(QUESTS, index, quests.size, questScroll, entry.title, entry == quest, entry.locked, done, checkmark = done) {
                quest = entry
                textScroll = 0
            }
        }
    }

    private fun addSideRows() {
        val sideQuests = library.sideQuests
        sideQuests.forEachIndexed { index, entry ->
            addRow(CHAPTERS, index, sideQuests.size, sideScroll, entry.title, entry == sideQuest, entry.locked, entry.id in completed) {
                sideQuest = entry
                sideTextScroll = 0
                confirming = false
            }
        }
    }

    private fun addRow(
        column: Column,
        index: Int,
        count: Int,
        scroll: Int,
        title: Component,
        selected: Boolean,
        locked: Boolean,
        completed: Boolean = false,
        checkmark: Boolean = false,
        select: () -> Unit,
    ) {
        val y = index * QuestRow.HEIGHT - scroll
        val row = QuestRow(left + column.x, top + COLUMN_TOP + y, column.width, column.list, title, selected, completed, checkmark) {
            select()
            rebuildWidgets()
        }
        row.active = !locked
        // Rows scrolled out of their column or behind an arrow are neither drawn nor clickable
        val first = if (scroll > 0) QuestRow.HEIGHT else 0
        val last = if (continuesBelow(count, scroll)) LAST_ROW - QuestRow.HEIGHT else LAST_ROW
        row.visible = y in first..last
        buttons += addWidget(row)
    }

    private fun continuesBelow(count: Int, scroll: Int) = (count - 1) * QuestRow.HEIGHT - scroll > LAST_ROW

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (!inColumns(mouseY)) return false
        val x = mouseX - left
        // One step per wheel notch, also for touchpads that send small amounts
        val direction = -scrollY.sign.toInt()
        when {
            tab == Tab.SIDE && CHAPTERS.contains(x) -> sideScroll = scrollList(sideScroll, direction, library.sideQuests.size)
            tab == Tab.SIDE && tab.details.contains(x) -> sideTextScroll = scrollText(sideTextScroll, direction)
            tab == Tab.SIDE -> return false
            CHAPTERS.contains(x) -> chapterScroll = scrollList(chapterScroll, direction, library.chapters.size)
            QUESTS.contains(x) -> questScroll = scrollList(questScroll, direction, quests.size)
            tab.details.contains(x) -> textScroll = scrollText(textScroll, direction)
            else -> return false
        }
        rebuildWidgets()
        return true
    }

    // The last line can scroll up to the top of its column, below the arrow
    private fun scrollList(scroll: Int, direction: Int, count: Int) =
        (scroll + direction * QuestRow.HEIGHT).coerceIn(0, maxOf(0, count - 2) * QuestRow.HEIGHT)

    private fun scrollText(scroll: Int, direction: Int) =
        (scroll + direction * TEXT_STEP).coerceIn(0, maxOf(0, detailsHeight() - font.lineHeight))

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int) =
        isOpen() && super.mouseClicked(mouseX, mouseY, button)

    private fun inColumns(mouseY: Double) = mouseY - top in COLUMN_TOP.toDouble()..(COLUMN_TOP + COLUMN_HEIGHT).toDouble()

    // From 0 (closed) to 1 (open), slowing down at the end
    private fun openness(): Float {
        val time = ((Util.getMillis() - openedAt) / OPENING_MILLIS.toFloat()).coerceIn(0f, 1f)
        return 1 - (1 - time).pow(3)
    }

    private fun isOpen() = openness() >= 1f

    // From 0 to 1 once the border is open: the screen and its information fade in
    private fun fadeIn() = ((Util.getMillis() - openedAt - OPENING_MILLIS) / FADE_MILLIS.toFloat()).coerceIn(0f, 1f)

    private inline fun faded(draw: () -> Unit) {
        RenderSystem.setShaderColor(1f, 1f, 1f, fadeIn())
        draw()
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f)
    }

    // The two halves slide apart from the middle while the edge and notch stretch between them
    private fun GuiGraphics.renderBorder() {
        val open = openness()
        val offset = ((1 - open) * CLOSED_OFFSET).toInt()
        val gapStart = GAP_START + offset
        val gapWidth = GAP_END - GAP_START - 2 * offset
        image(EDGES, EDGE_X, 2, gapStart, gapWidth)

        val notchWidth = NOTCH_CLOSED + ((NOTCH_OPEN - NOTCH_CLOSED) * open).toInt()
        val notchStart = NOTCH_MIDDLE - notchWidth / 2
        notch(0, NOTCH_END_WIDTH, notchStart, NOTCH_END_WIDTH)
        notch(NOTCH_END_WIDTH, NOTCH_MIDDLE_WIDTH, notchStart + NOTCH_END_WIDTH, notchWidth - 2 * NOTCH_END_WIDTH)
        notch(NOTCH_END_WIDTH + NOTCH_MIDDLE_WIDTH, NOTCH_END_WIDTH, notchStart + notchWidth - NOTCH_END_WIDTH, NOTCH_END_WIDTH)

        image(HANDLE_PART, 0, WIDTH, offset, WIDTH)
        image(RIGHT_PART, 0, WIDTH, -offset, WIDTH)
    }

    override fun renderBackground(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        if (isOpen()) faded {
            graphics.image(BACKGROUND)
            graphics.image(tab.texture)
        }
        graphics.renderBorder()
    }

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        super.render(graphics, mouseX, mouseY, delta)
        if (!isOpen()) return

        faded {
            buttons.forEach { it.render(graphics, mouseX, mouseY, delta) }
            if (tab == Tab.STORY) {
                graphics.scrollArrows(CHAPTERS, library.chapters.size, chapterScroll)
                graphics.scrollArrows(QUESTS, quests.size, questScroll)
            } else {
                graphics.scrollArrows(CHAPTERS, library.sideQuests.size, sideScroll)
            }

            graphics.drawCenteredString(font, title, width / 2, top + TITLE_Y, TEXT)
            renderDetails(graphics)
        }
    }

    // Takes the place of the first or last row when the list continues there
    private fun GuiGraphics.scrollArrows(column: Column, count: Int, scroll: Int) {
        if (scroll > 0) scrollArrow(column, "up", 0)
        if (continuesBelow(count, scroll)) scrollArrow(column, "down", LAST_ROW)
    }

    private fun GuiGraphics.scrollArrow(column: Column, direction: String, y: Int) {
        val texture = ImmersiveQuests.id("textures/gui/tablet_quest_menu/row_scroll_${direction}_${column.list}.png")
        // Skips the sides of the image, which would cover the rounded corners of the panel
        val width = column.width - 2 * PADDING
        RenderSystem.enableBlend()
        blit(texture, left + column.x + PADDING, top + COLUMN_TOP + y, PADDING.toFloat(), 0f, width, QuestRow.HEIGHT, column.width, QuestRow.HEIGHT)
        RenderSystem.disableBlend()
    }

    private fun renderDetails(graphics: GuiGraphics) {
        val x = left + tab.details.x + PADDING
        val y = top + COLUMN_TOP + PADDING
        val shown = shown
        if (shown == null) {
            val message = ImmersiveQuests.message(if (tab == Tab.STORY) "interface.no_quests" else "interface.no_side_quests")
            graphics.drawWordWrap(font, message, x, y, textWidth, FADED_TEXT)
            return
        }

        val scroll = if (tab == Tab.STORY) textScroll else sideTextScroll
        val title = shown.title.copy().withStyle { it.withBold(true) }
        val titleHeight = font.wordWrapHeight(title, titleWidth)
        // Starts at the top of the icon, which is higher than the title
        graphics.enableScissor(x, y - ICON_RISE, x + textWidth, top + COLUMN_TOP + COLUMN_HEIGHT - PADDING)
        graphics.drawWordWrap(font, title, x, y - scroll, titleWidth, TEXT)
        graphics.drawIcon(if (shown.id in completed) CHECKMARK else PENDING, x + textWidth - ICON_WIDTH, y - scroll - ICON_RISE)
        val textY = y - scroll + titleHeight + PADDING
        graphics.drawWordWrap(font, shown.text, x, textY, textWidth, TEXT)
        objectives(shown, x, textY + font.wordWrapHeight(shown.text, textWidth), graphics)
        graphics.disableScissor()
    }

    private fun detailsHeight(): Int {
        val shown = shown ?: return 0
        val title = shown.title.copy().withStyle { it.withBold(true) }
        val height = font.wordWrapHeight(title, titleWidth) + PADDING + font.wordWrapHeight(shown.text, textWidth)
        return height + objectives(shown, 0, 0, null)
    }

    /** Draws the tasks, then the steps, below the story, if [graphics] is given. Returns how much room they take. */
    private fun objectives(quest: Quest, x: Int, y: Int, graphics: GuiGraphics?): Int {
        if (quest.objectives.isEmpty()) return 0
        val questCounts = counts[quest.id].orEmpty()
        val questCompleted = quest.id in completed
        val width = textWidth - ICON_WIDTH - PADDING
        var lineY = y + PADDING
        quest.objectives.forEachIndexed { index, objective ->
            val state = quest.stateOf(objective, questCounts, questCompleted)
            val done = state == ObjectiveState.DONE
            val text = if (objective.count > 1) {
                val count = if (done) objective.count else (questCounts[objective.id] ?: 0).coerceAtMost(objective.count)
                ImmersiveQuests.message("interface.counter", objective.text, count, objective.count)
            } else objective.text
            val colour = when (state) {
                ObjectiveState.DONE -> COMPLETED_TEXT
                ObjectiveState.CURRENT -> TEXT
                ObjectiveState.WAITING -> LOCKED_TEXT
            }
            if (graphics != null) {
                if (objective in quest.tasks) graphics.drawIcon(if (done) BOX_TICKED else BOX_UNTICKED, x, lineY - ICON_RISE)
                else graphics.drawCenteredString(font, STEP_DASH, x + ICON_WIDTH / 2, lineY, colour)
                graphics.drawWordWrap(font, text, x + ICON_WIDTH + PADDING, lineY, width, colour)
            }
            // Room for the icon, which is taller than one line of text
            val lineHeight = maxOf(font.wordWrapHeight(text, width), ICON_HEIGHT - ICON_RISE)
            lineY += lineHeight + if (index < quest.objectives.lastIndex) OBJECTIVE_GAP else 0
        }
        return lineY - y
    }

    /** Draws the columns [fromX, fromX + fromWidth) of the notch image, stretched to [toX, toX + toWidth), at the top of the tablet. */
    private fun GuiGraphics.notch(fromX: Int, fromWidth: Int, toX: Int, toWidth: Int) {
        // Needed for partly see-through pixels
        RenderSystem.enableBlend()
        blit(NOTCH, left + toX, top + NOTCH_Y, toWidth, NOTCH_HEIGHT, fromX.toFloat(), 0f, fromWidth, NOTCH_HEIGHT, NOTCH_CLOSED, NOTCH_HEIGHT)
        RenderSystem.disableBlend()
    }

    private fun GuiGraphics.image(texture: ResourceLocation, fromX: Int = 0, fromWidth: Int = WIDTH, toX: Int = 0, toWidth: Int = WIDTH) {
        // Needed for partly see-through pixels
        RenderSystem.enableBlend()
        blit(texture, left + toX, top, toWidth, HEIGHT, fromX.toFloat(), 0f, fromWidth, HEIGHT, WIDTH, HEIGHT)
        RenderSystem.disableBlend()
    }

    override fun keyPressed(key: Int, scanCode: Int, modifiers: Int): Boolean {
        val inventory = Minecraft.getInstance().options.keyInventory
        if (OPEN_KEY.matches(key, scanCode) || inventory.matches(key, scanCode)) {
            onClose()
            return true
        }
        return super.keyPressed(key, scanCode, modifiers)
    }

    override fun added() {
        openedAt = Util.getMillis()
        playSound("open")
    }

    override fun onClose() {
        playSound("close")
        super.onClose()
    }

    private fun playSound(name: String) = Minecraft.getInstance().soundManager.play(pokedexSound(name))

    override fun isPauseScreen() = false

    /** [details] is where the description goes. */
    private enum class Tab(val details: Column) {
        STORY(Column(285, 168)),
        SIDE(Column(175, 278));

        val title = ImmersiveQuests.message("interface.tab_${name.lowercase()}")
        val texture = ImmersiveQuests.id("textures/gui/tablet_quest_menu/${name.lowercase()}_quest_menu.png")
    }

    /** [list] is the end of the names of its row images. */
    private class Column(val x: Int, val width: Int, val list: String = "") {
        fun contains(screenX: Double) = screenX >= x && screenX < x + width
    }

    companion object {
        val OPEN_KEY = KeyMapping(
            "${ImmersiveQuests.MOD_ID}.key.open_interface",
            InputConstants.KEY_J,
            "${ImmersiveQuests.MOD_ID}.key.category",
        )

        internal val CHECKMARK = ImmersiveQuests.id("textures/gui/icon_checkmark.png")
        private val PENDING = ImmersiveQuests.id("textures/gui/icon_pending.png")
        private val BOX_TICKED = ImmersiveQuests.id("textures/gui/box_ticked.png")
        private val BOX_UNTICKED = ImmersiveQuests.id("textures/gui/box_unticked.png")
        private val BACKGROUND = ImmersiveQuests.id("textures/gui/tablet_quest_menu/quest_background.png")
        private val HANDLE_PART = ImmersiveQuests.id("textures/gui/tablet_pieces/tablet_border_handle_part.png")
        private val RIGHT_PART = ImmersiveQuests.id("textures/gui/tablet_pieces/tablet_border_right_part.png")
        private val EDGES = ImmersiveQuests.id("textures/gui/tablet_pieces/tablet_borders.png")
        private val NOTCH = ImmersiveQuests.id("textures/gui/tablet_pieces/tablet_border_header.png")

        // Opening animation, measured on the images
        private const val OPENING_MILLIS = 300
        private const val FADE_MILLIS = 200
        private const val GAP_START = 94
        private const val GAP_END = 450
        private const val CLOSED_OFFSET = 154
        private const val EDGE_X = 271
        // The notch image is the notch closed: 48x19, centred on NOTCH_MIDDLE, sticking out above the tablet
        private const val NOTCH_END_WIDTH = 23
        private const val NOTCH_MIDDLE_WIDTH = 2
        private const val NOTCH_MIDDLE = 272
        private const val NOTCH_CLOSED = 48
        private const val NOTCH_HEIGHT = 19
        private const val NOTCH_Y = -3
        private const val NOTCH_OPEN = 259

        private const val WIDTH = 544
        private const val HEIGHT = 224
        private const val SCREEN_X = 87
        private const val SCREEN_WIDTH = 370
        private const val TABS_Y = 19
        private const val TITLE_Y = 23
        private const val COLUMN_TOP = 37
        private const val COLUMN_HEIGHT = 169
        private const val ROW_COUNT = COLUMN_HEIGHT / QuestRow.HEIGHT
        private const val LAST_ROW = (ROW_COUNT - 1) * QuestRow.HEIGHT
        private const val PADDING = 5

        // The menu buttons, drawn by the images of the tabs and measured on them
        private const val MENU_Y = 19
        private const val MENU_WIDTH = 48
        private const val MENU_HEIGHT = 15
        private const val QUESTS_BUTTON_X = 349
        private const val TEAMS_BUTTON_X = 405
        private const val SETTINGS_X = 180
        private const val SETTINGS_SIZE = 15

        private val CHAPTERS = Column(91, 80, "chapter")
        private val QUESTS = Column(175, 106, "quest")
        private const val TEXT_STEP = 18

        // The icon at the right of the title, raised so both are centred on the same line
        internal const val ICON_WIDTH = 10
        private const val ICON_HEIGHT = 14
        private const val ICON_RISE = 3

        // Before each step, in place of a task's box. A sign, not a message, so it is not in the lang file
        private const val STEP_DASH = "-"
        private const val OBJECTIVE_GAP = 3

        internal const val TEXT = 0xFFFFFFFF.toInt()
        internal const val FADED_TEXT = 0xFFB5D3DC.toInt()
        internal const val LOCKED_TEXT = 0xFFC0C0C0.toInt()
        internal const val COMPLETED_TEXT = 0xFF55F450.toInt()

        /** How far to scroll a list to show this line near the middle, without empty space below the last one. */
        private fun scrollTo(index: Int, count: Int) =
            (index - ROW_COUNT / 2).coerceIn(0, maxOf(0, count - ROW_COUNT)) * QuestRow.HEIGHT

        internal fun GuiGraphics.drawIcon(icon: ResourceLocation, x: Int, y: Int) {
            // Needed for the fade-in
            RenderSystem.enableBlend()
            blit(icon, x, y, 0f, 0f, ICON_WIDTH, ICON_HEIGHT, ICON_WIDTH, ICON_HEIGHT)
            RenderSystem.disableBlend()
        }

        internal fun pokedexSound(name: String): SimpleSoundInstance {
            val id = ResourceLocation.fromNamespaceAndPath("cobblemon", "item.pokedex.$name")
            return SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(id), 1f)
        }
    }
}
