package dev.itzgamesgd.rpgmod.gear.rune;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;

/** For operators: {@code /rpgmod rune give <players> <rune>} and {@code /rpgmod rune clear <players>}. */
final class RuneCommands {
    private RuneCommands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher, Runes runes) {
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("rune").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("give").then(Commands.argument("players", EntityArgument.players())
                        .then(Commands.argument("rune", StringArgumentType.word()).suggests((c, builder) -> SharedSuggestionProvider.suggest(runes.ids(), builder)).executes(c -> {
                            String rune = StringArgumentType.getString(c, "rune");
                            if (runes.rune(rune).isEmpty()) {
                                c.getSource().sendFailure(Component.translatable("message.rpgmod.rune.unknown", rune));
                                return 0;
                            }
                            var players = EntityArgument.getPlayers(c, "players");
                            players.forEach(player -> runes.give(player, rune));
                            return players.size();
                        }))))
                .then(Commands.literal("clear").then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                    var players = EntityArgument.getPlayers(c, "players");
                    players.forEach(runes::clear);
                    c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.rune.cleared", players.size()), true);
                    return players.size();
                })))));
    }
}
