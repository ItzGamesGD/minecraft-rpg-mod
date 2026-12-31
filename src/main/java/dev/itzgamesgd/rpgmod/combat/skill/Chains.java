package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.combat.fight.FightLooks;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

/** Lightning on its way from one enemy to the next (decisions 0050 and 0102). */
final class Chains {
    private static final class Bolt {
        private final ServerPlayer by;
        private final SkillMark.Chain chain;
        private final float damage;
        /** Whoever has been hit already, by this bolt or by what has set it off. */
        private final Set<UUID> hit;
        private LivingEntity last;
        private int leapt;
        private int waits;

        private Bolt(ServerPlayer by, LivingEntity from, SkillMark.Chain chain, double attack, Set<UUID> hit) {
            this.by = by;
            this.last = from;
            this.chain = chain;
            this.damage = (float) (attack * chain.damage());
            this.hit = hit;
            waits = chain.every();
        }
    }

    private final List<Bolt> bolts = new ArrayList<>();

    /** @param hit is added to with everyone it reaches, so nobody is hit twice by the same blow */
    void leap(ServerPlayer by, LivingEntity from, SkillMark.Chain chain, double attack, Set<UUID> hit) {
        Bolt bolt = new Bolt(by, from, chain, attack, hit);
        if (chain.every() > 0) bolts.add(bolt);
        else while (next(bolt)) { }
    }

    void tick() {
        for (Bolt bolt : List.copyOf(bolts)) {
            if (--bolt.waits > 0) continue;
            bolt.waits = bolt.chain.every();
            if (bolt.by.isRemoved() || !next(bolt)) bolts.remove(bolt);
        }
    }

    /** From the last one to the nearest that it has not met. False if there is no further one. */
    private static boolean next(Bolt bolt) {
        LivingEntity last = bolt.last;
        double reach = bolt.chain.reach();
        if (bolt.leapt >= bolt.chain.jumps() || !(last.level() instanceof ServerLevel level) || level != bolt.by.level()) return false;
        Optional<LivingEntity> next = level.getEntitiesOfClass(LivingEntity.class, last.getBoundingBox().inflate(reach),
                e -> e instanceof Enemy && e != last && e.isAlive() && !bolt.hit.contains(e.getUUID()) && e.distanceTo(last) <= reach && SkillCast.sees(last, e))
                .stream().min(Comparator.comparingDouble(last::distanceToSqr));
        if (next.isEmpty()) return false;
        LivingEntity target = next.get();
        bolt.hit.add(target.getUUID());
        Vec3 from = last.getBoundingBox().getCenter();
        FightLooks.bolt(bolt.by, from, target.getBoundingBox().getCenter());
        // Higher and higher.
        if (bolt.chain.every() > 0) RpgSounds.SPARK.play(target, 0.8, 1 + 0.1 * bolt.leapt);
        SkillCast.hurt(level, target, level.damageSources().playerAttack(bolt.by), bolt.damage);
        bolt.last = target;
        bolt.leapt++;
        return true;
    }

    void clear() {
        bolts.clear();
    }
}
