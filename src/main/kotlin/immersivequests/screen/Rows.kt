package immersivequests.screen

/** How the lists of the tablet scroll, in pixels, the same for every page. */
object Rows {
    const val HEIGHT = QuestRow.HEIGHT
    /** How many rows fit in a column. */
    const val COUNT = QuestInterfaceScreen.COLUMN_HEIGHT / HEIGHT
    /** Where the last row that fits starts. */
    const val LAST = (COUNT - 1) * HEIGHT

    /** How far to scroll a list to show this line near the middle, without empty space below the last one. */
    fun scrollTo(index: Int, count: Int) = (index - COUNT / 2).coerceIn(0, maxOf(0, count - COUNT)) * HEIGHT

    /** One row per wheel notch. The last line can scroll up to the top of its column, below the arrow. */
    fun scrolled(scroll: Int, direction: Int, count: Int) = (scroll + direction * HEIGHT).coerceIn(0, maxOf(0, count - 2) * HEIGHT)

    fun continuesBelow(count: Int, scroll: Int) = (count - 1) * HEIGHT - scroll > LAST

    /** Rows scrolled out of their column or behind an arrow are neither drawn nor clickable. */
    fun isVisible(y: Int, count: Int, scroll: Int): Boolean {
        val first = if (scroll > 0) HEIGHT else 0
        val last = if (continuesBelow(count, scroll)) LAST - HEIGHT else LAST
        return y in first..last
    }
}
