package dev.itzgamesgd.rpgmod.combat.fight;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;

/** Somebody who attacks as {@link Attack} has it. */
public interface Fighter {
    /** What it is doing right now, on the client too. */
    Action action();

    /** What is left when it falls. Other mobs leave big white puffs, which hide everything from whoever runs on through them (decision 0082). */
    static void smoke(LivingEntity fallen) {
        for (int i = 0; i < 14; i++) {
            fallen.level().addParticle(ParticleTypes.SMOKE, fallen.getRandomX(1), fallen.getY(0.6 * fallen.getRandom().nextDouble()), fallen.getRandomZ(1), 0, 0.03, 0);
        }
    }
}
