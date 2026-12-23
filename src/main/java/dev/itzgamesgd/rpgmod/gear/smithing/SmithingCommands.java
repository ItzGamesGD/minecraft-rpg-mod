package dev.itzgamesgd.rpgmod.gear.smithing;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;

/**
 * {@code /rpgmod smith} tells anyone their weapon's level and the next cost. The rest is for operators until the smith
 * stands in the world: {@code up} (one step, paid), {@code supply} (what the next step costs), {@code crack} and
 * {@code set <level>}.
 */
public final class SmithingCommands {
    private SmithingCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Smithing smithing) {
        Predicate<CommandSourceStack> operator = Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("smith")
                .executes(c -> status(c, smithing))
                .then(Commands.literal("up").requires(operator).executes(c -> up(c, smithing)))
                .then(Commands.literal("supply").requires(operator).executes(c -> supply(c, smithing)))
                .then(Commands.literal("crack").requires(operator).executes(c -> {
                    ServerPlayer player = c.getSource().getPlayerOrException();
                    smithing.set(player, new WeaponState(smithing.state(player).level(), true));
                    return status(c, smithing);
                }))
                .then(Commands.literal("set").requires(operator)
                        .then(Commands.argument("level", IntegerArgumentType.integer(0)).executes(c -> {
                            ServerPlayer player = c.getSource().getPlayerOrException();
                            int max = track(player, smithing).map(SmithingTrack::maxLevel).orElse(0);
                            int level = Math.min(IntegerArgumentType.getInteger(c, "level"), max);
                            smithing.set(player, new WeaponState(level, false));
                            return status(c, smithing);
                        })))));
    }

    private static int status(CommandContext<CommandSourceStack> c, Smithing smithing) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        Optional<SmithingTrack> found = track(player, smithing);
        if (found.isEmpty()) return fail(c, Smithing.Outcome.NO_CLASS);
        SmithingTrack track = found.get();
        WeaponState weapon = smithing.state(player);
        say(c, Component.translatable(weapon.cracked() ? "message.rpgmod.smith.cracked" : "message.rpgmod.smith.level",
                weapon.level(), track.maxLevel()));
        if (weapon.level() >= track.maxLevel()) return weapon.level();
        SmithingTrack.Step step = track.next(weapon.level());
        say(c, Component.translatable("message.rpgmod.smith.money", profile(player).money(), step.money()));
        step.materials().forEach((id, count) -> say(c, Component.translatable("message.rpgmod.smith.material",
                Materials.name(id), Materials.count(player.getInventory(), id), count)));
        return weapon.level();
    }

    private static int up(CommandContext<CommandSourceStack> c, Smithing smithing) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        Smithing.Outcome outcome = smithing.smith(player, smithing.state(player).level() + 1);
        return outcome == Smithing.Outcome.DONE ? status(c, smithing) : fail(c, outcome);
    }

    private static int supply(CommandContext<CommandSourceStack> c, Smithing smithing) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        Optional<SmithingTrack> track = track(player, smithing);
        if (track.isEmpty()) return fail(c, Smithing.Outcome.NO_CLASS);
        int level = smithing.state(player).level();
        if (level >= track.get().maxLevel()) return fail(c, Smithing.Outcome.MAX_LEVEL);
        SmithingTrack.Step step = track.get().next(level);
        PlayerProfiles.of(c.getSource().getServer()).update(player.getUUID(), p -> p.withMoney(p.money() + step.money()));
        step.materials().forEach((id, count) -> player.getInventory().placeItemBackInInventory(Materials.stack(id, count), Prediction.SERVER_ONLY));
        return status(c, smithing);
    }

    private static Optional<SmithingTrack> track(ServerPlayer player, Smithing smithing) {
        return profile(player).classId().flatMap(smithing::track);
    }

    private static PlayerProfile profile(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
    }

    private static void say(CommandContext<CommandSourceStack> c, Component text) {
        c.getSource().sendSuccess(() -> text, false);
    }

    private static int fail(CommandContext<CommandSourceStack> c, Smithing.Outcome outcome) {
        c.getSource().sendFailure(Component.translatable("message.rpgmod.smith." + outcome.name().toLowerCase(java.util.Locale.ROOT)));
        return 0;
    }
}
