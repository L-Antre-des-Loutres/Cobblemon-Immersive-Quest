package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.model.ObjectiveState
import immersivequests.model.Quest
import immersivequests.model.QuestLibrary
import immersivequests.screen.QuestInterfaceScreen.Companion.CHECKMARK
import immersivequests.screen.QuestInterfaceScreen.Companion.COLUMN_HEIGHT
import immersivequests.screen.QuestInterfaceScreen.Companion.COLUMN_TOP
import immersivequests.screen.QuestInterfaceScreen.Companion.COMPLETED_TEXT
import immersivequests.screen.QuestInterfaceScreen.Companion.FADED_TEXT
import immersivequests.screen.QuestInterfaceScreen.Companion.ICON_HEIGHT
import immersivequests.screen.QuestInterfaceScreen.Companion.ICON_RISE
import immersivequests.screen.QuestInterfaceScreen.Companion.ICON_WIDTH
import immersivequests.screen.QuestInterfaceScreen.Companion.LEFT_LIST
import immersivequests.screen.QuestInterfaceScreen.Companion.LOCKED_TEXT
import immersivequests.screen.QuestInterfaceScreen.Companion.PADDING
import immersivequests.screen.QuestInterfaceScreen.Companion.TEXT
import immersivequests.screen.QuestInterfaceScreen.Companion.TEXT_STEP
import immersivequests.screen.QuestInterfaceScreen.Companion.drawIcon
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation

/** The quests: the story by chapter in one tab, the side quests in the other. */
class QuestPage(
    private val tablet: Tablet,
    private var library: QuestLibrary,
    private var completed: Set<ResourceLocation>,
    /** The player's counts in tasks and steps, by quest then by name. */
    private var counts: Map<ResourceLocation, Map<String, Int>>,
    /** Asks the server, which sends the quests again once it is done. */
    private val abandon: (ResourceLocation) -> Unit,
) : TabletPage {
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
    private var chapterScroll = Rows.scrollTo(library.chapters.indexOf(chapter), library.chapters.size)
    private var questScroll = Rows.scrollTo(quests.indexOf(quest), quests.size)
    private var textScroll = 0
    private var sideScroll = 0
    private var sideTextScroll = 0

    override val title: Component = ImmersiveQuests.message("interface.title")
    override val background = BACKGROUND
    override val image get() = tab.texture

    private val font get() = Minecraft.getInstance().font
    private val left get() = tablet.left
    private val top get() = tablet.top

    private val textWidth get() = tab.details.width - 2 * PADDING
    // Leaves room for the abandon button between the title and its icon
    private val titleWidth get() = textWidth - ICON_WIDTH - PADDING - if (canAbandon) AbandonButton.maxWidth() + PADDING else 0

    // On the line of the title, left of its icon and centred on it, scrolling with them
    private val abandonRight get() = left + tab.details.x + PADDING + textWidth - ICON_WIDTH - PADDING
    private val abandonTop get() = top + COLUMN_TOP + PADDING - ICON_RISE - 1 - sideTextScroll

    override fun addWidgets() {
        QuestTab.addTabs(tablet, Tab.entries.map { it.title }, tab.ordinal) { index ->
            tab = Tab.entries[index]
            confirming = false
        }
        if (tab == Tab.STORY) addStoryRows() else addSideRows()
        if (canAbandon) addAbandonButton()
    }

    private fun addAbandonButton() {
        val button = AbandonButton(abandonRight, abandonTop, confirming) {
            val quest = sideQuest
            if (confirming && quest != null) abandon(quest.id)
            confirming = !confirming
            tablet.rebuild()
        }
        // One step of scrolling takes the whole line of the title out of view, and the button with it
        button.visible = sideTextScroll == 0
        tablet.add(button)
    }

    /** New quests or progress from the server. What was selected stays selected if it is still there. The tablet rebuilds after. */
    fun update(library: QuestLibrary, completed: Set<ResourceLocation>, counts: Map<ResourceLocation, Map<String, Int>>) {
        this.library = library
        this.completed = completed
        this.counts = counts
        quest = library.quests.find { it.id == quest?.id } ?: library.activeQuest(completed) ?: library.story.lastOrNull()
        chapter = library.chapters.find { it.id == chapter?.id } ?: library.chapters.find { it.id == quest?.chapter } ?: library.chapters.firstOrNull()
        val stillThere = library.sideQuests.find { it.id == sideQuest?.id }
        if (stillThere == null) sideTextScroll = 0
        sideQuest = stillThere ?: library.sideQuests.firstOrNull()
        sideScroll = sideScroll.coerceAtMost(maxOf(0, library.sideQuests.size - 2) * Rows.HEIGHT)
        confirming = false
    }

    private fun addStoryRows() {
        library.chapters.forEachIndexed { index, entry ->
            val done = library.isChapterCompleted(entry.id, completed)
            CHAPTERS.row(tablet, index, library.chapters.size, chapterScroll, entry.title, entry == chapter, entry.locked, done) {
                chapter = entry
                quest = library.activeQuestIn(entry.id, completed) ?: quests.firstOrNull()
                questScroll = Rows.scrollTo(quests.indexOf(quest), quests.size)
                textScroll = 0
            }
        }

        quests.forEachIndexed { index, entry ->
            val done = entry.id in completed
            QUESTS.row(tablet, index, quests.size, questScroll, entry.title, entry == quest, entry.locked, done, checkmark = done) {
                quest = entry
                textScroll = 0
            }
        }
    }

    private fun addSideRows() {
        val sideQuests = library.sideQuests
        sideQuests.forEachIndexed { index, entry ->
            CHAPTERS.row(tablet, index, sideQuests.size, sideScroll, entry.title, entry == sideQuest, entry.locked, entry.id in completed) {
                sideQuest = entry
                sideTextScroll = 0
                confirming = false
            }
        }
    }

    override fun scrolled(tabletX: Double, direction: Int): Boolean {
        when {
            tab == Tab.SIDE && CHAPTERS.contains(tabletX) -> sideScroll = Rows.scrolled(sideScroll, direction, library.sideQuests.size)
            tab == Tab.SIDE && tab.details.contains(tabletX) -> sideTextScroll = scrollText(sideTextScroll, direction)
            tab == Tab.SIDE -> return false
            CHAPTERS.contains(tabletX) -> chapterScroll = Rows.scrolled(chapterScroll, direction, library.chapters.size)
            QUESTS.contains(tabletX) -> questScroll = Rows.scrolled(questScroll, direction, quests.size)
            tab.details.contains(tabletX) -> textScroll = scrollText(textScroll, direction)
            else -> return false
        }
        return true
    }

    private fun scrollText(scroll: Int, direction: Int) =
        (scroll + direction * TEXT_STEP).coerceIn(0, maxOf(0, detailsHeight() - font.lineHeight))

    override fun render(graphics: GuiGraphics) {
        if (tab == Tab.STORY) {
            CHAPTERS.arrows(graphics, tablet, library.chapters.size, chapterScroll)
            QUESTS.arrows(graphics, tablet, quests.size, questScroll)
        } else {
            CHAPTERS.arrows(graphics, tablet, library.sideQuests.size, sideScroll)
        }
        renderDetails(graphics)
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

    /** [details] is where the description goes. */
    private enum class Tab(val details: Column) {
        STORY(Column(285, 168)),
        SIDE(Column(175, 278));

        val title = ImmersiveQuests.message("interface.tab_${name.lowercase()}")
        val texture = ImmersiveQuests.id("textures/gui/$FOLDER/${name.lowercase()}_quest_menu.png")
    }

    companion object {
        private const val FOLDER = "tablet_quest_menu"
        private val BACKGROUND = ImmersiveQuests.id("textures/gui/$FOLDER/quest_background.png")
        private val PENDING = ImmersiveQuests.id("textures/gui/icon_pending.png")
        private val BOX_TICKED = ImmersiveQuests.id("textures/gui/box_ticked.png")
        private val BOX_UNTICKED = ImmersiveQuests.id("textures/gui/box_unticked.png")

        private val CHAPTERS = RowColumn(LEFT_LIST.x, LEFT_LIST.width, "chapter", FOLDER)
        private val QUESTS = RowColumn(175, 106, "quest", FOLDER)

        // Before each step, in place of a task's box. A sign, not a message, so it is not in the lang file
        private const val STEP_DASH = "-"
        private const val OBJECTIVE_GAP = 3
    }
}
