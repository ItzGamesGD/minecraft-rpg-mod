package dev.itzgamesgd.rpgmod.combat.moves;

import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * What the moves look and sound like: the game's own particles and the mod's own sounds (decision 0083). Being hit keeps
 * the game's own red flash and sound.
 */
public enum MoveCues {
    /** A mob begins a usual blow, which can be parried. Quiet, because in a pack there is always one who does. */
    WARNING(ParticleTypes.ANGRY_VILLAGER, 1, 0, RpgSounds.WARNING_YELLOW, 0.45, 1.12),
    DODGE(ParticleTypes.CLOUD, 6, 0.3, RpgSounds.DODGE, 1, 1),
    /** A blow went through a dodge: the counter is open. */
    DODGED(ParticleTypes.ENCHANTED_HIT, 16, 0.5, RpgSounds.DODGED, 1, 1),
    GUARD(ParticleTypes.WAX_OFF, 2, 0.2, RpgSounds.GUARD, 1, 1),
    /** Its ring of light is a {@link dev.itzgamesgd.rpgmod.combat.fight.FightLooks}: right in front of the eyes anything else would cover it. */
    PARRIED(null, 0, 0, RpgSounds.PARRY, 1, 1),
    /** Heard as the strong blow it is, see {@link dev.itzgamesgd.rpgmod.combat.fight.FightLooks#met}. */
    COUNTER(ParticleTypes.CRIT, 14, 0.4, null, 0, 0),
    /** Again and again over a mob that is staggered. */
    DAZED(ParticleTypes.ELECTRIC_SPARK, 3, 0.25, null, 0, 0),
    /** A boss begins, or its second phase does. */
    ROAR(ParticleTypes.CLOUD, 20, 0.8, RpgSounds.RISE, 2, 1),
    /** The last blow of the sword (decision 0073), heard like the counter. */
    FINISHED(ParticleTypes.ENCHANTED_HIT, 36, 0.5, null, 0, 0),
    /** Another has cheered it on, and it shouts back with its own voice. */
    RALLIED(ParticleTypes.ANGRY_VILLAGER, 5, 0.4, null, 0, 0),
    /** A blow that does not get through armor. */
    BLOCKED(ParticleTypes.CRIT, 6, 0.25, RpgSounds.BLOCKED, 1, 1),
    /** A boss's gauge is full. */
    BROKEN(ParticleTypes.CRIT, 40, 0.6, RpgSounds.BROKEN, 1.5, 1);

    private final ParticleOptions particle;
    private final int count;
    private final double spread;
    private final RpgSounds sound;
    private final double volume;
    private final double pitch;

    MoveCues(ParticleOptions particle, int count, double spread, RpgSounds sound, double volume, double pitch) {
        this.particle = particle;
        this.count = count;
        this.spread = spread;
        this.sound = sound;
        this.volume = volume;
        this.pitch = pitch;
    }

    /** Shows it at this part of the entity's height: 0 its feet, 1 the top of its head. */
    public void play(Entity from, double height) {
        play(from, from.position().add(0, from.getBbHeight() * height, 0));
    }

    public void play(Entity from, Vec3 at) {
        if (!(from.level() instanceof ServerLevel level)) return;
        if (particle != null) level.sendParticles(particle, at.x, at.y, at.z, count, spread, spread * 0.5, spread, 0.02);
        if (sound != null) sound.play(level, at, from.getSoundSource(), volume, pitch);
    }
}
