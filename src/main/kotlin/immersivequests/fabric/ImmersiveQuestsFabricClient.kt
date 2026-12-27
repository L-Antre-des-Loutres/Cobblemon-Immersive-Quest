package immersivequests.fabric

import immersivequests.model.Claim
import immersivequests.model.ClaimMap
import immersivequests.model.ClaimSetting
import immersivequests.model.Emblem
import immersivequests.model.QuestLibrary
import immersivequests.model.Team
import immersivequests.model.TeamInfo
import immersivequests.model.TeamInvitation
import immersivequests.model.ZoneInfo
import immersivequests.network.AbandonQuestPayload
import immersivequests.network.ClaimMapPayload
import immersivequests.network.DirectoryPayload
import immersivequests.network.InvitablePlayersPayload
import immersivequests.network.QuestLibraryPayload
import immersivequests.network.QuestProgressPayload
import immersivequests.network.TeamEmblemPayload
import immersivequests.network.TeamPayload
import immersivequests.network.TeamRefusalPayload
import immersivequests.network.TeamRequestPayload
import immersivequests.network.TeamRequestPayload.Action
import immersivequests.network.ZoneRequestPayload
import immersivequests.network.ZonesPayload
import immersivequests.screen.QuestInterfaceScreen
import immersivequests.screen.SettingsCategories
import immersivequests.screen.SettingsTab
import immersivequests.screen.ZonesCategory
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import java.util.UUID

object ImmersiveQuestsFabricClient : ClientModInitializer {
    private val NO_QUESTS = QuestLibrary(emptyList(), emptyList(), emptyList())

    /** The quests sent by the server the player is on. */
    private var library = NO_QUESTS

    /** The quests the player has completed on that server. */
    private var completed = emptySet<ResourceLocation>()

    /** The player's counts in tasks and steps, by quest then by name. */
    private var counts = emptyMap<ResourceLocation, Map<String, Int>>()

    private fun updateScreen(client: Minecraft) = (client.screen as? QuestInterfaceScreen)?.update(library, completed, counts)

    private fun abandon(quest: ResourceLocation) = ClientPlayNetworking.send(AbandonQuestPayload(quest))

    /** The player's team on that server, or null if they have none. For the team page, rebuilt each time it changes. */
    var team: TeamInfo? = null
        private set

    /** Whether the player leads their team. The server checks it again. */
    val isLeader get() = team?.let { it.leader == Minecraft.getInstance().player?.uuid } == true

    /** The invitations the player received and has not answered, oldest team first. For the team page, rebuilt each time they change. */
    var invitations = emptyList<TeamInvitation>()
        private set

    /** The answer to [requestInvitablePlayers]: players online without a team and not invited yet, by name. Empty until it comes. */
    var invitablePlayers = emptyList<TeamInfo.Member>()
        private set

    /** The answer to [requestDirectory]: every team of the server, in the order they were created. Empty until it comes. */
    var directory = emptyList<TeamInfo>()
        private set

    /** The answer to [requestClaimMap]: who claims the chunks around the player. Null until it comes. */
    var claimMap: ClaimMap? = null
        private set

    /** The answer to every zone request, for operators: the zones of the server. Empty until it comes. */
    var zones = emptyList<ZoneInfo>()
        private set

    /** Why the server refused the last team or zone request, until the next request. For the team page, rebuilt when it comes. */
    var teamRefusal: Component? = null
        private set

    fun forgetRefusal() {
        teamRefusal = null
    }

    // Every request below is checked again by the server, which answers with the new team and invitations, or a teamRefusal

    /** The server checks the name, so the page does not have to. */
    fun createTeam(name: String) = request(Action.CREATE, name)

    /** Leaves at once: the page asks for a confirmation first, at least for the last member, since the team is then deleted. */
    fun leaveTeam() = request(Action.LEAVE)

    /** Leader only. Also a player who is offline, by the name they play with. */
    fun invite(name: String) = request(Action.INVITE, name)

    /** Leader only: cancels an invitation, one of [TeamInfo.invited]. */
    fun uninvite(player: UUID) = request(Action.UNINVITE, player.toString())

    /** [team] is [TeamInvitation.team]. */
    fun acceptInvitation(team: UUID) = request(Action.ACCEPT, team.toString())

    /** [team] is [TeamInvitation.team]. */
    fun declineInvitation(team: UUID) = request(Action.DECLINE, team.toString())

    /** For a list to pick who to invite. The answer comes in [invitablePlayers], and the screen is rebuilt. */
    fun requestInvitablePlayers() = request(Action.LIST_INVITABLE)

    /** Leader only: takes another member, one of [TeamInfo.members], out of the team. */
    fun kick(member: UUID) = request(Action.KICK, member.toString())

    /** Leader only: makes another member the leader. Done at once: the page asks for a confirmation first, since only they can give it back. */
    fun transferLeadership(member: UUID) = request(Action.TRANSFER, member.toString())

    /** Leader only. The server checks the name like for [createTeam]; changing only the case is allowed. */
    fun renameTeam(name: String) = request(Action.RENAME, name)

    /**
     * Leader only. Null, or an emblem without any visible pixel, shows the leader's head again.
     * [Emblem.of] makes each pixel fully opaque or transparent, as the server will.
     */
    fun setTeamEmblem(emblem: Emblem?) {
        teamRefusal = null
        ClientPlayNetworking.send(TeamEmblemPayload(emblem))
    }

    /** Leader only. [color] is RGB, like 0xFF8800, or null for none. */
    fun setTeamColor(color: Int?) = request(Action.COLOR, color?.let(Team::formatColor).orEmpty())

    /** Leader only, for a colour typed like `#FF8800`: the server refuses what is not a colour. */
    fun setTeamColor(code: String) = request(Action.COLOR, code)

    /** For the directory. The answer comes in [directory], and the screen is rebuilt. It is not sent again when a team changes. */
    fun requestDirectory() = request(Action.LIST_TEAMS)

    /** Leader only: the block the player stands in becomes the team's base, [TeamInfo.base]. */
    fun setTeamBase() = request(Action.SET_BASE)

    /** Leader only: claims the chunk the player stands in. The team's chunks and limit are in [TeamInfo.claims] and [TeamInfo.claimLimit]. */
    fun claimChunk() = request(Action.CLAIM)

    /** Leader only: frees one of [TeamInfo.claims], wherever it is. */
    fun unclaimChunk(claim: Claim) = request(Action.UNCLAIM, "${claim.dimension} ${claim.x} ${claim.z}")

    /** The answer comes in [claimMap], and the screen is rebuilt. It is not sent again when a claim changes. Keeps [teamRefusal]: the page asks by itself. */
    fun requestClaimMap() = ClientPlayNetworking.send(TeamRequestPayload(Action.CLAIM_MAP))

    /** Leader only: lets players outside the team do this in its claims, or no longer. The team's settings are in [TeamInfo.allowed]. */
    fun setClaimSetting(setting: ClaimSetting, allowed: Boolean) = request(Action.CLAIM_SETTING, "${setting.key} ${if (allowed) "on" else "off"}")

    // For operators. The server answers each one with the new zones, and a teamRefusal when it refused

    fun requestZones() = requestZone(ZoneRequestPayload.Action.LIST)

    fun createZone(name: String) = requestZone(ZoneRequestPayload.Action.CREATE, argument = name)

    fun renameZone(zone: UUID, name: String) = requestZone(ZoneRequestPayload.Action.RENAME, zone, name)

    /** Frees its chunks at once: the page asks for a confirmation first. */
    fun deleteZone(zone: UUID) = requestZone(ZoneRequestPayload.Action.DELETE, zone)

    /** Adds the square of chunks around [center] to the zone, all or none, then asks for the map again. A [radius] of 0 is one chunk. */
    fun claimZone(zone: UUID, center: Claim, radius: Int = 0) = requestSquare(ZoneRequestPayload.Action.CLAIM, zone, center, radius)

    /** Takes out of the zone those of the square that are in it, then asks for the map again. */
    fun unclaimZone(zone: UUID, center: Claim, radius: Int = 0) = requestSquare(ZoneRequestPayload.Action.UNCLAIM, zone, center, radius)

    fun setZoneSetting(zone: UUID, setting: ClaimSetting, allowed: Boolean) =
        requestZone(ZoneRequestPayload.Action.SETTING, zone, "${setting.key} ${if (allowed) "on" else "off"}")

    private fun requestSquare(action: ZoneRequestPayload.Action, zone: UUID, center: Claim, radius: Int) {
        requestZone(action, zone, "${center.dimension} ${center.x} ${center.z} $radius")
        requestClaimMap()
    }

    private fun requestZone(action: ZoneRequestPayload.Action, zone: UUID? = null, argument: String = "") {
        teamRefusal = null
        ClientPlayNetworking.send(ZoneRequestPayload(action, zone, argument))
    }

    private fun request(action: Action, argument: String = "") {
        teamRefusal = null
        ClientPlayNetworking.send(TeamRequestPayload(action, argument))
    }

    private fun rebuildScreen(client: Minecraft) = (client.screen as? QuestInterfaceScreen)?.rebuild()

    override fun onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(QuestInterfaceScreen.OPEN_KEY)
        SettingsCategories.register(SettingsTab.SERVER, ZonesCategory)

        ClientPlayNetworking.registerGlobalReceiver(QuestLibraryPayload.TYPE) { payload, context ->
            library = payload.library
            updateScreen(context.client())
        }
        ClientPlayNetworking.registerGlobalReceiver(QuestProgressPayload.TYPE) { payload, context ->
            completed = payload.completed
            counts = payload.counts
            updateScreen(context.client())
        }
        ClientPlayNetworking.registerGlobalReceiver(TeamPayload.TYPE) { payload, context ->
            team = payload.team
            invitations = payload.invitations
            rebuildScreen(context.client())
        }
        ClientPlayNetworking.registerGlobalReceiver(InvitablePlayersPayload.TYPE) { payload, context ->
            invitablePlayers = payload.players
            rebuildScreen(context.client())
        }
        ClientPlayNetworking.registerGlobalReceiver(DirectoryPayload.TYPE) { payload, context ->
            directory = payload.teams
            rebuildScreen(context.client())
        }
        ClientPlayNetworking.registerGlobalReceiver(ClaimMapPayload.TYPE) { payload, context ->
            claimMap = payload.map
            rebuildScreen(context.client())
        }
        ClientPlayNetworking.registerGlobalReceiver(ZonesPayload.TYPE) { payload, context ->
            zones = payload.zones
            rebuildScreen(context.client())
        }
        ClientPlayNetworking.registerGlobalReceiver(TeamRefusalPayload.TYPE) { payload, context ->
            teamRefusal = payload.message
            rebuildScreen(context.client())
        }
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ ->
            library = NO_QUESTS
            completed = emptySet()
            counts = emptyMap()
            team = null
            invitations = emptyList()
            invitablePlayers = emptyList()
            directory = emptyList()
            claimMap = null
            zones = emptyList()
            teamRefusal = null
        }

        ClientTickEvents.END_CLIENT_TICK.register { client ->
            while (QuestInterfaceScreen.OPEN_KEY.consumeClick()) {
                if (client.screen == null) {
                    client.setScreen(QuestInterfaceScreen(library, completed, counts, ::abandon))
                }
            }
        }
    }
}
