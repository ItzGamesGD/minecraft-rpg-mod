package dev.itzgamesgd.rpgmod.gear.bosscore;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** For operators: {@code /rpgmod core give|forge|set <players> <core>} and {@code /rpgmod core unset|clear <players>}. */
final class CoreCommands {
    private CoreCommands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher, BossCores cores) {
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("core").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("give").then(Commands.argument("players", EntityArgument.players()).then(core(cores).executes(c -> {
                    String core = StringArgumentType.getString(c, "core");
                    if (unknown(c.getSource(), cores, core)) return 0;
                    int given = 0;
                    for (ServerPlayer player : EntityArgument.getPlayers(c, "players")) {
                        if (cores.give(player, core)) given++;
                    }
                    int count = given;
                    c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.core.given", count, BossCores.name(core)), true);
                    return given;
                }))))
                .then(Commands.literal("forge").then(Commands.argument("players", EntityArgument.players()).then(core(cores).executes(c -> {
                    String core = StringArgumentType.getString(c, "core");
                    if (unknown(c.getSource(), cores, core)) return 0;
                    var players = EntityArgument.getPlayers(c, "players");
                    players.forEach(player -> cores.giveForged(player, core));
                    c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.core.given", players.size(), BossCores.name(core)), true);
                    return players.size();
                }))))
                .then(Commands.literal("set").then(Commands.argument("players", EntityArgument.players()).then(core(cores).executes(c -> {
                    String core = StringArgumentType.getString(c, "core");
                    if (unknown(c.getSource(), cores, core)) return 0;
                    int done = 0;
                    for (ServerPlayer player : EntityArgument.getPlayers(c, "players")) done += set(c.getSource(), cores, player, Optional.of(core));
                    return done;
                }))))
                .then(Commands.literal("unset").then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                    int done = 0;
                    for (ServerPlayer player : EntityArgument.getPlayers(c, "players")) done += set(c.getSource(), cores, player, Optional.empty());
                    return done;
                })))
                .then(Commands.literal("clear").then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                    var players = EntityArgument.getPlayers(c, "players");
                    players.forEach(cores::clear);
                    c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.core.cleared", players.size()), true);
                    return players.size();
                })))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> core(BossCores cores) {
        return Commands.argument("core", StringArgumentType.word()).suggests((c, builder) -> SharedSuggestionProvider.suggest(cores.ids(), builder));
    }

    private static boolean unknown(CommandSourceStack source, BossCores cores, String core) {
        if (cores.core(core).isPresent()) return false;
        source.sendFailure(Component.translatable("message.rpgmod.core.unknown", core));
        return true;
    }

    private static int set(CommandSourceStack source, BossCores cores, ServerPlayer player, Optional<String> core) {
        BossCores.Outcome outcome = cores.set(player, core);
        Component answer = Component.translatable(outcome.key());
        if (outcome == BossCores.Outcome.DONE) source.sendSuccess(() -> answer, true);
        else source.sendFailure(answer);
        return outcome == BossCores.Outcome.DONE ? 1 : 0;
    }
}
