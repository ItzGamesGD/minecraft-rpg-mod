package dev.itzgamesgd.rpgmod.level.growth;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.function.ObjIntConsumer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** For operators: {@code /rpgmod level set <players> <level>}, which also frees every point, and {@code give <players> <experience>}. */
final class GrowthCommands {
    private GrowthCommands() {
    }

    static void install(PlayerGrowth growth) {
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("rpgmod")
                .then(Commands.literal("level").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("set").then(Commands.argument("players", EntityArgument.players())
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(c -> run(c, "set", growth::set)))))
                        .then(Commands.literal("give").then(Commands.argument("players", EntityArgument.players())
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(c -> run(c, "given", growth::give))))))));
    }

    private static int run(CommandContext<CommandSourceStack> c, String done, ObjIntConsumer<ServerPlayer> what) throws CommandSyntaxException {
        var players = EntityArgument.getPlayers(c, "players");
        int amount = IntegerArgumentType.getInteger(c, "amount");
        for (ServerPlayer player : players) what.accept(player, amount);
        c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.growth." + done, amount, players.size()), true);
        return players.size();
    }
}
