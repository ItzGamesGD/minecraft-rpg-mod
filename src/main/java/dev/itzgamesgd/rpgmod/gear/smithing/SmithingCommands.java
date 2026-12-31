package dev.itzgamesgd.rpgmod.gear.smithing;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /rpgmod smith} tells anyone their weapon's level and the next cost. The rest is for operators until the smith
 * stands in the world: {@code open} (the window), {@code up} (one step or a breakthrough, paid), {@code supply} (what that costs), {@code crack},
 * {@code set <level> [<tier>]} and {@code armor <piece> [up|supply|set <level> [<tier>]]}.
 */
public final class SmithingCommands {
    private SmithingCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Smithing smithing, ArmorSmithing armor, SmithingWindow window) {
        Predicate<CommandSourceStack> operator = Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
        LiteralArgumentBuilder<CommandSourceStack> pieces = Commands.literal("armor").requires(operator);
        for (Piece piece : Piece.values()) {
            if (!piece.armor()) continue;
            Smithable work = armor.piece(piece);
            pieces.then(Commands.literal(piece.getSerializedName())
                    .executes(c -> status(c, work))
                    .then(Commands.literal("up").executes(c -> up(c, work)))
                    .then(Commands.literal("supply").executes(c -> supply(c, work)))
                    .then(set(work)));
        }
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("smith")
                .executes(c -> status(c, smithing))
                .then(Commands.literal("open").requires(operator).executes(c -> window.open(c.getSource().getPlayerOrException()) ? 1 : 0))
                .then(Commands.literal("up").requires(operator).executes(c -> up(c, smithing)))
                .then(Commands.literal("supply").requires(operator).executes(c -> supply(c, smithing)))
                .then(Commands.literal("crack").requires(operator).executes(c -> {
                    ServerPlayer player = c.getSource().getPlayerOrException();
                    smithing.set(player, new WeaponState(smithing.state(player).tier(), smithing.state(player).level(), true));
                    return status(c, smithing);
                }))
                .then(set(smithing).requires(operator))
                .then(pieces)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> set(Smithable work) {
        return Commands.literal("set").then(Commands.argument("level", IntegerArgumentType.integer(0)).executes(c -> set(c, work, 1))
                .then(Commands.argument("tier", IntegerArgumentType.integer(1)).executes(c -> set(c, work, IntegerArgumentType.getInteger(c, "tier")))));
    }

    /** @param tier counted from 1, as players would */
    private static int set(CommandContext<CommandSourceStack> c, Smithable work, int tier) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        Optional<? extends Ladder> track = work.ladder(player);
        if (track.isEmpty()) return fail(c, Smithing.Outcome.NO_CLASS);
        WeaponState start = new WeaponState(Math.min(tier, track.get().tiers().size()) - 1, 0, false);
        int level = Math.min(IntegerArgumentType.getInteger(c, "level"), track.get().tier(start).maxLevel());
        work.set(player, new WeaponState(start.tier(), level, false));
        return status(c, work);
    }

    /** What comes next costs this; nothing if nothing does. */
    private static Optional<SmithingTrack.Cost> next(Ladder track, WeaponState weapon) {
        SmithingTrack.Tier tier = track.tier(weapon);
        return weapon.level() < tier.maxLevel() ? Optional.of(tier.next(weapon.level()).cost()) : tier.breakthrough().map(SmithingTrack.Breakthrough::cost);
    }

    private static int status(CommandContext<CommandSourceStack> c, Smithable work) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        Optional<? extends Ladder> found = work.ladder(player);
        if (found.isEmpty()) return fail(c, Smithing.Outcome.NO_CLASS);
        Ladder track = found.get();
        WeaponState weapon = work.state(player);
        say(c, Component.translatable(weapon.cracked() ? "message.rpgmod.smith.cracked" : "message.rpgmod.smith.level",
                weapon.level(), track.tier(weapon).maxLevel()));
        PlayerProfile profile = PlayerProfiles.of(c.getSource().getServer()).get(player.getUUID());
        next(track, weapon).ifPresent(cost -> {
            cost.money().forEach((id, count) -> say(c, Component.translatable("message.rpgmod.smith.material", Currencies.name(id), profile.money(id), count)));
            cost.materials().forEach((id, count) -> say(c, Component.translatable("message.rpgmod.smith.material",
                    Materials.name(id), Materials.count(player, id), count)));
        });
        return weapon.level();
    }

    private static int up(CommandContext<CommandSourceStack> c, Smithable work) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        WeaponState weapon = work.state(player);
        Smithing.Outcome outcome = work.smith(player, weapon.level() + 1);
        if (outcome == Smithing.Outcome.MAX_LEVEL) outcome = work.breakThrough(player, weapon.tier() + 1);
        return outcome == Smithing.Outcome.DONE ? status(c, work) : fail(c, outcome);
    }

    private static int supply(CommandContext<CommandSourceStack> c, Smithable work) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        Optional<? extends Ladder> track = work.ladder(player);
        if (track.isEmpty()) return fail(c, Smithing.Outcome.NO_CLASS);
        Optional<SmithingTrack.Cost> cost = next(track.get(), work.state(player));
        if (cost.isEmpty()) return fail(c, Smithing.Outcome.MAX_LEVEL);
        cost.get().money().forEach((id, count) -> PlayerProfiles.of(c.getSource().getServer()).update(player.getUUID(), p -> p.addMoney(id, count)));
        cost.get().materials().forEach((id, count) -> Materials.add(player, id, count));
        return status(c, work);
    }

    private static void say(CommandContext<CommandSourceStack> c, Component text) {
        c.getSource().sendSuccess(() -> text, false);
    }

    private static int fail(CommandContext<CommandSourceStack> c, Smithing.Outcome outcome) {
        c.getSource().sendFailure(outcome.message());
        return 0;
    }
}
