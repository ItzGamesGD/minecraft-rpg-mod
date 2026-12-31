package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.fight.Lasting;
import dev.itzgamesgd.rpgmod.combat.moves.Staggers;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.entity.LivingEntity;

/**
 * Enemies that lightning runs through (decision 0102). They drop what they were about to do. Blow after blow of one
 * skill may hold them, but after that they stand firm for a while: nobody is held for good.
 */
final class Shocks {
    /** In ticks: how long one after the other can hold somebody, and how long nothing does after that. */
    static final int MOST = 40;
    static final int FIRM = 40;

    /** @param from when it began, and {@code until} when it is over */
    private record Shock(int from, int until) {
    }

    private final Map<LivingEntity, Shock> shocked = new HashMap<>();
    private int now;

    void shock(LivingEntity target, SkillMark.Shock mark) {
        if (!target.isAlive()) return;
        // It goes on whatever happens, and only its gauge fills.
        if (target instanceof Boss boss) {
            boss.shock(mark.ticks(), mark.groggy());
            Lasting.on(target, Lasting.SHOCK, 10);
            return;
        }
        Shock before = shocked.get(target);
        boolean held = before != null && now <= before.until;
        if (before != null && !held) {
            Lasting.on(target, Lasting.SHOCK, 6);
            return;
        }
        int from = held ? before.from : now;
        int until = Math.min(from + MOST, Math.max(held ? before.until : now, now + mark.ticks()));
        shocked.put(target, new Shock(from, until));
        if (until > now && target instanceof Staggers one) one.shock(until - now, mark.groggy());
        Lasting.on(target, Lasting.SHOCK, Math.max(8, until - now));
    }

    void tick() {
        now++;
        shocked.entrySet().removeIf(one -> now > one.getValue().until + FIRM || !one.getKey().isAlive() || one.getKey().isRemoved());
    }

    void clear() {
        shocked.clear();
    }
}
