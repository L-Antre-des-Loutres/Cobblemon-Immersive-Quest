package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.fabric.ImmersiveQuestsFabricClient
import immersivequests.screen.QuestInterfaceScreen.Companion.LEFT_LIST
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.commands.Commands
import net.minecraft.network.chat.Component

/** The settings: a list of categories for each tab, and the selected category in the panel on the right. */
class SettingsPage(private val tablet: Tablet) : TabletPage {
    private var tab = SettingsTab.CLIENT

    // Each tab keeps its selected category and scrolling when switching tabs
    private val frames = SettingsTab.entries.associateWith { CategoryFrame(LIST, PANEL) }
    private val frame get() = frames.getValue(tab)

    // Operators, like for the mod's admin commands. The server tells each player their level
    private val admin get() = Minecraft.getInstance().player?.hasPermissions(Commands.LEVEL_GAMEMASTERS) == true

    private val categories get() = SettingsCategories.categories(tab)
    private val category get() = categories.getOrNull(frame.selected)

    override val title: Component = ImmersiveQuests.message("interface.title_settings")
    override val background = BACKGROUND
    override val image get() = tab.image(admin)

    override fun opened() {
        tab = SettingsTab.kept(tab, admin)
        // It was about something the player did elsewhere
        ImmersiveQuestsFabricClient.forgetRefusal()
        category?.opened()
    }

    override fun addWidgets() {
        val admin = admin
        tab = SettingsTab.kept(tab, admin)
        val tabs = SettingsTab.shown(admin)
        QuestTab.addTabs(tablet, tabs.map { it.title }, tabs.indexOf(tab)) { index ->
            tab = tabs[index]
            opened()
        }

        frame.addRows(tablet, categories.map { it.title }, ::opened)
        category?.addWidgets(frame.panel(tablet))
    }

    override fun render(graphics: GuiGraphics) {
        val category = category
        if (category == null) frame.renderEmpty(graphics, tablet, ImmersiveQuests.message("interface.no_settings"))
        else frame.render(graphics, tablet, categories.size) { category.render(graphics, it) }
    }

    override fun scrolled(tabletX: Double, direction: Int) =
        frame.scrolled(tablet, tabletX, direction, categories.size) { panel -> category?.height(panel) }

    companion object {
        private val BACKGROUND = ImmersiveQuests.id("textures/gui/${SettingsTab.FOLDER}/settings_background.png")
        private val LIST = RowColumn(LEFT_LIST.x, LEFT_LIST.width, "chapter", SettingsTab.FOLDER)
        // Measured on the images: as wide as the Side tab's description
        private val PANEL = Column(175, 278)
    }
}
