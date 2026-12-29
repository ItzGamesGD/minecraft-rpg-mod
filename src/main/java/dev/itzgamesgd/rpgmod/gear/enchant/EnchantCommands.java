package dev.itzgamesgd.rpgmod.gear.enchant;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * For operators: {@code /rpgmod enchant open}, {@code /rpgmod enchant set <players> <id>} and
 * {@code /rpgmod enchant clear <players>}.
 */
final class EnchantCommands {
    private EnchantCommands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher, Enchants enchants) {
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("enchant").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("open").executes(c -> {
                    ServerPlayer player = c.getSource().getPlayerOrException();
                    return enchants.window().openForOperator(player) ? 1 : 0;
                }))
                .then(Commands.literal("set").then(Commands.argument("players", EntityArgument.players())
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((c, builder) -> SharedSuggestionProvider.suggest(enchants.ids(), builder))
                                .executes(c -> {
                                    String id = StringArgumentType.getString(c, "id");
                                    Enchant enchant = enchants.enchant(id).orElse(null);
                                    if (enchant == null) {
                                        c.getSource().sendFailure(Component.translatable("message.rpgmod.enchant.unknown", id));
                                        return 0;
                                    }
                                    var players = EntityArgument.getPlayers(c, "players");
                                    players.forEach(player -> enchants.set(player, id));
                                    c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.enchant.set",
                                            players.size(), Component.translatable(enchant.name())), true);
                                    return players.size();
                                }))))
                .then(Commands.literal("clear").then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                    var players = EntityArgument.getPlayers(c, "players");
                    players.forEach(enchants::clear);
                    c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.enchant.cleared", players.size()), true);
                    return players.size();
                })))));
    }
}
