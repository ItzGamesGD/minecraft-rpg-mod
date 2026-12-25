package dev.itzgamesgd.rpgmod.combat.dummy;

import com.mojang.math.Transformation;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.ui.PrivateText;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Straw men that can be struck (decision 0063): each blow shows its damage, to the one who dealt it. */
public final class Dummies {
    private static final int CHECK_EVERY_TICKS = 40;
    /** How long a number is there, and how many one player sees at most. */
    private static final int NUMBER_TICKS = 18;
    private static final int NUMBERS = 16;

    private static volatile Dummies current;
    private static EntityType<TrainingDummy> type;

    private record Number(PrivateText text, UUID reader, int until) {
    }

    private final PlaceLookup places;
    private final DataFolder<DummyYard> yards = DataFolders.register("dummies", (id, json) -> DummyYard.parse(json), (files, problem) -> { });
    private final Map<UUID, Bout> bouts = new HashMap<>();
    private final List<Number> numbers = new ArrayList<>();

    private Dummies(PlaceLookup places) {
        this.places = places;
    }

    /** Called once by the combat module. */
    public static void install(PlaceLookup places) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, RpgIds.id("training_dummy"));
        type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.<TrainingDummy>of(TrainingDummy::new, MobCategory.MISC)
                .sized(1.12F, TrainingDummy.HEIGHT).eyeHeight(1.6F).clientTrackingRange(4).noSave().noLootTable().build(key));
        FabricDefaultAttributeRegistry.register(type, TrainingDummy.attributes());
        Dummies dummies = new Dummies(places);
        current = dummies;
        ServerTickEvents.END_SERVER_TICK.register(dummies::tick);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
            if (entity instanceof TrainingDummy dummy && source.getEntity() instanceof ServerPlayer player && taken > 0) dummies.struck(player, dummy, source, taken);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> dummies.bouts.remove(listener.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            dummies.bouts.clear();
            dummies.numbers.clear();
        });
    }

    public static Dummies current() {
        return current;
    }

    public static EntityType<TrainingDummy> type() {
        return type;
    }

    private void tick(MinecraftServer server) {
        int now = server.getTickCount();
        numbers.removeIf(number -> {
            if (now < number.until && !number.text.isRemoved()) {
                number.text.setPos(number.text.position().add(0, 0.045, 0));
                return false;
            }
            number.text.discard();
            return true;
        });
        if (now % CHECK_EVERY_TICKS != 0 || server.getPlayerList().getPlayers().isEmpty()) return;
        ServerLevel level = server.overworld();
        yards.all().values().forEach(yard -> places.anchor(server, yard.place()).ifPresent(anchor -> yard.at().forEach(spot -> {
            BlockPos column = anchor.column(spot.x(), spot.z());
            if (!level.areEntitiesLoaded(ChunkPos.pack(column)) || !level.isPositionEntityTicking(column)) return;
            ensure(level, column.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ()) - 3));
        })));
    }

    /** One around the straw man whose post stands on this ground, and none where there is no straw man. */
    public void ensure(ServerLevel level, BlockPos feet) {
        List<TrainingDummy> there = level.getEntitiesOfClass(TrainingDummy.class, new AABB(feet).inflate(0.2, 2, 0.2));
        boolean straw = level.getBlockState(feet.above()).is(Blocks.HAY_BLOCK);
        there.stream().skip(straw ? 1 : 0).forEach(TrainingDummy::discard);
        if (!straw || !there.isEmpty()) return;
        TrainingDummy dummy = type.create(level, EntitySpawnReason.COMMAND);
        dummy.snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0, 0);
        level.addFreshEntity(dummy);
    }

    private void struck(ServerPlayer player, TrainingDummy dummy, DamageSource source, float damage) {
        int now = player.level().getServer().getTickCount();
        Bout bout = bouts.computeIfAbsent(player.getUUID(), id -> new Bout());
        bout.add(damage, now);
        player.sendOverlayMessage(Component.translatable("message.rpgmod.dummy", round(bout.total()), bout.blows(), round(bout.perSecond())));
        // Out of the straw towards whoever struck, a little to one side, so that the next one does not cover it.
        Vec3 toward = new Vec3(player.getX() - dummy.getX(), 0, player.getZ() - dummy.getZ()).normalize().scale(0.85);
        double aside = (player.getRandom().nextDouble() - 0.5) * 1.1;
        boolean fire = source.is(DamageTypeTags.IS_FIRE);
        PrivateText text = new PrivateText(player, Component.literal(round(damage)).withStyle(ChatFormatting.BOLD, fire ? ChatFormatting.GOLD : ChatFormatting.WHITE), 1);
        text.setTransformation(new Transformation(new Matrix4f().scale(0.65F)));
        text.setPos(dummy.getX() + toward.x - toward.z * aside, dummy.getY() + 1.4 + player.getRandom().nextDouble() * 0.4, dummy.getZ() + toward.z + toward.x * aside);
        player.level().addFreshEntity(text);
        numbers.add(new Number(text, player.getUUID(), now + NUMBER_TICKS));
        numbers.stream().filter(number -> number.reader.equals(player.getUUID())).skip(NUMBERS).findFirst().ifPresent(more ->
                numbers.stream().filter(number -> number.reader.equals(player.getUUID())).findFirst().ifPresent(oldest -> {
                    oldest.text.discard();
                    numbers.remove(oldest);
                }));
        player.level().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.HAY_BLOCK.defaultBlockState()),
                dummy.getX() + toward.x * 0.7, dummy.getY() + 1.4, dummy.getZ() + toward.z * 0.7, 8, 0.2, 0.3, 0.2, 0.05);
    }

    private static String round(double damage) {
        return damage < 10 ? String.valueOf(Math.round(damage * 10) / 10.0) : String.valueOf(Math.round(damage));
    }

    /** What this player has dealt in one go, for tests. */
    public double dealt(ServerPlayer player) {
        Bout bout = bouts.get(player.getUUID());
        return bout == null ? 0 : bout.total();
    }

    /** The numbers this player sees now, for tests. */
    public List<PrivateText> numbers(ServerPlayer player) {
        return numbers.stream().filter(number -> number.reader.equals(player.getUUID())).map(Number::text).toList();
    }
}
