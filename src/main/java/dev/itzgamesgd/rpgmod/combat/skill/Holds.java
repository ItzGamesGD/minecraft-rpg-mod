package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.fight.Lasting;
import dev.itzgamesgd.rpgmod.combat.moves.Staggers;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.entity.LivingEntity;

/**
 * Enemies that lightning runs through, that are thrown up or that are frozen (decisions 0102 and 0103). They drop what they
 * were about to do. Blow after blow of one skill may hold them, but after that they stand firm for a while: nobody is held for good.
 */
final class Holds {
    /** In ticks: how long one after the other can hold somebody, and how long nothing does after that. */
    static final int MOST = 40;
    static final int FIRM = 40;

    /** @param from when it began, and {@code until} when it is over */
    private record Hold(int from, int until) {
    }

    private final Map<LivingEntity, Hold> held = new HashMap<>();
    private int now;

    /**
     * @param groggy what it adds to the gauge of a boss, which goes on instead
     * @param look   what is seen of it ({@link Lasting}), or empty
     * @return for how many ticks from now on it is held, or 0
     */
    int hold(LivingEntity target, int ticks, int groggy, String look) {
        if (!target.isAlive()) return 0;
        // It goes on whatever happens, and only its gauge fills.
        if (target instanceof Boss boss) {
            boss.shock(ticks, groggy);
            show(target, look, 10);
            return 0;
        }
        Hold before = held.get(target);
        boolean still = before != null && now <= before.until;
        if (before != null && !still) {
            show(target, look, 6);
            return 0;
        }
        int from = still ? before.from : now;
        int until = Math.min(from + MOST, Math.max(still ? before.until : now, now + ticks));
        held.put(target, new Hold(from, until));
        if (until > now && target instanceof Staggers one) one.shock(until - now, groggy);
        show(target, look, Math.max(8, until - now));
        return until - now;
    }

    /** Ice that did not take hold is not seen at all, but lightning is. */
    private static void show(LivingEntity target, String look, int ticks) {
        if (look.equals(Lasting.SHOCK)) Lasting.on(target, look, ticks);
    }

    void tick() {
        now++;
        held.entrySet().removeIf(one -> now > one.getValue().until + FIRM || !one.getKey().isAlive() || one.getKey().isRemoved());
    }

    void clear() {
        held.clear();
    }
}
