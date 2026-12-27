package immersivequests.screen

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.systems.RenderSystem
import immersivequests.ImmersiveQuests
import immersivequests.model.QuestLibrary
import net.minecraft.Util
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import kotlin.math.pow
import kotlin.math.sign

/** The tablet: its border and opening animation, the title bar and the menu buttons, around one page at a time. */
class QuestInterfaceScreen(
    library: QuestLibrary,
    completed: Set<ResourceLocation>,
    /** The player's counts in tasks and steps, by quest then by name. */
    counts: Map<ResourceLocation, Map<String, Int>>,
    /** Asks the server, which sends the quests again once it is done. */
    abandon: (ResourceLocation) -> Unit,
) : Screen(ImmersiveQuests.message("interface.title")), Tablet {
    private val questPage = QuestPage(this, library, completed, counts, abandon)
    private val settingsPage = SettingsPage(this)
    private val teamPage = TeamPage(this)
    private var page: TabletPage = questPage

    // Drawn by render, so they can fade in
    private val drawn = mutableListOf<AbstractWidget>()

    private var openedAt = 0L

    // Centred on the screen inside the border, so a wide border can be cut off at the sides
    override val left get() = (width - SCREEN_WIDTH) / 2 - SCREEN_X
    override val top get() = (height - HEIGHT) / 2

    override fun <T : AbstractWidget> add(widget: T): T {
        drawn += addWidget(widget)
        return widget
    }

    override fun rebuild() = rebuildWidgets()

    // The server can send something while the player types: they go on typing if the page kept the same box
    override fun rebuildWidgets() {
        val typing = focused as? EditBox
        super.rebuildWidgets()
        if (typing != null && typing in children()) focused = typing
    }

    override fun getTitle(): Component = page.title

    override fun init() {
        drawn.clear()
        page.addWidgets()
        addMenuButtons()
    }

    // Placed where the images of the pages draw them
    private fun addMenuButtons() {
        add(MenuButton(left + QUESTS_BUTTON_X, top + MENU_Y, MENU_WIDTH, MENU_HEIGHT, menuLabel("quests")) { show(questPage) })
        add(MenuButton(left + TEAMS_BUTTON_X, top + MENU_Y, MENU_WIDTH, MENU_HEIGHT, menuLabel("teams")) { show(teamPage) })
        add(MenuButton(left + SETTINGS_X, top + MENU_Y, SETTINGS_SIZE, SETTINGS_SIZE, menuLabel("settings"), tooltip = true) { show(settingsPage) })
    }

    // Without the opening animation. Each page keeps what was selected
    private fun show(page: TabletPage) {
        this.page = page
        page.opened()
        rebuildWidgets()
    }

    private fun menuLabel(name: String) = ImmersiveQuests.message("interface.menu_$name")

    /** New quests or progress from the server while the screen is open, on whichever page is shown. */
    fun update(library: QuestLibrary, completed: Set<ResourceLocation>, counts: Map<ResourceLocation, Map<String, Int>>) {
        questPage.update(library, completed, counts)
        rebuildWidgets()
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (!inColumns(mouseY)) return false
        // One step per wheel notch, also for touchpads that send small amounts
        if (!page.scrolled(mouseX - left, -scrollY.sign.toInt())) return false
        rebuildWidgets()
        return true
    }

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
            graphics.image(page.background)
            graphics.image(page.image)
        }
        graphics.renderBorder()
    }

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        super.render(graphics, mouseX, mouseY, delta)
        if (!isOpen()) return

        faded {
            drawn.forEach { it.render(graphics, mouseX, mouseY, delta) }
            graphics.drawCenteredString(font, page.title, width / 2, top + TITLE_Y, TEXT)
            page.render(graphics)
        }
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
        // The keys that close the tablet are letters
        if ((focused as? EditBox)?.canConsumeInput() == true) return super.keyPressed(key, scanCode, modifiers)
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

    companion object {
        val OPEN_KEY = KeyMapping(
            "${ImmersiveQuests.MOD_ID}.key.open_interface",
            InputConstants.KEY_J,
            "${ImmersiveQuests.MOD_ID}.key.category",
        )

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
        private const val TITLE_Y = 23

        // The layout every page shares, measured on the images
        internal const val TABS_Y = 19
        internal const val COLUMN_TOP = 37
        internal const val COLUMN_HEIGHT = 169
        internal const val PADDING = 5
        /** How far one wheel notch scrolls a text or a panel. */
        internal const val TEXT_STEP = 18
        /** The list on the left of every page, below the tabs. */
        internal val LEFT_LIST = Column(91, 80)

        // The menu buttons, drawn by the images of the pages and measured on them
        private const val MENU_Y = 19
        private const val MENU_WIDTH = 48
        private const val MENU_HEIGHT = 15
        private const val QUESTS_BUTTON_X = 349
        private const val TEAMS_BUTTON_X = 405
        private const val SETTINGS_X = 180
        private const val SETTINGS_SIZE = 15

        // The icon at the right of a title, raised so both are centred on the same line
        internal const val ICON_WIDTH = 10
        internal const val ICON_HEIGHT = 14
        internal const val ICON_RISE = 3

        internal const val TEXT = 0xFFFFFFFF.toInt()
        internal const val FADED_TEXT = 0xFFB5D3DC.toInt()
        internal const val LOCKED_TEXT = 0xFFC0C0C0.toInt()
        internal const val COMPLETED_TEXT = 0xFF55F450.toInt()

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
