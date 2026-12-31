package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.combat.dummy.TrainingDummy;
import dev.itzgamesgd.rpgmod.combat.fight.FightLooks;
import dev.itzgamesgd.rpgmod.combat.fight.Lasting;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Whatever of a skill goes on by itself once it has struck: fire on enemies and on the ground, lightning on its way, a sword that waits (decision 0102), and the cold (decision 0103). */
final class Aftermath {
    private static final double GRAVITY = 0.08;

    private final Burns burns = new Burns();
    private final Holds holds = new Holds();
    private final Colds colds = new Colds(holds);
    private final Chains chains = new Chains();
    private final GroundFields fields = new GroundFields(this);
    private final Charges charges = new Charges(this);

    GroundFields fields() {
        return fields;
    }

    Colds colds() {
        return colds;
    }

    Charges charges() {
        return charges;
    }

    /**
     * Leaves these on somebody who has been hit.
     *
     * @param hit whoever the blow has met already, and is added to with everyone that lightning leaps to
     */
    void mark(ServerPlayer player, LivingEntity target, List<SkillMark> marks, double attack, Set<UUID> hit) {
        for (SkillMark mark : marks) {
            switch (mark) {
                case SkillMark.Burn burn -> {
                    if (target.isAlive()) burns.light(player, target, attack * burn.damage(), burn.seconds());
                }
                case SkillMark.Chain chain -> chains.leap(player, target, chain, attack, hit);
                case SkillMark.Shock shock -> holds.hold(target, shock.ticks(), shock.groggy(), Lasting.SHOCK);
                case SkillMark.Frost frost -> colds.frost(player, target, frost, attack);
                case SkillMark.Freeze freeze -> colds.freeze(target, freeze.ticks(), freeze.groggy());
                case SkillMark.Slow slow -> colds.slow(target, slow.by(), slow.ticks());
                case SkillMark.Lift lift -> lift(target, lift);
                case SkillMark.Spikes spikes -> FightLooks.spikes(player, target, spikes.count());
            }
        }
    }

    /** Thrown up, it can do nothing until it is down again. A boss stays where it is. */
    private void lift(LivingEntity target, SkillMark.Lift lift) {
        double firm = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE) == null ? 0 : target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        double speed = Math.sqrt(2 * GRAVITY * lift.height()) * 1.08;
        holds.hold(target, (int) (2 * speed / GRAVITY), lift.groggy(), "");
        if (firm >= 1 || target instanceof TrainingDummy || !target.isAlive()) return;
        target.setDeltaMovement(target.getDeltaMovement().x * 0.4, speed * (1 - firm), target.getDeltaMovement().z * 0.4);
        target.needsSync = true;
    }

    void tick() {
        burns.tick();
        holds.tick();
        colds.tick();
        chains.tick();
        fields.tick();
        charges.tick();
    }

    void clear() {
        burns.clear();
        holds.clear();
        colds.clear();
        chains.clear();
        fields.clear();
        charges.clear();
    }
}
