package dev.itzgamesgd.rpgmod.client.growth;

import dev.itzgamesgd.rpgmod.core.GrowthParticles;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/**
 * Animated 6-frame billboard particle for growth moments (enhance spark, breakthrough ring motes,
 * rune infusion sparks, and level-up stars).
 */
public final class GrowthParticle extends SingleQuadParticle {
    private static int pendingTint = 0xFFFFFF;

    private final SpriteSet sprites;
    private final float baseSize;
    private final float drag;
    private final float rise;

    private GrowthParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd,
                           SpriteSet sprites, RandomSource random, int life, float size, float drag, float rise, int tint) {
        super(level, x, y, z, xd, yd, zd, sprites.first());
        this.sprites = sprites;
        this.lifetime = life;
        this.baseSize = size;
        this.quadSize = size * 0.7F;
        this.drag = drag;
        this.rise = rise;
        this.hasPhysics = false;
        this.rCol = ((tint >> 16) & 0xFF) / 255.0F;
        this.gCol = ((tint >> 8) & 0xFF) / 255.0F;
        this.bCol = (tint & 0xFF) / 255.0F;
        this.alpha = 0.95F;
        this.setSpriteFromAge(sprites);
    }

    /** Sets the tint for the next default {@code rune_infuse} particle spawned on the client thread. */
    public static void tintNext(int rgb) {
        pendingTint = rgb & 0xFFFFFF;
    }

    /** Registers client providers for all six {@link GrowthParticles} types. */
    public static void install() {
        ParticleProviderRegistry registry = ParticleProviderRegistry.getInstance();
        registry.register(GrowthParticles.ENHANCE_SPARK, sprites -> provider(sprites, 14, 0.22F, 0.91F, 0.008F, false));
        registry.register(GrowthParticles.BREAKTHROUGH_RING, sprites -> provider(sprites, 18, 0.34F, 0.93F, 0.006F, false));
        registry.register(GrowthParticles.RUNE_INFUSE, sprites -> provider(sprites, 16, 0.22F, 0.92F, 0.012F, true));
        registry.register(GrowthParticles.RUNE_INFUSE_FIRE, sprites -> provider(sprites, 16, 0.24F, 0.92F, 0.014F, false));
        registry.register(GrowthParticles.RUNE_INFUSE_LIGHTNING, sprites -> provider(sprites, 12, 0.24F, 0.89F, 0.008F, false));
        registry.register(GrowthParticles.RUNE_INFUSE_WIND, sprites -> provider(sprites, 14, 0.24F, 0.91F, 0.016F, false));
        registry.register(GrowthParticles.RUNE_INFUSE_ICE, sprites -> provider(sprites, 18, 0.22F, 0.9F, -0.004F, false));
        registry.register(GrowthParticles.LEVEL_UP, sprites -> provider(sprites, 20, 0.26F, 0.94F, 0.016F, false));
    }

    private static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites, int baseLife, float baseSize, float drag, float rise, boolean useTint) {
        return (type, level, x, y, z, xd, yd, zd, random) -> {
            int tint = useTint ? pendingTint : 0xFFFFFF;
            if (useTint) pendingTint = 0xFFFFFF;
            int life = Math.max(8, baseLife + random.nextInt(5) - 2);
            float size = baseSize * (0.85F + random.nextFloat() * 0.35F);
            return new GrowthParticle(level, x, y, z, xd, yd, zd, sprites, random, life, size, drag, rise, tint);
        };
    }

    @Override
    public void tick() {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;
        if (this.age++ >= this.lifetime) {
            this.remove();
            return;
        }
        this.xd *= this.drag;
        this.yd = this.yd * this.drag + this.rise;
        this.zd *= this.drag;
        this.move(this.xd, this.yd, this.zd);
        float progress = (float) this.age / this.lifetime;
        // Soft swell then fade, avoiding harsh flicker.
        float curve = (float) Math.sin(Math.min(1.0F, progress) * Math.PI);
        this.quadSize = this.baseSize * (0.55F + 0.55F * curve);
        this.alpha = Math.max(0.05F, 1.0F - progress * progress);
        this.setSpriteFromAge(this.sprites);
    }

    @Override
    public Layer getLayer() {
        return Layer.TRANSLUCENT;
    }

    @Override
    public int getLightCoords(float partialTick) {
        return 0xF000F0;
    }
}
