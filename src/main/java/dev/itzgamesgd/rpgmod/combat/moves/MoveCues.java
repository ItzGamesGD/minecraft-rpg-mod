package dev.itzgamesgd.rpgmod.combat.moves;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * What the moves look and sound like: only the game's own sounds and particles for now. The ids they will have as
 * effects of their own are in {@code docs/design/ASSETS.md}. Being hit keeps the game's own red flash and sound.
 */
public enum MoveCues {
    /** A mob begins its blow. */
    WARNING(ParticleTypes.ANGRY_VILLAGER, 1, 0, SoundEvents.PIGLIN_ANGRY, 0.8F, 1.7F),
    DODGE(ParticleTypes.CLOUD, 6, 0.3, SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.6F, 1.8F),
    /** A blow went through a dodge: the counter is open. */
    DODGED(ParticleTypes.ENCHANTED_HIT, 16, 0.5, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 1.6F),
    GUARD(ParticleTypes.WAX_OFF, 2, 0.2, SoundEvents.ARMOR_EQUIP_IRON.value(), 0.7F, 1.5F),
    /** Its ring of light is a {@link dev.itzgamesgd.rpgmod.combat.fight.FightLooks}: right in front of the eyes anything else would cover it. */
    PARRIED(null, 0, 0, SoundEvents.ANVIL_LAND, 0.35F, 1.9F),
    COUNTER(ParticleTypes.CRIT, 14, 0.4, SoundEvents.PLAYER_ATTACK_CRIT, 1.0F, 0.8F),
    /** Again and again over a mob that is staggered. */
    DAZED(ParticleTypes.ELECTRIC_SPARK, 3, 0.25, null, 0, 0),
    /** A boss begins, or its second phase does. */
    ROAR(ParticleTypes.CLOUD, 20, 0.8, SoundEvents.RAVAGER_ROAR, 1.6F, 0.9F),
    /** The last blow of the sword (decision 0073). */
    FINISHED(ParticleTypes.ENCHANTED_HIT, 36, 0.5, SoundEvents.PLAYER_ATTACK_STRONG, 1.2F, 0.6F),
    /** Another has cheered it on. */
    RALLIED(ParticleTypes.ANGRY_VILLAGER, 5, 0.4, SoundEvents.PIGLIN_ANGRY, 0.9F, 1.3F),
    /** A blow that does not get through armor. */
    BLOCKED(ParticleTypes.CRIT, 6, 0.25, SoundEvents.ANVIL_PLACE, 0.35F, 1.6F),
    /** A boss's gauge is full. */
    BROKEN(ParticleTypes.CRIT, 40, 0.6, SoundEvents.SHIELD_BREAK.value(), 1.2F, 0.7F);

    private final ParticleOptions particle;
    private final int count;
    private final double spread;
    private final SoundEvent sound;
    private final float volume;
    private final float pitch;

    MoveCues(ParticleOptions particle, int count, double spread, SoundEvent sound, float volume, float pitch) {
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
        if (sound != null) level.playSound(null, at.x, at.y, at.z, sound, from.getSoundSource(), volume, pitch);
    }
}
