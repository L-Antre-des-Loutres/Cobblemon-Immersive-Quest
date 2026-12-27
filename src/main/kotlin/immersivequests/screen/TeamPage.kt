package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.fabric.ImmersiveQuestsFabricClient
import immersivequests.screen.QuestInterfaceScreen.Companion.LEFT_LIST
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

/** The team: a list of sections on the left, and the selected section in the panel on the right. */
class TeamPage(private val tablet: Tablet) : TabletPage {
    private val frame = CategoryFrame(LIST, PANEL)

    private val sections get() = TeamSections.sections
    private val section get() = sections.getOrNull(frame.selected)

    override val title: Component = ImmersiveQuests.message("interface.title_team")
    override val background = BACKGROUND
    override val image = IMAGE

    override fun opened() {
        // It was about something the player did in another section
        ImmersiveQuestsFabricClient.forgetRefusal()
        section?.opened()
    }

    override fun addWidgets() {
        QuestTab.addTabs(tablet, listOf(ImmersiveQuests.message("interface.tab_team")), 0) {}
        frame.addRows(tablet, sections.map { it.title }, ::opened)
        section?.addWidgets(frame.panel(tablet))
    }

    override fun render(graphics: GuiGraphics) {
        val section = section
        frame.render(graphics, tablet, sections.size) { section?.render(graphics, it) }
    }

    override fun scrolled(tabletX: Double, direction: Int) =
        frame.scrolled(tablet, tabletX, direction, sections.size) { panel -> section?.height(panel) }

    companion object {
        private const val FOLDER = "tablet_team_menu"
        private val BACKGROUND = ImmersiveQuests.id("textures/gui/$FOLDER/quest_background.png")
        private val IMAGE = ImmersiveQuests.id("textures/gui/$FOLDER/team_menu.png")
        // Measured on team_menu.png: the list is wider than on the other pages, and the panel narrower
        private val LIST = RowColumn(LEFT_LIST.x, 109, "chapter", FOLDER)
        private val PANEL = Column(204, 249)
    }
}
