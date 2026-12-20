package immersivequests.command

import com.mojang.authlib.GameProfile
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import immersivequests.ImmersiveQuests
import immersivequests.model.Base
import immersivequests.model.Emblem
import immersivequests.model.Team
import immersivequests.storage.Teams
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.commands.arguments.GameProfileArgument
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentUtils
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.MutableComponent
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.util.UUID

/**
 * `/iqteams`, open to every player, unlike `/immersivequests`. Each player acts on their own team.
 * The public functions below the commands are also used by the tablet. They return why nothing was done, or null.
 */
object TeamCommands {
    private const val COMMAND = "iqteams"
    private const val NAME = "name"
    private const val PLAYER = "player"
    private const val TEAM = "team"
    private const val CONFIRM = "confirm"
    private const val COLOR = "color"
    internal const val RESET = "reset"

    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.register(
            Commands.literal(COMMAND)
                // Greedy, because a name can contain spaces
                .then(Commands.literal("create").then(Commands.argument(NAME, StringArgumentType.greedyString()).executes(::create)))
                .then(
                    Commands.literal("leave")
                        .executes { leave(it, confirmed = false) }
                        .then(Commands.literal(CONFIRM).executes { leave(it, confirmed = true) })
                )
                .then(Commands.literal("info").executes(::info).then(teamArgument().executes(::infoOf)))
                .then(Commands.literal("list").executes(::list))
                .then(Commands.literal("setbase").executes(::setBase))
                // Also players who are offline, as long as Minecraft knows their name
                .then(Commands.literal("invite").then(Commands.argument(PLAYER, GameProfileArgument.gameProfile()).executes(::invite)))
                .then(Commands.literal("uninvite").then(Commands.argument(PLAYER, StringArgumentType.word()).suggests { context, builder ->
                    val player = context.source.player
                    val team = player?.let { Teams.of(context.source.server).of(it.uuid) }
                    SharedSuggestionProvider.suggest(team?.invited.orEmpty().map { nameOf(context.source.server, it) }, builder)
                }.executes(::uninvite)))
                .then(Commands.literal("accept").then(invitationArgument().executes { answer(it, accepted = true) }))
                .then(Commands.literal("decline").then(invitationArgument().executes { answer(it, accepted = false) }))
                .then(Commands.literal("kick").then(memberArgument().executes(::kick)))
                .then(
                    Commands.literal("transfer").then(
                        memberArgument()
                            .executes { transfer(it, confirmed = false) }
                            .then(Commands.literal(CONFIRM).executes { transfer(it, confirmed = true) })
                    )
                )
                .then(Commands.literal("rename").then(Commands.argument(NAME, StringArgumentType.greedyString()).executes(::rename)))
                .then(Commands.literal("color").then(colorArgument().executes(::color)))
                .then(ClaimCommands.claim())
                .then(ClaimCommands.unclaim())
                .then(ClaimCommands.list())
                .then(ClaimCommands.settings())
        )
    }

    // The other members of the player's team, by name since they may be offline
    private fun memberArgument() = Commands.argument(PLAYER, StringArgumentType.word()).suggests { context, builder ->
        val player = context.source.player
        val team = player?.let { Teams.of(context.source.server).of(it.uuid) }
        SharedSuggestionProvider.suggest(team?.members.orEmpty().filter { it != player?.uuid }.map { nameOf(context.source.server, it) }, builder)
    }

    /** The member of the player's team with the name typed in [PLAYER], and their name as it is written, or the typed name if there is none. */
    private fun typedMember(context: CommandContext<CommandSourceStack>): Pair<UUID?, String> {
        val typed = StringArgumentType.getString(context, PLAYER)
        val server = context.source.server
        val member = Teams.of(server).of(context.source.playerOrException.uuid)?.members?.find { nameOf(server, it).equals(typed, ignoreCase = true) }
        return member to (member?.let { nameOf(server, it) } ?: typed)
    }

    // Greedy, because "#" cannot be in a word
    internal fun colorArgument() = Commands.argument(COLOR, StringArgumentType.greedyString()).suggests { _, builder ->
        SharedSuggestionProvider.suggest(listOf(RESET, "#"), builder)
    }

    // Every team. Greedy, because a name can contain spaces
    private fun teamArgument() = Commands.argument(TEAM, StringArgumentType.greedyString()).suggests { context, builder ->
        SharedSuggestionProvider.suggest(Teams.of(context.source.server).all.map { it.name }, builder)
    }

    // The teams that invited the player. Greedy, because a name can contain spaces
    private fun invitationArgument() = Commands.argument(TEAM, StringArgumentType.greedyString()).suggests { context, builder ->
        val player = context.source.player
        val teams = player?.let { Teams.of(context.source.server).invitationsOf(it.uuid) }.orEmpty()
        SharedSuggestionProvider.suggest(teams.map { it.name }, builder)
    }

    /** Runs [action] for the player of the command, says how it went, and returns 1 if it was done. */
    private fun run(context: CommandContext<CommandSourceStack>, success: Component, action: (ServerPlayer) -> Component?): Int {
        val source = context.source
        val refusal = action(source.playerOrException)
        if (refusal == null) source.sendSuccess({ success }, false) else source.sendFailure(refusal)
        return if (refusal == null) 1 else 0
    }

    private fun create(context: CommandContext<CommandSourceStack>): Int {
        val name = StringArgumentType.getString(context, NAME)
        return run(context, ImmersiveQuests.message("team.created", name)) { create(it, name) }
    }

    /** Makes the player the leader of a new team. */
    fun create(player: ServerPlayer, name: String): Component? {
        val teams = Teams.of(player.server)
        val refusal = createRefusal(teams, player.uuid, name)
        if (refusal == null) teams.create(name, player.uuid)
        return refusal
    }

    /** Why this player cannot create a team with this name, or null if they can. */
    internal fun createRefusal(teams: Teams, player: UUID, name: String): Component? =
        teams.of(player)?.let { ImmersiveQuests.message("team.already_in_team", it.name) }
            ?: Team.nameRefusal(name)
            ?: teams.named(name)?.let { ImmersiveQuests.message("team.name_taken", it.name) }

    /** The last member must confirm, since the team is then deleted. */
    private fun leave(context: CommandContext<CommandSourceStack>, confirmed: Boolean): Int {
        val source = context.source
        val player = source.playerOrException
        val teams = Teams.of(source.server)
        val team = teams.of(player.uuid)
        if (team == null) {
            source.sendFailure(ImmersiveQuests.message("team.no_team"))
            return 0
        }
        if (team.members.size == 1 && !confirmed) {
            source.sendFailure(ImmersiveQuests.message("team.confirm_leave", team.name, "/$COMMAND leave $CONFIRM"))
            return 0
        }

        leave(player)
        val message = if (teams.byId(team.id) == null) "team.left_deleted" else "team.left"
        source.sendSuccess({ ImmersiveQuests.message(message, team.name) }, false)
        return 1
    }

    /** Takes the player out of their team and tells the members still online, also about a new leader. Never asks for a confirmation. */
    fun leave(player: ServerPlayer): Component? {
        val server = player.server
        val teams = Teams.of(server)
        val team = teams.leave(player.uuid) ?: return ImmersiveQuests.message("team.no_team")
        val remaining = teams.byId(team.id) ?: return null
        tellMembers(server, remaining, ImmersiveQuests.message("team.member_left", player.gameProfile.name))
        if (remaining.leader != team.leader) {
            tellMembers(server, remaining, ImmersiveQuests.message("team.new_leader", nameOf(server, remaining.leader)))
        }
        return null
    }

    private fun invite(context: CommandContext<CommandSourceStack>): Int =
        GameProfileArgument.getGameProfiles(context, PLAYER).sumOf { invited ->
            run(context, ImmersiveQuests.message("team.invited", invited.name)) { invite(it, invited) }
        }

    /** Invites a player to the leader's team, and shows them the invitation with Accept and Decline buttons if they are online. */
    fun invite(leader: ServerPlayer, invited: GameProfile): Component? {
        val server = leader.server
        val teams = Teams.of(server)
        val refusal = inviteRefusal(teams, leader.uuid, invited.id, invited.name)
        if (refusal != null) return refusal

        val team = teams.of(leader.uuid)!!
        teams.invite(team.id, invited.id)
        server.playerList.getPlayer(invited.id)?.sendSystemMessage(invitation(leader.gameProfile.name, team))
        return null
    }

    /** Why this player cannot invite that one, or null if they can. */
    internal fun inviteRefusal(teams: Teams, leader: UUID, invited: UUID, invitedName: String): Component? {
        val team = teams.of(leader) ?: return ImmersiveQuests.message("team.no_team")
        return when {
            team.leader != leader -> ImmersiveQuests.message("team.not_leader")
            invited in team.members -> ImmersiveQuests.message("team.already_member", invitedName)
            teams.of(invited) != null -> ImmersiveQuests.message("team.player_in_team", invitedName)
            invited in team.invited -> ImmersiveQuests.message("team.already_invited", invitedName)
            else -> null
        }
    }

    /** "Red invited you to join team "Red Rockets". [Accept] [Decline]", the buttons running the commands, the team in its colour. */
    internal fun invitation(leader: String, team: Team): Component {
        fun button(answer: String, color: ChatFormatting): MutableComponent =
            ImmersiveQuests.message("team.${answer}_button").withStyle(color).withStyle {
                it.withClickEvent(ClickEvent(ClickEvent.Action.RUN_COMMAND, "/$COMMAND $answer ${team.name}"))
                    .withHoverEvent(HoverEvent(HoverEvent.Action.SHOW_TEXT, ImmersiveQuests.message("team.${answer}_hover", team.coloredName())))
            }
        return ImmersiveQuests.message(
            "team.invitation", leader, team.coloredName(), button("accept", ChatFormatting.GREEN), button("decline", ChatFormatting.RED),
        )
    }

    private fun uninvite(context: CommandContext<CommandSourceStack>): Int {
        val typed = StringArgumentType.getString(context, PLAYER)
        val server = context.source.server
        val leader = context.source.playerOrException
        // By name, since the invited player may be offline
        val invited = Teams.of(server).of(leader.uuid)?.invited?.find { nameOf(server, it).equals(typed, ignoreCase = true) }
        val name = invited?.let { nameOf(server, it) } ?: typed
        return run(context, ImmersiveQuests.message("team.uninvited", name)) { uninvite(it, invited, name) }
    }

    /** Cancels an invitation of the leader's team. [invited] is null for a player who is not known. */
    fun uninvite(leader: ServerPlayer, invited: UUID?, invitedName: String): Component? {
        val teams = Teams.of(leader.server)
        val team = teams.of(leader.uuid) ?: return ImmersiveQuests.message("team.no_team")
        return when {
            team.leader != leader.uuid -> ImmersiveQuests.message("team.not_leader")
            invited == null || !teams.uninvite(team.id, invited) -> ImmersiveQuests.message("team.not_invited", invitedName)
            else -> null
        }
    }

    private fun answer(context: CommandContext<CommandSourceStack>, accepted: Boolean): Int {
        val typed = StringArgumentType.getString(context, TEAM)
        val team = Teams.of(context.source.server).named(typed)
        val name = team?.name ?: typed
        return if (accepted) run(context, ImmersiveQuests.message("team.joined", name)) { accept(it, team, name) }
        else run(context, ImmersiveQuests.message("team.declined", name)) { decline(it, team, name) }
    }

    /** Joins a team that invited the player, and tells its members online. [team] is null for one that does not exist. */
    fun accept(player: ServerPlayer, team: Team?, teamName: String): Component? {
        val teams = Teams.of(player.server)
        teams.of(player.uuid)?.let { return ImmersiveQuests.message("team.already_in_team", it.name) }
        if (team == null || !teams.join(team.id, player.uuid)) return ImmersiveQuests.message("team.no_invitation", teamName)
        val joined = teams.byId(team.id)!!
        tellMembers(player.server, joined, ImmersiveQuests.message("team.member_joined", player.gameProfile.name), except = player.uuid)
        return null
    }

    private fun kick(context: CommandContext<CommandSourceStack>): Int {
        val (member, name) = typedMember(context)
        return run(context, ImmersiveQuests.message("team.kicked", name)) { kick(it, member, name) }
    }

    /** Takes a member out of the leader's team, and tells them and the other members online. [member] is null for a player not in the team. */
    fun kick(leader: ServerPlayer, member: UUID?, memberName: String): Component? {
        val server = leader.server
        val teams = Teams.of(server)
        memberRefusal(teams, leader.uuid, member, memberName, "team.cannot_kick_self")?.let { return it }
        val team = teams.of(leader.uuid)!!
        teams.kick(team.id, member!!)
        server.playerList.getPlayer(member)?.sendSystemMessage(ImmersiveQuests.message("team.you_were_kicked", team.name))
        tellMembers(server, teams.byId(team.id)!!, ImmersiveQuests.message("team.member_kicked", memberName), except = leader.uuid)
        return null
    }

    /**
     * Why the leader cannot kick or make leader this player, or null if they can. [self] is the message when they chose themselves.
     * [member] is null for a player not in the team.
     */
    internal fun memberRefusal(teams: Teams, leader: UUID, member: UUID?, memberName: String, self: String): Component? {
        val team = teams.of(leader) ?: return ImmersiveQuests.message("team.no_team")
        return when {
            team.leader != leader -> ImmersiveQuests.message("team.not_leader")
            member == leader -> ImmersiveQuests.message(self, "/$COMMAND leave")
            member == null || member !in team.members -> ImmersiveQuests.message("team.not_member", memberName)
            else -> null
        }
    }

    /** The leader must confirm, since only the new leader can give the role back. */
    private fun transfer(context: CommandContext<CommandSourceStack>, confirmed: Boolean): Int {
        val (member, name) = typedMember(context)
        val source = context.source
        val leader = source.playerOrException
        val teams = Teams.of(source.server)
        val refusal = memberRefusal(teams, leader.uuid, member, name, "team.already_leader")
            ?: if (confirmed) null
            else ImmersiveQuests.message("team.confirm_transfer", name, teams.of(leader.uuid)!!.name, "/$COMMAND transfer $name $CONFIRM")
        if (refusal != null) {
            source.sendFailure(refusal)
            return 0
        }
        // The members online are told, the leader too
        return if (transfer(leader, member, name) == null) 1 else 0
    }

    /** Makes another member the leader, and tells the members online. Never asks for a confirmation. [member] is null for a player not in the team. */
    fun transfer(leader: ServerPlayer, member: UUID?, memberName: String): Component? {
        val teams = Teams.of(leader.server)
        memberRefusal(teams, leader.uuid, member, memberName, "team.already_leader")?.let { return it }
        val team = teams.of(leader.uuid)!!
        teams.transfer(team.id, member!!)
        tellMembers(leader.server, teams.byId(team.id)!!, ImmersiveQuests.message("team.new_leader", memberName))
        return null
    }

    private fun rename(context: CommandContext<CommandSourceStack>): Int {
        val name = StringArgumentType.getString(context, NAME)
        return run(context, ImmersiveQuests.message("team.renamed", name)) { rename(it, name) }
    }

    /** Renames the leader's team, and tells the other members online. */
    fun rename(leader: ServerPlayer, name: String): Component? {
        val teams = Teams.of(leader.server)
        renameRefusal(teams, leader.uuid, name)?.let { return it }
        val team = teams.of(leader.uuid)!!
        teams.rename(team.id, name)
        tellMembers(leader.server, team, ImmersiveQuests.message("team.now_named", name), except = leader.uuid)
        return null
    }

    /** Leader only. Null, or an emblem without any visible pixel, shows the leader's head again. Members are not told: their tablet shows it. */
    fun setEmblem(leader: ServerPlayer, emblem: Emblem?): Component? {
        val teams = Teams.of(leader.server)
        val team = teams.of(leader.uuid) ?: return ImmersiveQuests.message("team.no_team")
        if (team.leader != leader.uuid) return ImmersiveQuests.message("team.not_leader")
        teams.setEmblem(team.id, emblem?.takeUnless { it.isEmpty })
        return null
    }

    private fun color(context: CommandContext<CommandSourceStack>): Int {
        val text = StringArgumentType.getString(context, COLOR)
        val success = Team.parseColor(text.trim())?.let { ImmersiveQuests.message("team.color_set", Team.colorSample(it)) }
            ?: ImmersiveQuests.message("team.color_removed")
        return run(context, success) { setColor(it, text) }
    }

    /** Leader only. [text] is a colour like `#FF8800`, or `reset` or nothing to have none. Members are not told: their tablet shows it. */
    fun setColor(leader: ServerPlayer, text: String): Component? {
        val teams = Teams.of(leader.server)
        val team = teams.of(leader.uuid) ?: return ImmersiveQuests.message("team.no_team")
        if (team.leader != leader.uuid) return ImmersiveQuests.message("team.not_leader")
        val (color, refusal) = colorChange(team, text)
        if (refusal == null) teams.setColor(team.id, color)
        return refusal
    }

    /** The colour [text] gives [team], like `#FF8800`, or null for `reset` or nothing; and why it cannot, or null if it can. */
    internal fun colorChange(team: Team, text: String): Pair<Int?, Component?> {
        val trimmed = text.trim()
        val color = if (trimmed.isEmpty() || trimmed.equals(RESET, ignoreCase = true)) null
            else Team.parseColor(trimmed) ?: return null to ImmersiveQuests.message("team.invalid_color", trimmed, RESET)
        return color to when {
            color == null && team.color == null -> ImmersiveQuests.message("team.no_color", team.name)
            color != null && color == team.color -> ImmersiveQuests.message("team.same_color", team.name, Team.colorSample(color))
            else -> null
        }
    }

    /** Why the player cannot give their team this name, or null if they can. */
    internal fun renameRefusal(teams: Teams, leader: UUID, name: String): Component? {
        val team = teams.of(leader) ?: return ImmersiveQuests.message("team.no_team")
        return if (team.leader != leader) ImmersiveQuests.message("team.not_leader") else nameChangeRefusal(teams, team, name)
    }

    /** Why [team] cannot take this name, or null if it can. Changing only the case is allowed. */
    internal fun nameChangeRefusal(teams: Teams, team: Team, name: String): Component? =
        if (team.name == name) ImmersiveQuests.message("team.same_name", name)
        else Team.nameRefusal(name) ?: teams.named(name)?.takeIf { it.id != team.id }?.let { ImmersiveQuests.message("team.name_taken", it.name) }

    /** Declines an invitation. [team] is null for one that does not exist. */
    fun decline(player: ServerPlayer, team: Team?, teamName: String): Component? =
        if (team != null && Teams.of(player.server).uninvite(team.id, player.uuid)) null
        else ImmersiveQuests.message("team.no_invitation", teamName)

    private fun info(context: CommandContext<CommandSourceStack>): Int {
        val source = context.source
        val player = source.playerOrException
        val team = Teams.of(source.server).of(player.uuid)
        if (team == null) {
            source.sendFailure(ImmersiveQuests.message("team.no_team"))
            return 0
        }

        val server = source.server
        describe(team, { nameOf(server, it) }, { server.playerList.getPlayer(it) != null }).forEach { line -> source.sendSuccess({ line }, false) }
        return team.members.size
    }

    /** Any team, like in the directory: its invitations only for its own members. */
    private fun infoOf(context: CommandContext<CommandSourceStack>): Int {
        val source = context.source
        val server = source.server
        val name = StringArgumentType.getString(context, TEAM)
        val team = Teams.of(server).named(name)
        if (team == null) {
            source.sendFailure(ImmersiveQuests.message("team.unknown_team", name))
            return 0
        }
        val shown = if (source.player?.uuid in team.members) team else team.copy(invited = emptyList())
        describe(shown, { nameOf(server, it) }, { server.playerList.getPlayer(it) != null }).forEach { line -> source.sendSuccess({ line }, false) }
        return team.members.size
    }

    /** The directory, in the chat. */
    private fun list(context: CommandContext<CommandSourceStack>): Int {
        val server = context.source.server
        val teams = Teams.of(server).all
        directory(teams) { nameOf(server, it) }.forEach { line -> context.source.sendSuccess({ line }, false) }
        return teams.size
    }

    /** One line per team, in the order they were created, under a heading: its name in its colour, leader, member count and base. */
    internal fun directory(teams: Collection<Team>, name: (UUID) -> String): List<Component> =
        if (teams.isEmpty()) listOf(ImmersiveQuests.message("team.list_empty"))
        else listOf(ImmersiveQuests.message("team.list_heading", teams.size)) + teams.map {
            ImmersiveQuests.message("team.directory_entry", it.coloredName(), name(it.leader), it.members.size, baseOf(it))
                .withStyle(ChatFormatting.GRAY)
        }

    private fun baseOf(team: Team): Component = team.base?.describe() ?: ImmersiveQuests.message("team.no_base")

    private fun setBase(context: CommandContext<CommandSourceStack>): Int {
        val player = context.source.playerOrException
        return run(context, ImmersiveQuests.message("team.base_set", baseAt(player).describe())) { setBase(it) }
    }

    /** Leader only: the block they stand in becomes the team's base. Members are not told: their tablet shows it. */
    fun setBase(leader: ServerPlayer): Component? {
        val teams = Teams.of(leader.server)
        val team = teams.of(leader.uuid) ?: return ImmersiveQuests.message("team.no_team")
        return when {
            team.leader != leader.uuid -> ImmersiveQuests.message("team.not_leader")
            !teams.setBase(team.id, baseAt(leader)) -> ImmersiveQuests.message("team.same_base")
            else -> null
        }
    }

    /** The block the player stands in. */
    internal fun baseAt(player: ServerPlayer): Base =
        player.blockPosition().let { Base(player.level().dimension().location(), it.x, it.y, it.z) }

    /**
     * Its name in its colour, leader, members in the order they joined, base, and the players invited if any.
     * Players online are white, the others gray.
     */
    internal fun describe(team: Team, name: (UUID) -> String, online: (UUID) -> Boolean): List<Component> {
        fun player(id: UUID) = Component.literal(name(id)).withStyle(if (online(id)) ChatFormatting.WHITE else ChatFormatting.GRAY)
        fun players(ids: List<UUID>) = ComponentUtils.formatList(ids, Component.literal(", "), ::player)
        return listOfNotNull(
            ImmersiveQuests.message("team.info_name", team.coloredName()),
            ImmersiveQuests.message("team.info_leader", player(team.leader)),
            ImmersiveQuests.message("team.info_members", team.members.size, players(team.members)),
            ImmersiveQuests.message("team.info_base", baseOf(team)),
            if (team.invited.isEmpty()) null else ImmersiveQuests.message("team.info_invited", team.invited.size, players(team.invited)),
        )
    }

    internal fun tellMembers(server: MinecraftServer, team: Team, message: Component, except: UUID? = null) =
        team.members.filter { it != except }.forEach { server.playerList.getPlayer(it)?.sendSystemMessage(message) }

    /** Also for players who are offline, as long as the server has seen them. */
    fun nameOf(server: MinecraftServer, player: UUID): String =
        server.playerList.getPlayer(player)?.gameProfile?.name
            ?: server.profileCache?.get(player)?.orElse(null)?.name
            ?: player.toString()
}
