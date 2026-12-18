package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.screen.QuestInterfaceScreen.Companion.COLUMN_HEIGHT
import immersivequests.screen.QuestInterfaceScreen.Companion.COLUMN_TOP
import immersivequests.screen.QuestInterfaceScreen.Companion.FADED_TEXT
import immersivequests.screen.QuestInterfaceScreen.Companion.LEFT_LIST
import immersivequests.screen.QuestInterfaceScreen.Companion.PADDING
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.commands.Commands
import net.minecraft.network.chat.Component

/** The settings: a list of categories for each tab, and the selected category in the panel on the right. */
class SettingsPage(private val tablet: Tablet) : TabletPage {
    private var tab = SettingsTab.CLIENT

    // The selected category, the scroll of the list and of the panel, for each tab, kept when switching tabs
    private val selected = mutableMapOf<SettingsTab, Int>()
    private val scrolls = mutableMapOf<SettingsTab, Int>()
    private val panelScrolls = mutableMapOf<SettingsTab, Int>()

    // Operators, like for the mod's admin commands. The server tells each player their level
    private val admin get() = Minecraft.getInstance().player?.hasPermissions(Commands.LEVEL_GAMEMASTERS) == true

    private val categories get() = SettingsCategories.categories(tab)
    private val category get() = categories.getOrNull(selected[tab] ?: 0)
    private val scroll get() = scrolls[tab] ?: 0

    override val title: Component = ImmersiveQuests.message("interface.title_settings")
    override val background = BACKGROUND
    override val image get() = tab.image(admin)

    private val panel get() = SettingsPanel(
        tablet.left + PANEL.x + PADDING,
        tablet.top + COLUMN_TOP + PADDING,
        PANEL.width - 2 * PADDING,
        COLUMN_HEIGHT - 2 * PADDING,
        panelScrolls[tab] ?: 0,
        tablet,
    )

    override fun addWidgets() {
        val admin = admin
        tab = SettingsTab.kept(tab, admin)
        val tabs = SettingsTab.shown(admin)
        QuestTab.addTabs(tablet, tabs.map { it.title }, tabs.indexOf(tab)) { index -> tab = tabs[index] }

        val categories = categories
        val category = category
        categories.forEachIndexed { index, entry ->
            LIST.row(tablet, index, categories.size, scroll, entry.title, entry == category, locked = false) {
                selected[tab] = index
                panelScrolls[tab] = 0
            }
        }
        category?.addWidgets(panel)
    }

    override fun render(graphics: GuiGraphics) {
        LIST.arrows(graphics, tablet, categories.size, scroll)
        val panel = panel
        val category = category
        if (category == null) {
            val font = Minecraft.getInstance().font
            graphics.drawWordWrap(font, ImmersiveQuests.message("interface.no_settings"), panel.x, panel.y, panel.width, FADED_TEXT)
        } else {
            graphics.enableScissor(panel.x, panel.y, panel.x + panel.width, panel.y + panel.height)
            category.render(graphics, panel)
            graphics.disableScissor()
        }
    }

    override fun scrolled(tabletX: Double, direction: Int): Boolean {
        val category = category
        when {
            LIST.contains(tabletX) -> scrolls[tab] = Rows.scrolled(scroll, direction, categories.size)
            PANEL.contains(tabletX) && category != null -> {
                val panel = panel
                panelScrolls[tab] = SettingsPanel.scrolled(panel.scroll, direction, category.height(panel), panel.height)
            }
            else -> return false
        }
        return true
    }

    companion object {
        private val BACKGROUND = ImmersiveQuests.id("textures/gui/${SettingsTab.FOLDER}/settings_background.png")
        private val LIST = RowColumn(LEFT_LIST.x, LEFT_LIST.width, "chapter", SettingsTab.FOLDER)
        // Measured on the images: as wide as the Side tab's description
        private val PANEL = Column(175, 278)
    }
}
