package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.fight.FightLooks;
import dev.itzgamesgd.rpgmod.combat.fight.Lasting;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;

/**
 * Enemies in the cold (decision 0103). Frost lies on them heap upon heap: every one makes them slower, a blow of the sword breaks
 * splinters out of it that hurt as well, and when there are enough heaps they freeze. A boss does not freeze, but gets much slower.
 */
final class Colds {
    /** So many heaps freeze somebody, for so many ticks. */
    static final int FULL = 4;
    static final int FROZEN = 40;
    /** What it adds to the gauge of a boss. */
    private static final int GROGGY = 12;
    /** How much slower every heap makes them, from 0 to 1, and for how many ticks all of them stay after the last one has come. */
    static final double EACH = 0.12;
    static final int STAYS = 120;
    /** What the splinters do to them, times the attack of whoever has laid the frost on them. */
    static final double SPLINTERS = 0.25;
    /** How much slower a boss is that would have frozen, for how many times as long. */
    static final double BOSS_SLOWED = 0.45;
    private static final double BOSS_LONGER = 2.5;
    private static final Identifier SLOWED = RpgIds.id("cold");

    private static final class Cold {
        private ServerPlayer by;
        private double attack;
        private int heaps;
        private int heapsLeft;
        /** What slows them besides the frost, and for how long. */
        private double slowed;
        private int slowedLeft;
        private int frozenLeft;
    }

    private record Struck(ServerPlayer by, LivingEntity target) {
    }

    private final Map<LivingEntity, Cold> cold = new HashMap<>();
    private final List<Struck> struck = new ArrayList<>();
    private final Holds holds;

    Colds(Holds holds) {
        this.holds = holds;
    }

    private Cold on(LivingEntity target) {
        return cold.computeIfAbsent(target, who -> new Cold());
    }

    /** How many heaps lie on them. */
    int heaps(LivingEntity target) {
        Cold one = cold.get(target);
        return one == null ? 0 : one.heaps;
    }

    boolean frozen(LivingEntity target) {
        Cold one = cold.get(target);
        return one != null && one.frozenLeft > 0;
    }

    void frost(ServerPlayer by, LivingEntity target, SkillMark.Frost mark, double attack) {
        if (!target.isAlive() || frozen(target)) return;
        Cold one = on(target);
        boolean before = one.heaps > 0;
        one.by = by;
        one.attack = attack;
        one.heaps = Math.min(FULL, one.heaps + mark.heaps());
        one.heapsLeft = STAYS;
        if (one.heaps >= FULL || before && mark.freezes()) {
            freeze(target, FROZEN, GROGGY);
            return;
        }
        slow(target, one);
        Lasting.on(target, Lasting.FROST, STAYS, one.heaps);
    }

    /** Whoever cannot be frozen now is slowed instead. What frost was on them is in the ice. */
    void freeze(LivingEntity target, int ticks, int groggy) {
        if (!target.isAlive()) return;
        Cold one = on(target);
        one.heaps = 0;
        Lasting.on(target, Lasting.FROST, 0);
        int held = holds.hold(target, ticks, groggy, Lasting.ICE);
        if (held > 0) {
            one.frozenLeft = held;
            Lasting.on(target, Lasting.ICE, held);
            RpgSounds.FREEZE.play(target, 0.9F, 1);
        }
        slow(target, BOSS_SLOWED, target instanceof Boss ? (int) (ticks * BOSS_LONGER) : ticks);
    }

    /** The stronger of two counts, until the later one is over. */
    void slow(LivingEntity target, double by, int ticks) {
        if (!target.isAlive()) return;
        Cold one = on(target);
        one.slowed = Math.max(by, one.slowedLeft > 0 ? one.slowed : 0);
        one.slowedLeft = Math.max(ticks, one.slowedLeft);
        slow(target, one);
    }

    private static void slow(LivingEntity target, Cold one) {
        AttributeInstance speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        double by = one.frozenLeft > 0 ? 1 : Math.max(one.heaps * EACH, one.slowedLeft > 0 ? one.slowed : 0);
        if (by > 0) speed.addOrUpdateTransientModifier(new AttributeModifier(SLOWED, -by, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else speed.removeModifier(SLOWED);
    }

    /** The player's sword has met somebody, in a swing with some strength behind it. */
    void landed(ServerPlayer player, LivingEntity target) {
        if (target instanceof Enemy && heaps(target) > 0) struck.add(new Struck(player, target));
    }

    void tick() {
        // What comes of a blow comes a tick after it: a blow must not land in the middle of another.
        List<Struck> now = List.copyOf(struck);
        struck.clear();
        for (Struck blow : now) {
            Cold one = cold.get(blow.target);
            if (one == null || one.heaps == 0 || !blow.target.isAlive() || blow.by.isRemoved() || blow.target.level() != blow.by.level()) continue;
            FightLooks.bursts(blow.by, blow.target, "ice");
            Burns.hurt(blow.by.level(), blow.target, blow.by.level().damageSources().playerAttack(blow.by), (float) (one.attack * SPLINTERS));
            frost(one.by, blow.target, new SkillMark.Frost(1, false), one.attack);
        }
        cold.entrySet().removeIf(each -> {
            LivingEntity target = each.getKey();
            Cold one = each.getValue();
            if (!target.isAlive() || target.isRemoved()) return true;
            boolean thaws = one.frozenLeft > 0 && --one.frozenLeft == 0;
            if (thaws) RpgSounds.SHATTER.play(target, 0.7F, 1);
            boolean over = one.slowedLeft > 0 && --one.slowedLeft == 0;
            boolean melts = one.heaps > 0 && --one.heapsLeft <= 0;
            if (melts) one.heaps = 0;
            if (thaws || over || melts) slow(target, one);
            return one.frozenLeft == 0 && one.slowedLeft == 0 && one.heaps == 0;
        });
    }

    void clear() {
        cold.clear();
        struck.clear();
    }
}
