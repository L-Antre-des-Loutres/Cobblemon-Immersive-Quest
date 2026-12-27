package immersivequests.screen

import immersivequests.ImmersiveQuests
import immersivequests.fabric.ImmersiveQuestsFabricClient
import immersivequests.model.Claim
import immersivequests.model.ClaimMap
import immersivequests.model.ClaimSetting
import immersivequests.model.Team
import immersivequests.model.ZoneInfo
import immersivequests.storage.Zones
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import java.util.UUID

/** The zones the server protects, for operators: the list, then the name and permissions of one, then its chunks on a map. */
object ZonesCategory : TeamLinesSection(), SettingsCategory {
    override val title: Component = ImmersiveQuests.message("interface.zones")
    override val rows get() = RowStyle.SETTINGS

    /** How far the square around the player goes, in chunks: up to 33 by 33. */
    private val RADII = listOf(0, 1, 2, 4, 8, 16)

    /** The zone the operator looks at, or null for the list. */
    private var shown: UUID? = null
    private var onMap = false
    private var radius = RADII[1]

    // Kept with what the operator typed
    private var newZone: TeamTextBox? = null
    private var newName: TeamTextBox? = null

    private val mapRequest = ClaimMapRequest()

    // The panel changes with the size of the window
    private var restart: () -> Unit = {}

    override fun opened() {
        shown = null
        onMap = false
        ImmersiveQuestsFabricClient.requestZones()
    }

    private fun show(zone: UUID?, map: Boolean = false) {
        shown = zone
        onMap = map
        newName = null
        mapRequest.forget()
        ImmersiveQuestsFabricClient.forgetRefusal()
        restart()
    }

    override fun addWidgets(panel: CategoryPanel) {
        restart = panel::restart
        // Once the server made the change, the box is ready for another one
        val zones = ImmersiveQuestsFabricClient.zones
        newZone?.let { box -> if (zones.any { it.name == box.value.trim() }) box.value = "" }
        newName?.let { box -> if (zones.any { it.id == shown && it.name == box.value.trim() }) box.value = "" }
        super<TeamLinesSection>.addWidgets(panel)
    }

    override fun render(graphics: GuiGraphics, panel: CategoryPanel) {
        if (onMap) playerChunk()?.let(mapRequest::update)
        super<TeamLinesSection>.render(graphics, panel)
    }

    override fun lines(): List<TeamLine> {
        val zones = ImmersiveQuestsFabricClient.zones
        val refusal = ImmersiveQuestsFabricClient.teamRefusal
        // Another operator can delete it meanwhile
        val zone = zones.find { it.id == shown }
        val here = playerChunk()
        return when {
            zone == null -> {
                val box = newZone ?: box("interface.zone_name", ::create).also { newZone = it }
                list(zones) + listOfNotNull(TeamGap, refusal?.let(::TeamText), TeamInput(box, action("interface.team_create", ::create)))
            }
            onMap && here != null -> map(zone, ImmersiveQuestsFabricClient.claimMap ?: ClaimMap(here, emptyList()), here, refusal)
            else -> {
                val box = newName ?: box("interface.team_new_name", ::rename).also { newName = it }
                header(zone) + listOfNotNull(refusal?.let(::TeamText), TeamInput(box, action("interface.team_rename", ::rename)), TeamGap) + permissions(zone)
            }
        }
    }

    private fun box(label: String, submit: () -> Unit) = TeamTextBox(ImmersiveQuests.message(label), Team.MAX_NAME_LENGTH, submit, rows)

    private fun action(label: String, press: () -> Unit) = TeamAction(ImmersiveQuests.message(label), press = press)

    private fun create() = ImmersiveQuestsFabricClient.createZone(newZone?.value.orEmpty().trim())

    private fun rename() {
        shown?.let { ImmersiveQuestsFabricClient.renameZone(it, newName?.value.orEmpty().trim()) }
    }

    private fun entry(zone: ZoneInfo) = ImmersiveQuests.message("interface.zone_entry", zone.name, zone.chunks)

    internal fun list(zones: List<ZoneInfo>): List<TeamText> =
        listOf(TeamText(ImmersiveQuests.message("interface.zones_count", zones.size))) +
            zones.map { zone -> TeamText(entry(zone), buttons = listOf(action("interface.team_view") { show(zone.id) })) }

    /** Its name, and what can be done with it. The default zone cannot be deleted. */
    internal fun header(zone: ZoneInfo): List<TeamText> {
        val map = action("interface.zone_map") { show(zone.id, map = true) }
        val delete = TeamAction(ImmersiveQuests.message("interface.zone_delete"), ImmersiveQuests.message("interface.team_confirm")) {
            ImmersiveQuestsFabricClient.deleteZone(zone.id)
        }
        val back = action("interface.team_back") { show(null) }
        return listOf(TeamText(entry(zone), buttons = listOfNotNull(map, delete.takeIf { zone.id != Zones.DEFAULT }, back)))
    }

    internal fun permissions(zone: ZoneInfo): List<TeamLine> =
        listOf(TeamText(ImmersiveQuests.message("zone.settings", zone.name))) + ClaimSetting.entries.map { setting ->
            val allowed = setting in zone.allowed
            TeamCheck(setting.displayName(), allowed) { ImmersiveQuestsFabricClient.setZoneSetting(zone.id, setting, !allowed) }
        }

    /** The chunks to click one by one, then a whole square around the player. */
    internal fun map(zone: ZoneInfo, map: ClaimMap, here: Claim, refusal: Component?): List<TeamLine> {
        val own = map.owners.find { it.id == zone.id } ?: ClaimMap.Owner(zone.id, zone.name, null, emptyList())
        val side = 2 * radius + 1
        return listOfNotNull(
            TeamText(entry(zone), buttons = listOf(action("interface.team_back") { show(zone.id) })),
            refusal?.let(::TeamText),
            TeamGap,
            TeamMap(
                map, here, own,
                add = { ImmersiveQuestsFabricClient.claimZone(zone.id, it) },
                remove = { ImmersiveQuestsFabricClient.unclaimZone(zone.id, it) },
            ),
            TeamGap,
            TeamText(
                ImmersiveQuests.message("interface.zone_square", side, side),
                buttons = listOf(
                    action("interface.zone_size") { radius = RADII[(RADII.indexOf(radius) + 1) % RADII.size] },
                    // Where the player is when they click, not when the page was made
                    action("interface.zone_add") { playerChunk()?.let { ImmersiveQuestsFabricClient.claimZone(zone.id, it, radius) } },
                    action("interface.zone_remove") { playerChunk()?.let { ImmersiveQuestsFabricClient.unclaimZone(zone.id, it, radius) } },
                ),
            ),
            TeamText(ImmersiveQuests.message("interface.zone_map_help"), QuestInterfaceScreen.FADED_TEXT),
        )
    }
}
