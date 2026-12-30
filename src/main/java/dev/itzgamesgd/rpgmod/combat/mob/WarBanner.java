package dev.itzgamesgd.rpgmod.combat.mob;

import dev.itzgamesgd.rpgmod.combat.fight.Effect;
import dev.itzgamesgd.rpgmod.combat.moves.MoveCues;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The banner a centurion of the orcs sets up in a fight (decision 0091). While it stands, the orcs around it strike harder
 * and take less. It falls after a few blows, however strong they are, and with whoever set it up.
 */
public final class WarBanner extends Mob implements Enemy {
    /** How many blows bring it down. */
    public static final int BLOWS = 3;
    /** And how long it stands if nobody strikes it. */
    private static final int STANDS_TICKS = 30 * 20;
    private static final int RED = 0xE03A2E;

    private static EntityType<WarBanner> type;

    private Goblin owner;
    private double reach;

    private WarBanner(EntityType<? extends WarBanner> type, Level level) {
        super(type, level);
        setNoAi(true);
    }

    static void install() {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, RpgIds.id("orc_banner"));
        type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.<WarBanner>of(WarBanner::new, MobCategory.MISC)
                .sized(0.9F, 2.9F).eyeHeight(1.6F).clientTrackingRange(8).noSave().noLootTable().build(key));
        AttributeSupplier.Builder attributes = Mob.createMobAttributes().add(Attributes.MAX_HEALTH, BLOWS).add(Attributes.KNOCKBACK_RESISTANCE, 1);
        FabricDefaultAttributeRegistry.register(type, attributes);
    }

    public static EntityType<WarBanner> type() {
        return type;
    }

    /** In front of whoever sets it up, or where they stand if there is no room. */
    static WarBanner plant(Goblin owner, double reach) {
        ServerLevel level = (ServerLevel) owner.level();
        WarBanner banner = type.create(level, EntitySpawnReason.MOB_SUMMONED);
        banner.owner = owner;
        banner.reach = reach;
        Vec3 ahead = owner.position().add(Vec3.directionFromRotation(0, owner.yBodyRot).scale(owner.getBbWidth() + 0.4));
        Vec3 at = level.noCollision(banner, banner.getDimensions(banner.getPose()).makeBoundingBox(ahead)) ? ahead : owner.position();
        banner.snapTo(at.x, at.y, at.z, owner.yBodyRot, 0);
        banner.setYBodyRot(owner.yBodyRot);
        banner.setYHeadRot(owner.yBodyRot);
        level.addFreshEntity(banner);
        Effect.of(Effect.Kind.SLAM, banner, at, 2.4, RED).show(level);
        RpgSounds.SMASH.play(banner, 1.5, 0.9);
        return banner;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive()) return;
        if (owner == null || owner.isRemoved() || !owner.isAlive() || tickCount > STANDS_TICKS) {
            fall();
            return;
        }
        List<Goblin> all = new ArrayList<>(owner.companions(reach * 2));
        all.add(owner);
        all.removeIf(one -> one.distanceTo(this) > reach);
        all.forEach(Goblin::rouse);
        if (tickCount % 8 != 1) return;
        DustParticleOptions red = new DustParticleOptions(RED, 1.2F);
        for (Goblin one : all) level.sendParticles(red, one.getX(), one.getY() + one.getBbHeight() * 0.6, one.getZ(), 4, one.getBbWidth() * 0.5, one.getBbHeight() * 0.3, one.getBbWidth() * 0.5, 0);
        // As far as it is seen, so that one can also lure them away from it.
        for (int i = 0; i < 40; i++) {
            double angle = 2 * Math.PI * (i + (tickCount / 8 % 2) * 0.5) / 40;
            level.sendParticles(red, getX() + Math.cos(angle) * reach, getY() + 0.15, getZ() + Math.sin(angle) * reach, 1, 0, 0.05, 0, 0);
        }
    }

    /** Each blow counts for one, whoever deals it and with whatever; nobody but players strikes it. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (!(source.getEntity() instanceof ServerPlayer) || amount <= 0) return false;
        return super.hurtServer(level, source, 1);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level) breaks(level);
        MoveCues.BROKEN.play(this, 0.5);
    }

    /** With its owner, or because it has stood long enough. */
    void fall() {
        if (isRemoved()) return;
        if (level() instanceof ServerLevel level) breaks(level);
        discard();
    }

    private void breaks(ServerLevel level) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SPRUCE_PLANKS.defaultBlockState()), getX(), getY() + 1.4, getZ(), 40, 0.2, 0.8, 0.2, 0.1);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.NETHER_WART_BLOCK.defaultBlockState()), getX(), getY() + 1.9, getZ(), 40, 0.4, 0.5, 0.4, 0.1);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity other) {
    }

    @Override
    public void push(Vec3 by) {
    }

    @Override
    public void setTarget(LivingEntity target) {
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WOOD_BREAK;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WOOD_BREAK;
    }
}
