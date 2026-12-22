package dev.itzgamesgd.rpgmod.combat.e1;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.itzgamesgd.rpgmod.core.CombatInput;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /rpgmod e1 start [style] [seed]}, {@code /rpgmod e1 stop}, {@code /rpgmod e1 styles} and the key-press command
 * {@code /rpgmod input <action> <forward> <strafe>} that the client sends (see {@link CombatInput}).
 */
final class E1Commands {
    private E1Commands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher, E1Runtime runtime) {
        dispatcher.register(Commands.literal(CombatInput.ROOT)
                .then(Commands.literal("e1")
                        .then(Commands.literal("start")
                                .executes(c -> start(c, runtime, null, null))
                                .then(Commands.argument("style", StringArgumentType.word())
                                        .executes(c -> start(c, runtime, StringArgumentType.getString(c, "style"), null))
                                        .then(Commands.argument("seed", LongArgumentType.longArg())
                                                .executes(c -> start(c, runtime, StringArgumentType.getString(c, "style"),
                                                        LongArgumentType.getLong(c, "seed"))))))
                        .then(Commands.literal("stop").executes(c -> {
                            boolean stopped = runtime.stop(c.getSource().getPlayerOrException());
                            if (!stopped) {
                                c.getSource().sendFailure(Component.literal("[E1] 진행 중인 판이 없어요."));
                            }
                            return stopped ? 1 : 0;
                        }))
                        .then(Commands.literal("styles").executes(c -> styles(c))))
                .then(Commands.literal(CombatInput.LITERAL)
                        .then(Commands.argument("action", StringArgumentType.word())
                                .then(Commands.argument("forward", IntegerArgumentType.integer(-1, 1))
                                        .then(Commands.argument("strafe", IntegerArgumentType.integer(-1, 1))
                                                .executes(c -> input(c, runtime)))))));
    }

    private static int start(CommandContext<CommandSourceStack> c, E1Runtime runtime, String style, Long seed)
            throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        try {
            String message = runtime.start(player, style, seed);
            c.getSource().sendSuccess(() -> Component.literal(message), false);
            return 1;
        } catch (IllegalArgumentException e) {
            c.getSource().sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
    }

    private static int styles(CommandContext<CommandSourceStack> c) {
        try {
            E1Config config = E1Data.load(c.getSource().getServer().getResourceManager());
            config.styles().forEach((id, style) -> c.getSource().sendSuccess(() -> Component.literal(
                    id + ": " + style.name() + (id.equals(config.settings().defaultStyle()) ? " (기본)" : "")), false));
            return config.styles().size();
        } catch (IllegalArgumentException e) {
            c.getSource().sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
    }

    private static int input(CommandContext<CommandSourceStack> c, E1Runtime runtime) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        CombatInput.parse(StringArgumentType.getString(c, "action")).ifPresent(input -> runtime.input(player, input,
                IntegerArgumentType.getInteger(c, "forward"), IntegerArgumentType.getInteger(c, "strafe")));
        return 1;
    }
}
