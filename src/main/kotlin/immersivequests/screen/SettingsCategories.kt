package immersivequests.screen

/** The categories of each settings tab, in the order they were registered. */
open class SettingsRegistry {
    private val categories = mutableMapOf<SettingsTab, MutableList<SettingsCategory>>()

    fun register(tab: SettingsTab, category: SettingsCategory) {
        categories.getOrPut(tab) { mutableListOf() } += category
    }

    fun categories(tab: SettingsTab): List<SettingsCategory> = categories[tab].orEmpty()
}

/** The categories shown on the settings page. Register them when the client starts. */
object SettingsCategories : SettingsRegistry()
