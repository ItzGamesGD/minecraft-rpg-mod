package dev.itzgamesgd.rpgmod.zone.barrier;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** For operators: {@code /rpgmod barrier open|close <players>} opens or closes every barrier for them. */
public final class BarrierCommands {
    private BarrierCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("barrier").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("open").then(Commands.argument("players", EntityArgument.players()).executes(c -> set(c, true))))
                .then(Commands.literal("close").then(Commands.argument("players", EntityArgument.players()).executes(c -> set(c, false))))));
    }

    private static int set(CommandContext<CommandSourceStack> c, boolean open) throws CommandSyntaxException {
        var players = EntityArgument.getPlayers(c, "players");
        for (ServerPlayer player : players) {
            Barriers.folder().all().values().forEach(barrier -> {
                if (open) Barriers.open(player, barrier);
                else Barriers.close(player, barrier);
            });
        }
        int count = players.size();
        c.getSource().sendSuccess(() -> Component.literal((open ? "Opened" : "Closed") + " the barriers for " + count + " player(s)."), true);
        return count;
    }
}
