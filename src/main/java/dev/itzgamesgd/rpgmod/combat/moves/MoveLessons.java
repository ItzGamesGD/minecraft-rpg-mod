package dev.itzgamesgd.rpgmod.combat.moves;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.event.PlaceEntered;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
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
 * When a player gets the shared moves (decision 0034): in the first fight of the story, whose quest has the effect
 * {@code {"type": "rpgmod:teach_moves"}} (decision 0058), and at the latest on entering the forest village. The guard at its
 * gate explains them again. Both are unlocks in the profile. {@code /rpgmod moves unlock|lock <player>} is for operators.
 */
public final class MoveLessons {
    /** The unlock that opens dodge and parry. */
    public static final String MOVES = "shared_moves";
    /** The unlock that says the guard has explained them. */
    public static final String LESSON = "move_lesson";
    static final String PLACE = "forest_village";

    private MoveLessons() {
    }

    static void install() {
        RpgEvents.listen(PlaceEntered.class, entered -> {
            if (entered.place().equals(PLACE)) unlock(entered.player());
        });
        Rules.effect("rpgmod:teach_moves", fields -> ctx -> unlock(ctx.player()));
        Interactions.register(RpgIds.id("move_lesson"), (player, stillThere) -> Optional.of(lesson(player)));
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
                dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("moves")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("unlock").then(Commands.argument("player", EntityArgument.player()).executes(c -> set(c, true))))
                        .then(Commands.literal("lock").then(Commands.argument("player", EntityArgument.player()).executes(c -> set(c, false)))))));
    }

    /** Opens the moves and says so. False if they were open already. */
    public static boolean unlock(ServerPlayer player) {
        if (profile(player).unlocks().contains(MOVES)) return false;
        profiles(player).update(player.getUUID(), p -> p.withUnlock(MOVES));
        for (String move : List.of("dodge", "parry")) {
            Component key = Component.keybind("key.rpgmod." + move);
            Notices.card(player, Notice.Look.LESSON, Component.translatable("message.rpgmod.moves.unlocked", Component.translatable("key.rpgmod." + move), key),
                    Component.translatable("message.rpgmod.moves.unlocked." + move), Component.translatable("message.rpgmod.moves.unlocked." + move + ".then"));
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 1.2F);
        return true;
    }

    /** What the guard answers. With the moves open it explains the keys, whatever they are set to, and remembers it. */
    private static Component lesson(ServerPlayer player) {
        if (!profile(player).unlocks().contains(MOVES)) return Component.translatable("dialogue.rpgmod.move_lesson.closed");
        profiles(player).update(player.getUUID(), p -> p.withUnlock(LESSON));
        return Component.translatable("dialogue.rpgmod.move_lesson", Component.keybind("key.rpgmod.dodge"), Component.keybind("key.rpgmod.parry"));
    }

    private static int set(CommandContext<CommandSourceStack> c, boolean open) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        boolean was = profile(player).unlocks().contains(MOVES);
        if (open) unlock(player);
        else profiles(player).update(player.getUUID(), p -> p.withoutUnlock(MOVES).withoutUnlock(LESSON));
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
