package dev.itzgamesgd.rpgmod.core;

import java.util.Locale;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * Custom particles for growth moments: enhancing, breakthrough, rune infusion, and level up.
 * Textures live in {@code assets/rpgmod/textures/particle/} and definitions in {@code assets/rpgmod/particles/}.
 */
public final class GrowthParticles {
    public static SimpleParticleType ENHANCE_SPARK;
    public static SimpleParticleType BREAKTHROUGH_RING;
    public static SimpleParticleType RUNE_INFUSE;
    public static SimpleParticleType RUNE_INFUSE_FIRE;
    public static SimpleParticleType RUNE_INFUSE_LIGHTNING;
    public static SimpleParticleType RUNE_INFUSE_WIND;
    public static SimpleParticleType RUNE_INFUSE_ICE;
    public static SimpleParticleType LEVEL_UP;

    private static boolean installed;

    private GrowthParticles() {
    }

    /** Registers all growth particle types once during common initialization. */
    public static void install() {
        if (installed) return;
        installed = true;
        ENHANCE_SPARK = register("enhance_spark");
        BREAKTHROUGH_RING = register("breakthrough_ring");
        RUNE_INFUSE = register("rune_infuse");
        RUNE_INFUSE_FIRE = register("rune_infuse_fire");
        RUNE_INFUSE_LIGHTNING = register("rune_infuse_lightning");
        RUNE_INFUSE_WIND = register("rune_infuse_wind");
        RUNE_INFUSE_ICE = register("rune_infuse_ice");
        LEVEL_UP = register("level_up");
    }

    private static SimpleParticleType register(String name) {
        return Registry.register(BuiltInRegistries.PARTICLE_TYPE, RpgIds.id(name), FabricParticleTypes.simple(true));
    }

    /** Picks the element-specific rune infusion particle when present, otherwise the tintable default. */
    public static SimpleParticleType forRuneElement(String element) {
        if (element == null || element.isBlank()) return RUNE_INFUSE;
        return switch (element.toLowerCase(Locale.ROOT)) {
            case "fire" -> RUNE_INFUSE_FIRE;
            case "lightning" -> RUNE_INFUSE_LIGHTNING;
            case "wind" -> RUNE_INFUSE_WIND;
            case "ice" -> RUNE_INFUSE_ICE;
            default -> RUNE_INFUSE;
        };
    }

    /** RGB tint color for a rune element (used when falling back to the default rune_infuse particle or UI glow). */
    public static int elementColor(String element) {
        if (element == null || element.isBlank()) return 0xCFE8FF;
        return switch (element.toLowerCase(Locale.ROOT)) {
            case "fire" -> 0xFF8A2B;
            case "lightning" -> 0xFFDC2E;
            case "ice", "frost", "water" -> 0x8CE8FF;
            case "shadow", "dark", "void" -> 0xB67BFF;
            case "earth", "stone" -> 0xC89E56;
            case "wind", "air", "nature" -> 0x8CF0B4;
            case "light", "holy" -> 0xFFE680;
            default -> 0xCFE8FF;
        };
    }
}
