package dev.itzgamesgd.rpgmod.npc;

import dev.itzgamesgd.rpgmod.core.rule.Condition;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.component.SwingAnimation;

/**
 * Has somebody make themselves noticed by whoever they have something to ask of (decision 0085): a mark over their head that
 * only this player sees, and a wave as they come by from the front.
 */
final class Caller {
    private static final int LOOK_EVERY_TICKS = 10;
    /** From how far the mark is there. */
    private static final double MARKED = 48;
    private static final float SIZE = 3;
    /** How far the mark stands over the head, and over a name above it, and how far it goes up and down. */
    private static final double OVER = 0.3;
    private static final double NAME = 0.35;
    private static final float BOB = 0.12F;
    /** From how far somebody is called over, and how long until they are called again. */
    private static final double CALLED = 11;
    private static final int CALLS_EVERY = 300;
    /** How long somebody waves, and how often in that time. */
    static final int WAVES_TICKS = 34;
    private static final int WAVES_EVERY = 9;

    private final Optional<Condition> calls;
    private final double over;
    private final Map<UUID, Shown.Words> marks = new HashMap<>();
    /** Who was waved at, and until when that will do. */
    private final Map<UUID, Integer> called = new HashMap<>();
    private boolean high;

    /** @param calls while they have something to ask of a player  @param named whether a name stands over their head */
    Caller(Optional<Condition> calls, boolean named) {
        this.calls = calls;
        over = named ? OVER + NAME : OVER;
    }

    /** @param players everyone who may see the figure */
    void tick(Mannequin figure, List<ServerPlayer> players, int now) {
        if (calls.isEmpty()) return;
        if (now % LOOK_EVERY_TICKS == 0) {
            marks.entrySet().removeIf(mark -> {
                boolean wanted = !mark.getValue().isRemoved() && players.stream().anyMatch(player -> player.getUUID().equals(mark.getKey()) && marked(figure, player));
                if (!wanted) mark.getValue().discard();
                return !wanted;
            });
            for (ServerPlayer player : players) if (!marks.containsKey(player.getUUID()) && marked(figure, player)) marks.put(player.getUUID(), mark(figure, player));
            high = !high;
            marks.values().forEach(mark -> mark.rise(high ? BOB : 0, LOOK_EVERY_TICKS));
        }
        marks.values().stream().filter(mark -> mark.getX() != figure.getX() || mark.getZ() != figure.getZ()).forEach(mark -> put(mark, figure));
    }

    private boolean marked(Mannequin figure, ServerPlayer player) {
        return player.distanceToSqr(figure) < MARKED * MARKED && calls.orElseThrow().test(player);
    }

    private Shown.Words mark(Mannequin figure, ServerPlayer player) {
        Shown.Words mark = Shown.Words.over((ServerLevel) figure.level(), Optional.of(player.getUUID()), Component.literal("!").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD), SIZE);
        mark.setBackgroundColor(0);
        put(mark, figure);
        figure.level().addFreshEntity(mark);
        return mark;
    }

    private void put(Shown.Words mark, Mannequin figure) {
        mark.snapTo(figure.getX(), figure.getY() + figure.getBbHeight() + over, figure.getZ(), 0, 0);
    }

    /** Whether they wave at this player now. If so, not again for a while. */
    boolean calls(Mannequin figure, ServerPlayer player, int now) {
        if (calls.isEmpty() || now < called.getOrDefault(player.getUUID(), 0) || !comesBy(figure, player, CALLED) || !calls.get().test(player)) return false;
        called.put(player.getUUID(), now + CALLS_EVERY);
        return true;
    }

    /** Whether they are that near and in front of them. */
    static boolean comesBy(Mannequin figure, ServerPlayer player, double near) {
        return player.distanceToSqr(figure) < near * near && Math.abs(Mth.wrapDegrees(Figures.toward(figure, player.getX(), player.getZ()) - figure.getYRot())) <= 80;
    }

    static void wave(Mannequin figure, int now, int until) {
        if (now < until && (until - now) % WAVES_EVERY == 0) figure.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
    }

    void leave() {
        marks.values().forEach(Shown.Words::discard);
        marks.clear();
    }
}
