package dev.itzgamesgd.rpgmod.npc;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * What one cannot walk through where a {@link Prop} is drawn (decision 0081): a box nobody sees. It only holds whoever sees the
 * prop, and lets clicks through to whoever stands behind it.
 */
public final class Solid extends Entity {
    private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(Solid.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(Solid.class, EntityDataSerializers.FLOAT);
    private static EntityType<Solid> type;

    private Optional<UUID> only = Optional.empty();

    Solid(EntityType<Solid> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    Solid(ServerLevel level, Optional<UUID> only, float width, float height) {
        this(type, level);
        this.only = only;
        entityData.set(WIDTH, width);
        entityData.set(HEIGHT, height);
        refreshDimensions();
    }

    /** Called once, while the mod starts. */
    static void register() {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, RpgIds.id("solid"));
        type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.<Solid>of(Solid::new, MobCategory.MISC)
                .sized(1, 1).clientTrackingRange(4).updateInterval(Integer.MAX_VALUE).noSave().noSummon().build(key));
    }

    /** For the client, which draws nothing. */
    public static EntityType<Solid> type() {
        return type;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(WIDTH, 1F);
        builder.define(HEIGHT, 1F);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> changed) {
        super.onSyncedDataUpdated(changed);
        if (WIDTH.equals(changed) || HEIGHT.equals(changed)) refreshDimensions();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.fixed(entityData.get(WIDTH), entityData.get(HEIGHT));
    }

    @Override
    public boolean canBeCollidedWith(Entity by) {
        return by instanceof Player && only.map(by.getUUID()::equals).orElse(true);
    }

    @Override
    public boolean broadcastToPlayer(ServerPlayer player) {
        return only.map(player.getUUID()::equals).orElse(true) && super.broadcastToPlayer(player);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public void tick() {
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
    }
}
