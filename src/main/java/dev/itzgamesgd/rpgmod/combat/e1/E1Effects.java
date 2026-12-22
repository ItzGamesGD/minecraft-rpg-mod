package dev.itzgamesgd.rpgmod.combat.e1;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Vanilla particles and sounds by id, the only feedback the gray box uses. */
final class E1Effects {
    private E1Effects() {
    }

    static SimpleParticleType particle(String id) {
        Identifier key = Identifier.tryParse(id);
        if (key == null || !BuiltInRegistries.PARTICLE_TYPE.containsKey(key)) {
            return null;
        }
        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getValue(key);
        return type instanceof SimpleParticleType simple ? simple : null;
    }

    static SoundEvent sound(String id) {
        Identifier key = Identifier.tryParse(id);
        if (key == null || !BuiltInRegistries.SOUND_EVENT.containsKey(key)) {
            return null;
        }
        return BuiltInRegistries.SOUND_EVENT.getValue(key);
    }

    static void particles(ServerLevel level, String id, Vec3 at, int count, double spread) {
        SimpleParticleType type = particle(id);
        if (type != null) {
            level.sendParticles(type, at.x, at.y, at.z, count, spread, spread * 0.5, spread, 0.02);
        }
    }

    static void sound(ServerLevel level, String id, Vec3 at, float volume, float pitch) {
        SoundEvent sound = sound(id);
        if (sound != null) {
            level.playSound(null, at.x, at.y, at.z, sound, SoundSource.HOSTILE, volume, pitch);
        }
    }
}
