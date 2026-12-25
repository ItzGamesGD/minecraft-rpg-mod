package dev.itzgamesgd.rpgmod.core.profile;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** For operators: {@code /rpgmod unlock give|take <players> <name>}, for example {@code bandit_chief_down}. */
public final class UnlockCommands {
    private UnlockCommands() {
    }

    public static void install() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> register(dispatcher));
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("unlock").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("give").then(Commands.argument("players", EntityArgument.players())
                        .then(Commands.argument("name", StringArgumentType.word()).executes(c -> set(c, true)))))
                .then(Commands.literal("take").then(Commands.argument("players", EntityArgument.players())
                        .then(Commands.argument("name", StringArgumentType.word()).executes(c -> set(c, false)))))));
    }

    private static int set(CommandContext<CommandSourceStack> c, boolean give) throws CommandSyntaxException {
        var players = EntityArgument.getPlayers(c, "players");
        String name = StringArgumentType.getString(c, "name");
        for (ServerPlayer player : players) {
            PlayerProfiles.of(c.getSource().getServer()).update(player.getUUID(), p -> give ? p.withUnlock(name) : p.withoutUnlock(name));
        }
        c.getSource().sendSuccess(() -> Component.translatable(give ? "message.rpgmod.unlock.given" : "message.rpgmod.unlock.taken", name, players.size()), true);
        return players.size();
    }
}
