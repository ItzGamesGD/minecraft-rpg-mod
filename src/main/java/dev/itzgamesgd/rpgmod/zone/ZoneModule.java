package dev.itzgamesgd.rpgmod.zone;

import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.DungeonLookup;
import dev.itzgamesgd.rpgmod.core.NpcLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RegionLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.core.StoryLookup;
import dev.itzgamesgd.rpgmod.core.TrailLookup;
import dev.itzgamesgd.rpgmod.zone.barrier.Barriers;
import dev.itzgamesgd.rpgmod.zone.dungeon.DungeonGate;
import dev.itzgamesgd.rpgmod.zone.dungeon.Dungeons;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.structure.SiteStructure;
import dev.itzgamesgd.rpgmod.zone.training.Trainings;
import dev.itzgamesgd.rpgmod.zone.world.LandmarkLakeFeature;
import dev.itzgamesgd.rpgmod.zone.world.LayoutFunction;
import dev.itzgamesgd.rpgmod.zone.world.RegionBiomeSource;
import dev.itzgamesgd.rpgmod.zone.world.RegionBorderFeature;
import dev.itzgamesgd.rpgmod.zone.world.RegionTerrain;
import dev.itzgamesgd.rpgmod.zone.world.TrailFeature;
import java.util.Optional;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.storage.LevelData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Zones (decisions 0012 to 0015): the 'RPG' world type with its region layout, terrain and structures, visible region borders, the zone registry
 * of reserved places, and {@link RegionLookup} for other features.
 */
public final class ZoneModule implements RpgModule {
    private static volatile Dungeons dungeons;
    private static volatile Trainings trainings;
    private static final Logger LOGGER = LoggerFactory.getLogger(RpgIds.MOD_ID + "/zone");
    public static final ResourceKey<PlacedFeature> BORDER_FEATURE = ResourceKey.create(Registries.PLACED_FEATURE,
            RpgIds.id("region_border"));
    public static final ResourceKey<PlacedFeature> TRAIL_FEATURE = ResourceKey.create(Registries.PLACED_FEATURE,
            RpgIds.id("trail"));
    public static final ResourceKey<PlacedFeature> TRAIL_CLEARING_FEATURE = ResourceKey.create(Registries.PLACED_FEATURE,
            RpgIds.id("trail_clearing"));
    public static final ResourceKey<PlacedFeature> LAKE_FEATURE = ResourceKey.create(Registries.PLACED_FEATURE,
            RpgIds.id("landmark_lake"));

    @Override
    public String id() {
        return "zone";
    }

    @Override
    public void initialize(RpgServices services) {
        Registry.register(BuiltInRegistries.BIOME_SOURCE, RpgIds.id("region_layout"), RegionBiomeSource.CODEC);
        Registry.register(BuiltInRegistries.FEATURE_TYPE, RpgIds.id("region_border"), RegionBorderFeature.CODEC);
        Registry.register(BuiltInRegistries.FEATURE_TYPE, RpgIds.id("landmark_lake"), LandmarkLakeFeature.CODEC);
        Registry.register(BuiltInRegistries.FEATURE_TYPE, RpgIds.id("trail"), TrailFeature.CODEC);
        Registry.register(BuiltInRegistries.CHUNK_GENERATOR, RpgIds.id("regions"), RegionTerrain.CODEC);
        LayoutFunction.register();
        SiteStructure.register();
        // By tag, not foundInOverworld(): that one only sees the minecraft:overworld dimension. These features do nothing
        // in a world without a region layout.
        Predicate<BiomeSelectionContext> overworld = BiomeSelectors.tag(BiomeTags.IS_OVERWORLD);
        BiomeModifications.addFeature(overworld, GenerationStep.Decoration.RAW_GENERATION, BORDER_FEATURE);
        BiomeModifications.addFeature(overworld, GenerationStep.Decoration.RAW_GENERATION, LAKE_FEATURE);
        // Rivers have to be there before the bridges.
        BiomeModifications.addFeature(overworld, GenerationStep.Decoration.LAKES, TRAIL_FEATURE);
        BiomeModifications.addFeature(overworld, GenerationStep.Decoration.TOP_LAYER_MODIFICATION, TRAIL_CLEARING_FEATURE);
        RpgWorld world = new RpgWorld();
        services.register(RegionLookup.class, world);
        services.register(PlaceLookup.class, world);
        services.register(TrailLookup.class, world);
        Whereabouts.register(world, world);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> RpgWorld.layout(server).ifPresent(layout -> {
            if (server.overworld().getGameTime() == 0L) {
                startAt(server.overworld(), layout.start(), layout.startYaw());
                settle(server);
            }
            int added = ZoneRegistry.of(server).seed(layout);
            LOGGER.info("RPG world: map radius {}, {} regions, {} places recorded ({} new)", layout.radius(),
                    layout.regionIds().size(), ZoneRegistry.of(server).places().size(), added);
        }));
        Barriers.install();
        dungeons(services, world);
        trainings = Trainings.install(() -> services.find(NpcLookup.class));
        PlaceWatch watch = new PlaceWatch();
        ServerTickEvents.END_SERVER_TICK.register(watch::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> watch.forget(listener.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> watch.clear());
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> ZoneCommands.register(dispatcher, services));
    }

    /** Dungeons and what they need to hear of (decision 0055). */
    private static void dungeons(RpgServices services, RpgWorld world) {
        // Combat starts later than this.
        Dungeons all = new Dungeons(world, world, () -> services.find(CombatLookup.class), () -> services.find(StoryLookup.class));
        dungeons = all;
        services.register(DungeonLookup.class, all);
        ServerTickEvents.END_SERVER_TICK.register(all::tick);
        ServerEntityEvents.ENTITY_LOAD.register(all::loaded);
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> all.joined(listener.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> all.forgetWindow(listener.getPlayer().getUUID()));
        ServerPlayerEvents.AFTER_RESPAWN.register((before, player, alive) -> all.respawned(before, player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> all.clear());
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> all.register(dispatcher));
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            // Tags are not sent to clients, so only the server can tell what this is.
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer server)) return InteractionResult.PASS;
            Optional<String> id = DungeonGate.idOf(entity);
            id.ifPresent(at -> {
                if (level.dimension() == Trainings.DIMENSION) trainings.leave(server);
                else all.use(server, at);
            });
            return id.isPresent() ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });
        // A stone is woken by a hand or by a blow, whichever comes first to mind.
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> hand == InteractionHand.MAIN_HAND && level.dimension() == Dungeons.DIMENSION && player instanceof ServerPlayer server
                && all.touched(server, hit.getBlockPos()) ? InteractionResult.SUCCESS : InteractionResult.PASS);
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> level.dimension() == Dungeons.DIMENSION && player instanceof ServerPlayer server
                && all.touched(server, pos) ? InteractionResult.SUCCESS : InteractionResult.PASS);
        // Nobody digs around a barred door, or builds over what is fought there.
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> !ownRooms(level) || player.isCreative());
        UseBlockCallback.EVENT.register((player, level, hand, hit) ->
                ownRooms(level) && !player.isCreative() && !player.getItemInHand(hand).isEmpty() && builds(player.getItemInHand(hand).getItem())
                        ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    private static boolean ownRooms(Level level) {
        return level.dimension() == Dungeons.DIMENSION || level.dimension() == Trainings.DIMENSION;
    }

    private static boolean builds(Item item) {
        return item instanceof BlockItem || item instanceof BucketItem;
    }

    /** The installed dungeons, for tests and for the client that draws their window. */
    public static Dungeons dungeons() {
        return dungeons;
    }

    /** The installed exercises, likewise. */
    public static Trainings trainings() {
        return trainings;
    }

    /** What a new 'RPG' world is played with (decision 0042). Only once, so that whoever runs it can change any of it. */
    private static void settle(MinecraftServer server) {
        GameRules rules = server.overworld().getGameRules();
        rules.set(GameRules.ADVANCE_TIME, false, server);
        rules.set(GameRules.KEEP_INVENTORY, true, server);
        // The mod's own packs and bosses come all the same.
        rules.set(GameRules.SPAWN_MONSTERS, false, server);
        rules.set(GameRules.SPAWN_PATROLS, false, server);
        rules.set(GameRules.SPAWN_PHANTOMS, false, server);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set 6000");
    }

    /** Moves the world spawn of a new world to the layout's start, so players do not begin in the crown of the World Tree. */
    private static void startAt(ServerLevel level, RegionLayout.Point start, float yaw) {
        level.getChunk(start.blockX() >> 4, start.blockZ() >> 4);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, start.blockX(), start.blockZ());
        // Everyone on the same spot: the game would scatter them up to ten blocks around, into a tree or onto a roof.
        level.getGameRules().set(GameRules.RESPAWN_RADIUS, 0, level.getServer());
        level.setRespawnData(LevelData.RespawnData.of(level.dimension(), new BlockPos(start.blockX(), y, start.blockZ()), yaw, 0.0F));
    }
}
