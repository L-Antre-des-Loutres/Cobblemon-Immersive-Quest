package immersivequests.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import immersivequests.ImmersiveQuests
import immersivequests.model.Team
import immersivequests.storage.Teams
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentUtils
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.util.UUID

/** `/iqteams`, open to every player, unlike `/immersivequests`. Each player acts on their own team. */
object TeamCommands {
    private const val COMMAND = "iqteams"
    private const val NAME = "name"
    private const val CONFIRM = "confirm"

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
                .then(Commands.literal("info").executes(::info))
        )
    }

    private fun create(context: CommandContext<CommandSourceStack>): Int {
        val source = context.source
        val player = source.playerOrException
        val name = StringArgumentType.getString(context, NAME)
        val teams = Teams.of(source.server)
        val refusal = createRefusal(teams, player.uuid, name)
        if (refusal != null) {
            source.sendFailure(refusal)
            return 0
        }

        teams.create(name, player.uuid)
        source.sendSuccess({ ImmersiveQuests.message("team.created", name) }, false)
        return 1
    }

    /** Why this player cannot create a team with this name, or null if they can. */
    internal fun createRefusal(teams: Teams, player: UUID, name: String): Component? =
        teams.of(player)?.let { ImmersiveQuests.message("team.already_in_team", it.name) }
            ?: Team.nameRefusal(name)
            ?: teams.named(name)?.let { ImmersiveQuests.message("team.name_taken", it.name) }

    /** The last member must confirm, since the team is then deleted. The members still online are told. */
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

        leave(source.server, player)
        val message = if (teams.byId(team.id) == null) "team.left_deleted" else "team.left"
        source.sendSuccess({ ImmersiveQuests.message(message, team.name) }, false)
        return 1
    }

    /**
     * Takes the player out of their team and tells the members still online, also about a new leader.
     * Returns the team as it was before, or null if they had none. Used by the command and the tablet.
     */
    fun leave(server: MinecraftServer, player: ServerPlayer): Team? {
        val teams = Teams.of(server)
        val team = teams.leave(player.uuid) ?: return null
        val remaining = teams.byId(team.id) ?: return team
        tellMembers(server, remaining, ImmersiveQuests.message("team.member_left", player.gameProfile.name))
        if (remaining.leader != team.leader) {
            tellMembers(server, remaining, ImmersiveQuests.message("team.new_leader", nameOf(server, remaining.leader)))
        }
        return team
    }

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

    /** Its name, leader and members in the order they joined. Players online are white, the others gray. */
    internal fun describe(team: Team, name: (UUID) -> String, online: (UUID) -> Boolean): List<Component> {
        fun player(id: UUID) = Component.literal(name(id)).withStyle(if (online(id)) ChatFormatting.WHITE else ChatFormatting.GRAY)
        return listOf(
            ImmersiveQuests.message("team.info_name", team.name),
            ImmersiveQuests.message("team.info_leader", player(team.leader)),
            ImmersiveQuests.message("team.info_members", team.members.size, ComponentUtils.formatList(team.members, Component.literal(", "), ::player)),
        )
    }

    private fun tellMembers(server: MinecraftServer, team: Team, message: Component) =
        team.members.forEach { server.playerList.getPlayer(it)?.sendSystemMessage(message) }

    /** Also for players who are offline, as long as the server has seen them. */
    fun nameOf(server: MinecraftServer, player: UUID): String =
        server.playerList.getPlayer(player)?.gameProfile?.name
            ?: server.profileCache?.get(player)?.orElse(null)?.name
            ?: player.toString()
}
