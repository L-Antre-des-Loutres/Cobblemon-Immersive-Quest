package immersivequests.command

import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import immersivequests.ImmersiveQuests
import immersivequests.command.QuestCommands.players
import immersivequests.command.QuestCommands.thenPlayers
import immersivequests.model.Team
import immersivequests.storage.Teams
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import java.util.UUID

/**
 * `/immersivequests team`, for operators and data packs: any team, any player, also offline or `@s`, without invitations or confirmations.
 * The players involved are told like when players do it themselves.
 */
object TeamAdminCommands {
    private const val TEAM = "team"
    private const val NAME = "name"

    fun command(): LiteralArgumentBuilder<CommandSourceStack> = Commands.literal("team")
        .then(Commands.literal("list").executes(::list))
        .then(Commands.literal("info").then(teamArgument().executes(::info)))
        .then(QuestCommands.playerCommand("add") { then(teamArgument().executes(::add)) })
        .then(QuestCommands.playerCommand("remove") { executes(::remove) })
        .then(Commands.literal("disband").then(teamArgument().executes(::disband)))
        // Greedy, because a name can contain spaces
        .then(Commands.literal("rename").then(teamArgument().then(Commands.argument(NAME, StringArgumentType.greedyString()).executes(::rename))))
        .then(Commands.literal("transfer").then(teamArgument().thenPlayers { executes(::transfer) }))
        .then(Commands.literal("emblem").then(Commands.literal("reset").then(teamArgument().executes(::resetEmblem))))
        .then(Commands.literal("color").then(teamArgument().then(TeamCommands.colorArgument().executes(::color))))
        .then(
            Commands.literal("claimsettings").then(
                teamArgument().executes(::claimSettings).then(
                    ClaimCommands.settingArgument()
                        .then(Commands.literal(ClaimCommands.ON).executes { claimSetting(it, allowed = true) })
                        .then(Commands.literal(ClaimCommands.OFF).executes { claimSetting(it, allowed = false) })
                )
            )
        )

    // A name with spaces must be in quotes, since other arguments can follow. The suggestions add them
    private fun teamArgument() = Commands.argument(TEAM, StringArgumentType.string()).suggests { context, builder ->
        SharedSuggestionProvider.suggest(Teams.of(context.source.server).all.map { StringArgumentType.escapeIfRequired(it.name) }, builder)
    }

    /** The team that was typed. Says so and returns null if there is none. */
    private fun typedTeam(context: CommandContext<CommandSourceStack>): Team? {
        val name = StringArgumentType.getString(context, TEAM)
        val team = Teams.of(context.source.server).named(name)
        if (team == null) context.source.sendFailure(ImmersiveQuests.message("team.unknown_team", name))
        return team
    }

    private fun list(context: CommandContext<CommandSourceStack>): Int {
        val server = context.source.server
        val teams = Teams.of(server).all
        describeList(teams) { nameOf(server, it) }.forEach { line -> context.source.sendSuccess({ line }, false) }
        return teams.size
    }

    /** One line per team, in the order they were created, under a heading. */
    internal fun describeList(teams: Collection<Team>, name: (UUID) -> String): List<Component> =
        if (teams.isEmpty()) listOf(ImmersiveQuests.message("team.list_empty"))
        else listOf(ImmersiveQuests.message("team.list_heading", teams.size)) + teams.map {
            ImmersiveQuests.message("team.list_entry", it.coloredName(), name(it.leader), it.members.size).withStyle(ChatFormatting.GRAY)
        }

    private fun info(context: CommandContext<CommandSourceStack>): Int {
        val team = typedTeam(context) ?: return 0
        val server = context.source.server
        TeamCommands.describe(team, { nameOf(server, it) }, { server.playerList.getPlayer(it) != null })
            .forEach { line -> context.source.sendSuccess({ line }, false) }
        return team.members.size
    }

    /** Also drops the player's invitations, like accepting one. */
    private fun add(context: CommandContext<CommandSourceStack>): Int {
        val team = typedTeam(context) ?: return 0
        val source = context.source
        val teams = Teams.of(source.server)
        return players(context).count { player ->
            val current = teams.of(player.id)
            if (current != null) {
                source.sendFailure(ImmersiveQuests.message("team.player_in_named_team", player.name, current.name))
                return@count false
            }
            teams.add(team.id, player.id)
            source.server.playerList.getPlayer(player.id)?.sendSystemMessage(ImmersiveQuests.message("team.you_were_added", team.name))
            TeamCommands.tellMembers(source.server, team, ImmersiveQuests.message("team.member_joined", player.name))
            source.sendSuccess({ ImmersiveQuests.message("team.added", player.name, team.name) }, true)
            true
        }
    }

    /** Like leaving: the oldest member leads when the leader is removed, and the team is deleted when it has no members left. */
    private fun remove(context: CommandContext<CommandSourceStack>): Int {
        val source = context.source
        val server = source.server
        val teams = Teams.of(server)
        return players(context).count { player ->
            val team = teams.leave(player.id)
            if (team == null) {
                source.sendFailure(ImmersiveQuests.message("team.player_no_team", player.name))
                return@count false
            }
            server.playerList.getPlayer(player.id)?.sendSystemMessage(ImmersiveQuests.message("team.you_were_removed", team.name))
            val remaining = teams.byId(team.id)
            if (remaining != null) {
                TeamCommands.tellMembers(server, remaining, ImmersiveQuests.message("team.member_removed", player.name))
                if (remaining.leader != team.leader) {
                    TeamCommands.tellMembers(server, remaining, ImmersiveQuests.message("team.new_leader", nameOf(server, remaining.leader)))
                }
            }
            val message = if (remaining == null) "team.removed_deleted" else "team.removed"
            source.sendSuccess({ ImmersiveQuests.message(message, player.name, team.name) }, true)
            true
        }
    }

    private fun disband(context: CommandContext<CommandSourceStack>): Int {
        val team = typedTeam(context) ?: return 0
        Teams.of(context.source.server).disband(team.id)
        TeamCommands.tellMembers(context.source.server, team, ImmersiveQuests.message("team.disbanded", team.name))
        context.source.sendSuccess({ ImmersiveQuests.message("team.disbanded_by_operator", team.name) }, true)
        return 1
    }

    private fun rename(context: CommandContext<CommandSourceStack>): Int {
        val team = typedTeam(context) ?: return 0
        val name = StringArgumentType.getString(context, NAME)
        val source = context.source
        val teams = Teams.of(source.server)
        val refusal = TeamCommands.nameChangeRefusal(teams, team, name)
        if (refusal != null) {
            source.sendFailure(refusal)
            return 0
        }

        teams.rename(team.id, name)
        TeamCommands.tellMembers(source.server, team, ImmersiveQuests.message("team.now_named", name))
        source.sendSuccess({ ImmersiveQuests.message("team.renamed_by_operator", team.name, name) }, true)
        return 1
    }

    /** For an emblem that should not be shown: the team shows its leader's head again. */
    private fun resetEmblem(context: CommandContext<CommandSourceStack>): Int {
        val team = typedTeam(context) ?: return 0
        val source = context.source
        if (!Teams.of(source.server).setEmblem(team.id, null)) {
            source.sendFailure(ImmersiveQuests.message("team.no_emblem", team.name))
            return 0
        }
        TeamCommands.tellMembers(source.server, team, ImmersiveQuests.message("team.emblem_reset"))
        source.sendSuccess({ ImmersiveQuests.message("team.emblem_reset_by_operator", team.name) }, true)
        return 1
    }

    /** Members are not told, like when their leader does it. */
    private fun color(context: CommandContext<CommandSourceStack>): Int {
        val team = typedTeam(context) ?: return 0
        val source = context.source
        val (color, refusal) = TeamCommands.colorChange(team, StringArgumentType.getString(context, "color"))
        if (refusal != null) {
            source.sendFailure(refusal)
            return 0
        }
        Teams.of(source.server).setColor(team.id, color)
        val message = if (color == null) ImmersiveQuests.message("team.color_removed_by_operator", team.name)
            else ImmersiveQuests.message("team.color_set_by_operator", team.name, Team.colorSample(color))
        source.sendSuccess({ message }, true)
        return 1
    }

    private fun claimSettings(context: CommandContext<CommandSourceStack>): Int {
        val team = typedTeam(context) ?: return 0
        ClaimCommands.describeSettings(team, ImmersiveQuests.message("team.claim_settings_of", team.name))
            .forEach { line -> context.source.sendSuccess({ line }, false) }
        return 1
    }

    /** Members are not told, like when their leader does it. */
    private fun claimSetting(context: CommandContext<CommandSourceStack>, allowed: Boolean): Int {
        val team = typedTeam(context) ?: return 0
        val source = context.source
        val (setting, refusal) = ClaimCommands.settingChange(team, StringArgumentType.getString(context, ClaimCommands.SETTING), allowed)
        if (setting == null || refusal != null) {
            source.sendFailure(refusal ?: Component.empty())
            return 0
        }
        Teams.of(source.server).setAllowed(team.id, setting, allowed)
        val key = if (allowed) "team.claim_setting_allowed_by_operator" else "team.claim_setting_forbidden_by_operator"
        source.sendSuccess({ ImmersiveQuests.message(key, setting.displayName(), team.name) }, true)
        return 1
    }

    private fun transfer(context: CommandContext<CommandSourceStack>): Int {
        val team = typedTeam(context) ?: return 0
        val source = context.source
        val teams = Teams.of(source.server)
        return players(context).count { player ->
            val refusal = transferRefusal(teams.byId(team.id)!!, player.id, player.name)
            if (refusal != null) {
                source.sendFailure(refusal)
                return@count false
            }
            teams.transfer(team.id, player.id)
            TeamCommands.tellMembers(source.server, team, ImmersiveQuests.message("team.new_leader", player.name))
            source.sendSuccess({ ImmersiveQuests.message("team.transferred", player.name, team.name) }, true)
            true
        }
    }

    /** Why this player cannot become the leader of [team], or null if they can. */
    internal fun transferRefusal(team: Team, player: UUID, playerName: String): Component? = when {
        player !in team.members -> ImmersiveQuests.message("team.not_member_of", playerName, team.name)
        player == team.leader -> ImmersiveQuests.message("team.already_leader_of", playerName, team.name)
        else -> null
    }

    private fun nameOf(server: MinecraftServer, player: UUID) = TeamCommands.nameOf(server, player)
}
