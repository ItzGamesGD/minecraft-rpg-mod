package dev.itzgamesgd.rpgmod.combat.mob;

import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RegionLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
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

/** The entity types of the goblins, the bandits, the beasts and the orcs and where they appear. */
public final class Goblins {
    /** Blocks around the world's start that stay free of them. */
    private static final int QUIET = 48;
    /** Places goblins and beasts stay out of, and off anyone inside, with how far from the middle that holds (decisions 0031 to 0033). */
    private static final Map<String, Integer> SAFE = Map.of("forest_village", 58, "forest_clearing", 30, "forest_rest", 24, "mage_tower", 50);
    /** They do not appear this close to such a place either. */
    private static final int MARGIN = 16;
    private static PlaceLookup places;
    private static final Map<Goblin.Kind, EntityType<Goblin>> TYPES = new EnumMap<>(Goblin.Kind.class);

    private static DataFolder<AttackPattern> patterns;

    private Goblins() {
    }

    /** How this kind strikes. */
    public static AttackPattern pattern(Goblin.Kind kind) {
        return patterns.get(RpgIds.id(kind.id())).orElse(AttackPattern.FALLBACK);
    }

    public static EntityType<Goblin> type(Goblin.Kind kind) {
        return TYPES.get(kind);
    }

    /** Registers them. Called once by the combat module. */
    public static void install(RegionLookup regions, PlaceLookup lookup) {
        places = lookup;
        patterns = DataFolders.register("mobs", (id, json) -> AttackPattern.parse(json), (files, problem) -> {
            for (Goblin.Kind kind : Goblin.Kind.values()) {
                if (!files.containsKey(RpgIds.id(kind.id()))) problem.accept("nothing says how " + kind.id() + " strikes");
            }
            files.forEach((id, pattern) -> {
                pattern.armor().ifPresent(armor -> armor.opensTo().check(text -> problem.accept(id + " " + text)));
                pattern.blunt().ifPresent(blunt -> blunt.until().check(text -> problem.accept(id + " " + text)));
                pattern.habits().forEach(habit -> habit.when().ifPresent(when -> when.check(text -> problem.accept(id + " " + text))));
            });
        });
        for (Goblin.Kind kind : Goblin.Kind.values()) {
            ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, RpgIds.id(kind.id()));
            EntityType<Goblin> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder
                    .<Goblin>of((t, level) -> new Goblin(t, level, kind), MobCategory.MONSTER)
                    .sized(kind.width(), kind.height).eyeHeight(kind.height * 0.82F).clientTrackingRange(8).notInPeaceful().noLootTable().build(key));
            TYPES.put(kind, type);
            FabricDefaultAttributeRegistry.register(type, kind.attributes());
            // By day too: they are what the forest is hunted for. Only in the 'RPG' world.
            SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (t, level, reason, pos, random) -> inRpgWorld(regions, level.getLevel(), pos) && !nearStart(level.getLevel(), pos)
                            && safePlace(level.getLevel(), pos.getX(), pos.getZ(), MARGIN).isEmpty());
        }
        WarBanner.install();
        // The land biomes of the forest region. The dark wood says itself who is there (decision 0088).
        var forest = BiomeSelectors.includeByKey(Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.FLOWER_FOREST, Biomes.DARK_FOREST);
        BiomeModifications.addSpawn(forest, MobCategory.MONSTER, type(Goblin.Kind.MOSSEAR), 90, 2, 4);
        BiomeModifications.addSpawn(forest, MobCategory.MONSTER, type(Goblin.Kind.OLIVEEAR), 60, 1, 2);
        BiomeModifications.addSpawn(forest, MobCategory.MONSTER, type(Goblin.Kind.COINPOUCH), 20, 1, 1);
    }

    /** Whether a spot is where goblins do not go. */
    public static boolean isSafe(ServerLevel level, double x, double z) {
        return safePlace(level, x, z, 0).isPresent();
    }

    /** Where a goblin that got into a safe place runs to: straight out. */
    static Vec3 wayOut(ServerLevel level, Vec3 from) {
        Safe place = safePlace(level, from.x, from.z, 0).orElseThrow();
        Vec3 out = new Vec3(from.x - place.x(), 0, from.z - place.z());
        out = out.lengthSqr() < 1 ? new Vec3(0, 0, -1) : out.normalize();
        double far = place.radius() + MARGIN;
        return new Vec3(place.x() + out.x * far, from.y, place.z() + out.z * far);
    }

    private record Safe(int x, int z, int radius) {
    }

    private static Optional<Safe> safePlace(ServerLevel level, double x, double z, int margin) {
        if (level != level.getServer().overworld()) return Optional.empty();
        for (Map.Entry<String, Integer> safe : SAFE.entrySet()) {
            PlaceLookup.Anchor at = places.anchor(level.getServer(), safe.getKey()).orElse(null);
            if (at != null && Math.hypot(x - at.x(), z - at.z()) < safe.getValue() + margin) {
                return Optional.of(new Safe(at.x(), at.z(), safe.getValue()));
            }
        }
        return Optional.empty();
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
