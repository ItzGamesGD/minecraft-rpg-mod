package dev.itzgamesgd.rpgmod.combat.moves;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.interact.Interactions;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * When a player gets the shared moves (decision 0034): one at a time, from the knight of the training yard, who teaches
 * them after the player has lost to the bandit chief (decision 0111). A lesson of the yard does it with the effect
 * {@code {"type": "rpgmod:teach_moves", "move": "dodge"}}; without {@code move} it teaches both. Each is an unlock in the
 * profile, and {@link #MOVES} comes with the second. The guard at the gate of the forest village explains them again.
 * {@code /rpgmod moves unlock|lock <player>} is for operators.
 */
public final class MoveLessons {
    /** The unlock that says both are open. Whoever has it from before the moves came one at a time keeps both. */
    public static final String MOVES = "shared_moves";
    /** The unlock that says the guard has explained them. */
    public static final String LESSON = "move_lesson";
    public static final String DODGE = "dodge";
    public static final String PARRY = "parry";
    private static final List<String> BOTH = List.of(DODGE, PARRY);

    private MoveLessons() {
    }

    static void install() {
        Rules.effect("rpgmod:teach_moves", fields -> {
            Optional<String> move = fields.optionalText("move");
            if (move.isPresent() && !BOTH.contains(move.get())) throw new IllegalArgumentException(fields.at("move") + " must be dodge or parry");
            return ctx -> {
                if (move.isPresent()) learn(ctx.player(), move.get());
                else unlock(ctx.player());
            };
        });
        Interactions.register(RpgIds.id("move_lesson"), (player, stillThere) -> Optional.of(lesson(player)));
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
                dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("moves")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("unlock").then(Commands.argument("player", EntityArgument.player()).executes(c -> set(c, true))))
                        .then(Commands.literal("lock").then(Commands.argument("player", EntityArgument.player()).executes(c -> set(c, false)))))));
    }

    /** Opens both moves and says so. False if they were open already. */
    public static boolean unlock(ServerPlayer player) {
        boolean any = false;
        for (String move : BOTH) any |= learn(player, move);
        return any;
    }

    /** Opens one move and says so, at the moment it is taught. False if it was open already. */
    public static boolean learn(ServerPlayer player, String move) {
        if (knows(profile(player), move)) return false;
        profiles(player).update(player.getUUID(), p -> {
            PlayerProfile with = p.withUnlock(unlock(move));
            return BOTH.stream().allMatch(one -> with.unlocks().contains(unlock(one))) ? with.withUnlock(MOVES) : with;
        });
        Component key = Component.keybind("key.rpgmod." + move);
        Notices.card(player, Notice.Look.LESSON, Component.translatable("message.rpgmod.moves.unlocked", Component.translatable("key.rpgmod." + move), key),
                Component.translatable("message.rpgmod.moves.unlocked." + move), Component.translatable("message.rpgmod.moves.unlocked." + move + ".then"));
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 1.2F);
        return true;
    }

    /** The unlock of one move: {@code move_dodge} or {@code move_parry}. */
    public static String unlock(String move) {
        return "move_" + move;
    }

    /** Whether this move is open to the player. */
    public static boolean knows(PlayerProfile profile, String move) {
        return profile.unlocks().contains(MOVES) || profile.unlocks().contains(unlock(move));
    }

    /** Whether one of the two is. */
    public static boolean knowsAny(PlayerProfile profile) {
        return BOTH.stream().anyMatch(move -> knows(profile, move));
    }

    /** What the guard answers. With the moves open it explains the keys, whatever they are set to, and remembers it. */
    private static Component lesson(ServerPlayer player) {
        if (!knowsAny(profile(player))) return Component.translatable("dialogue.rpgmod.move_lesson.closed");
        profiles(player).update(player.getUUID(), p -> p.withUnlock(LESSON));
        return Component.translatable("dialogue.rpgmod.move_lesson", Component.keybind("key.rpgmod.dodge"), Component.keybind("key.rpgmod.parry"));
    }

    private static int set(CommandContext<CommandSourceStack> c, boolean open) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        boolean was = profile(player).unlocks().contains(MOVES);
        if (open) unlock(player);
        else profiles(player).update(player.getUUID(), p -> p.withoutUnlock(MOVES).withoutUnlock(LESSON).withoutUnlock(unlock(DODGE)).withoutUnlock(unlock(PARRY)));
        c.getSource().sendSuccess(() -> Component.translatable(open ? "message.rpgmod.moves.command.unlock" : "message.rpgmod.moves.command.lock",
                player.getDisplayName()), true);
        return was == open ? 0 : 1;
    }

    private static PlayerProfiles profiles(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer());
    }

    private static PlayerProfile profile(ServerPlayer player) {
        return profiles(player).get(player.getUUID());
    }
}
