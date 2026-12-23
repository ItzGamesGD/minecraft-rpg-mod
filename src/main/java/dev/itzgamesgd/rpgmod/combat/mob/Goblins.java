package dev.itzgamesgd.rpgmod.combat.mob;

import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RegionLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** The goblins' entity types and where they appear. */
public final class Goblins {
    /** Blocks around the world's start that stay free of them. */
    private static final int QUIET = 48;
    /** The camp's palisade is 37 blocks from its middle (decision 0031). Goblins stay out of it and off anyone inside. */
    private static final String CAMP = "forest_camp";
    private static final double CAMP_RADIUS = 40;
    private static final double CAMP_QUIET = 56;
    private static PlaceLookup places;
    private static final Map<Goblin.Kind, EntityType<Goblin>> TYPES = new EnumMap<>(Goblin.Kind.class);

    private Goblins() {
    }

    public static EntityType<Goblin> type(Goblin.Kind kind) {
        return TYPES.get(kind);
    }

    /** Registers them. Called once by the combat module. */
    public static void install(RegionLookup regions, PlaceLookup lookup) {
        places = lookup;
        for (Goblin.Kind kind : Goblin.Kind.values()) {
            ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, RpgIds.id(kind.id()));
            EntityType<Goblin> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder
                    .<Goblin>of((t, level) -> new Goblin(t, level, kind), MobCategory.MONSTER)
                    .sized(0.65F, kind.height).eyeHeight(kind.height * 0.82F).clientTrackingRange(8).notInPeaceful().noLootTable().build(key));
            TYPES.put(kind, type);
            FabricDefaultAttributeRegistry.register(type, kind.attributes());
            // By day too: they are what the forest is hunted for. Only in the 'RPG' world.
            SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (t, level, reason, pos, random) -> inRpgWorld(regions, level.getLevel(), pos) && !nearStart(level.getLevel(), pos)
                            && fromCamp(level.getLevel(), pos.getX(), pos.getZ()) > CAMP_QUIET);
        }
        // The land biomes of the forest region.
        var forest = BiomeSelectors.includeByKey(Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.FLOWER_FOREST, Biomes.DARK_FOREST);
        BiomeModifications.addSpawn(forest, MobCategory.MONSTER, type(Goblin.Kind.MOSSEAR), 90, 2, 4);
        BiomeModifications.addSpawn(forest, MobCategory.MONSTER, type(Goblin.Kind.OLIVEEAR), 60, 1, 2);
        BiomeModifications.addSpawn(forest, MobCategory.MONSTER, type(Goblin.Kind.COINPOUCH), 20, 1, 1);
    }

    /** Whether a spot is inside the camp, where goblins do not go. */
    static boolean isSafe(ServerLevel level, double x, double z) {
        return fromCamp(level, x, z) < CAMP_RADIUS;
    }

    /** Where a goblin that got into the camp runs to: straight out. */
    static Vec3 wayOut(ServerLevel level, Vec3 from) {
        PlaceLookup.Anchor camp = places.anchor(level.getServer(), CAMP).orElseThrow();
        Vec3 out = new Vec3(from.x - camp.x(), 0, from.z - camp.z());
        out = out.lengthSqr() < 1 ? new Vec3(0, 0, -1) : out.normalize();
        return new Vec3(camp.x() + out.x * CAMP_QUIET, from.y, camp.z() + out.z * CAMP_QUIET);
    }

    /** Blocks to the middle of the camp, or more than any place is away if this world has none. */
    private static double fromCamp(ServerLevel level, double x, double z) {
        if (level != level.getServer().overworld()) return Double.MAX_VALUE;
        return places.anchor(level.getServer(), CAMP).map(c -> Math.hypot(x - c.x(), z - c.z())).orElse(Double.MAX_VALUE);
    }

    /** Regions are about the overworld only; the same column of another dimension is not in any. */
    private static boolean inRpgWorld(RegionLookup regions, ServerLevel level, BlockPos pos) {
        return level == level.getServer().overworld() && regions.regionAt(level.getServer(), pos.getX(), pos.getZ()).isPresent();
    }

    private static boolean nearStart(ServerLevel level, BlockPos pos) {
        BlockPos start = level.getRespawnData().pos();
        return Math.abs(start.getX() - pos.getX()) < QUIET && Math.abs(start.getZ() - pos.getZ()) < QUIET;
    }
}
