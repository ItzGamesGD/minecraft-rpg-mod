package dev.itzgamesgd.rpgmod.combat.e1;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;

/**
 * E1's own damage types, defined in {@code data/rpgmod/damage_type/}. Both are in the vanilla
 * {@code bypasses_cooldown} tag, so a combo hit 6 ticks after the last one still lands in full instead of being
 * cut by the target's hurt cooldown.
 */
public final class E1Damage {
    /** A hit from the player (combo, skill or counter) on the elite. */
    public static final ResourceKey<DamageType> PLAYER_STRIKE = key("e1_player_strike");
    /** A hit from the elite's attack pattern on the player. */
    public static final ResourceKey<DamageType> ELITE_STRIKE = key("e1_elite_strike");

    private E1Damage() {
    }

    public static DamageSource source(ServerLevel level, ResourceKey<DamageType> type, Entity attacker) {
        Holder<DamageType> holder = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(type);
        return new DamageSource(holder, attacker, attacker);
    }

    private static ResourceKey<DamageType> key(String path) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, RpgIds.id(path));
    }
}
