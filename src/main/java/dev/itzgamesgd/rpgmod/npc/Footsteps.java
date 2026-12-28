package dev.itzgamesgd.rpgmod.npc;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Where a player goes, and where they were out of danger, for whoever goes along with them (decision 0085). */
final class Footsteps {
    /** Whoever falls is carried this far away, back along the way they came, of which so many seconds are remembered. */
    private static final double CARRIED = 32;
    private static final int REMEMBERS = 120;

    private Vec3 pace = Vec3.ZERO;
    private Vec3 was = Vec3.ZERO;
    /** Where they were while nobody was after them, once a second, the latest last. */
    private final Deque<Vec3> steps = new ArrayDeque<>();

    /** How far in a tick and where to, evened out. */
    Vec3 pace() {
        return pace;
    }

    void follow(ServerPlayer player, int now, BooleanSupplier danger) {
        Vec3 at = player.position();
        Vec3 step = at.subtract(was).multiply(1, 0, 1);
        was = at;
        if (step.length() < 2) pace = pace.scale(0.85).add(step.scale(0.15));
        if (now % 20 != 0 || player.level() != player.level().getServer().overworld() || !stands(player)) return;
        if (!steps.isEmpty() && steps.getLast().distanceTo(at) < 2 || danger.getAsBoolean()) return;
        // Whoever was somewhere else altogether is not carried back there.
        if (!steps.isEmpty() && steps.getLast().distanceTo(at) > 24) steps.clear();
        steps.addLast(at);
        if (steps.size() > REMEMBERS) steps.removeFirst();
    }

    /** On firm ground, whatever the player's own game says. */
    private static boolean stands(ServerPlayer player) {
        return !player.isInWater() && !player.level().noCollision(player, player.getBoundingBox().move(0, -0.6, 0));
    }

    /** Where whoever has fallen here is out of danger: far enough back along the way they came. */
    Optional<Vec3> safe(ServerPlayer player) {
        Vec3 best = null;
        for (Iterator<Vec3> back = steps.descendingIterator(); back.hasNext(); ) {
            best = back.next();
            if (best.distanceTo(player.position()) >= CARRIED) break;
        }
        return Optional.ofNullable(best).filter(spot -> spot.distanceTo(player.position()) >= CARRIED / 2);
    }
}
