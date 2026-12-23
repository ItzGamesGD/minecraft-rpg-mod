package dev.itzgamesgd.rpgmod.combat.mob;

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

/** The goblins' entity types and where they appear. */
public final class Goblins {
    /** Blocks around the world's start that stay free of them. */
    private static final int QUIET = 48;
    private static final Map<Goblin.Kind, EntityType<Goblin>> TYPES = new EnumMap<>(Goblin.Kind.class);

    private Goblins() {
    }

    public static EntityType<Goblin> type(Goblin.Kind kind) {
        return TYPES.get(kind);
    }

    /** Registers them. Called once by the combat module. */
    public static void install(RegionLookup regions) {
        for (Goblin.Kind kind : Goblin.Kind.values()) {
            ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, RpgIds.id(kind.id()));
            EntityType<Goblin> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder
                    .<Goblin>of((t, level) -> new Goblin(t, level, kind), MobCategory.MONSTER)
                    .sized(0.65F, kind.height).eyeHeight(kind.height * 0.82F).clientTrackingRange(8).notInPeaceful().noLootTable().build(key));
            TYPES.put(kind, type);
            FabricDefaultAttributeRegistry.register(type, kind.attributes());
            // By day too: they are what the forest is hunted for. Only in the 'RPG' world.
            SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (t, level, reason, pos, random) -> regions.regionAt(level.getLevel().getServer(), pos.getX(), pos.getZ()).isPresent()
                            && !nearStart(level.getLevel(), pos));
        }
        // The land biomes of the forest region.
        var forest = BiomeSelectors.includeByKey(Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.FLOWER_FOREST, Biomes.DARK_FOREST);
        BiomeModifications.addSpawn(forest, MobCategory.MONSTER, type(Goblin.Kind.MOSSEAR), 90, 2, 4);
        BiomeModifications.addSpawn(forest, MobCategory.MONSTER, type(Goblin.Kind.OLIVEEAR), 60, 1, 2);
        BiomeModifications.addSpawn(forest, MobCategory.MONSTER, type(Goblin.Kind.COINPOUCH), 20, 1, 1);
    }

    private static boolean nearStart(ServerLevel level, BlockPos pos) {
        BlockPos start = level.getRespawnData().pos();
        return Math.abs(start.getX() - pos.getX()) < QUIET && Math.abs(start.getZ() - pos.getZ()) < QUIET;
    }
}
