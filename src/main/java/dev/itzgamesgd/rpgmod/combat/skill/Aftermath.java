package dev.itzgamesgd.rpgmod.combat.skill;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Whatever of a skill goes on by itself once it has struck: fire on enemies and on the ground, lightning on its way, a sword that waits (decision 0102). */
final class Aftermath {
    private final Burns burns = new Burns();
    private final Shocks shocks = new Shocks();
    private final Chains chains = new Chains();
    private final FireFields fields = new FireFields();
    private final Charges charges = new Charges(this);

    FireFields fields() {
        return fields;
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
                case SkillMark.Shock shock -> shocks.shock(target, shock);
            }
        }
    }

    void tick() {
        burns.tick();
        shocks.tick();
        chains.tick();
        fields.tick();
        charges.tick();
    }

    void clear() {
        burns.clear();
        shocks.clear();
        chains.clear();
        fields.clear();
        charges.clear();
    }
}
