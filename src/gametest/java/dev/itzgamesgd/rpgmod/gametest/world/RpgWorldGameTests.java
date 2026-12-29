package dev.itzgamesgd.rpgmod.gametest.world;

import dev.itzgamesgd.rpgmod.RpgMod;
import dev.itzgamesgd.rpgmod.core.RegionLevelLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.zone.ZoneModule;
import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionHit;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.world.RegionBiomeSource;
import dev.itzgamesgd.rpgmod.zone.world.RegionPalette;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.presets.WorldPreset;

/**
 * Decision 0013 checks on a real server: the 'RPG' world type is registered and listed, its biome source puts every
 * region where the layout says with that region's biomes, borders and the outside get their biomes, the border
 * feature is registered, and the forest has region level 1. Also draws the world map from above (PNG plus an ASCII
 * version in the log) from the real biome source and its climate noise. Terrain has its own checks in
 * {@link RpgTerrainGameTests}.
 */
public final class RpgWorldGameTests {
    static final ResourceKey<WorldPreset> RPG = ResourceKey.create(Registries.WORLD_PRESET, RpgIds.id("rpg"));
    private static final long SEED = 20261222L;

    static RegionBiomeSource rpgBiomeSource(RegistryAccess registries) {
        WorldPreset preset = registries.lookupOrThrow(Registries.WORLD_PRESET).get(RPG)
                .orElseThrow(() -> new AssertionError("world preset rpgmod:rpg is not registered")).value();
        LevelStem overworld = preset.overworld().orElseThrow(() -> new AssertionError("rpgmod:rpg has no overworld"));
        BiomeSource source = overworld.generator().getBiomeSource();
        if (!(source instanceof RegionBiomeSource region)) {
            throw new AssertionError("rpgmod:rpg overworld biome source is " + source.getClass().getName());
        }
        return region;
    }

    static BiomeResolver resolver(RegistryAccess registries, RegionBiomeSource source) {
        NoiseBasedChunkGenerator generator = (NoiseBasedChunkGenerator) registries.lookupOrThrow(Registries.WORLD_PRESET)
                .getOrThrow(RPG).value().overworld().orElseThrow().generator();
        NoiseGeneratorSettings settings = generator.generatorSettings().value();
        RandomState random = RandomState.create(registries.lookupOrThrow(Registries.NOISE), SEED, settings);
        return source.createResolver(random.createClimateSampler(SamplerContext.EMPTY_UNCACHED));
    }

    private static Holder<Biome> biomeAt(BiomeResolver resolver, double x, double z) {
        return resolver.getNoiseBiome(QuartPos.fromBlock((int) Math.floor(x)), QuartPos.fromBlock(64), QuartPos.fromBlock((int) Math.floor(z)));
    }

    /** Decisions 0035 and 0053: the files of the packs name real spots, those on roads away from the village and the start. */
    @GameTest
    public void everyPackHasASpot(GameTestHelper ctx) throws java.io.IOException {
        RegionLayout layout = rpgBiomeSource(ctx.getLevel().registryAccess()).layout();
        var files = ctx.getLevel().getServer().getResourceManager().listResources("packs", id -> id.getPath().endsWith(".json"));
        ctx.assertTrue(files.size() >= 2, "the road has its packs");
        for (var file : files.entrySet()) {
            try (var reader = file.getValue().openAsReader()) {
                var pack = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                if (pack.has("place")) {
                    String place = pack.get("place").getAsString();
                    PlaceSlot slot = layout.places().stream().filter(p -> p.id().equals(place)).findFirst().orElseThrow(() -> new AssertionError(file.getKey() + " is in no place"));
                    var offset = pack.getAsJsonArray("offset");
                    double off = Math.hypot(offset.get(0).getAsInt(), offset.get(1).getAsInt());
                    ctx.assertTrue(off + pack.get("spread").getAsInt() <= slot.radius(), file.getKey() + " is " + Math.round(off) + " blocks off the middle of " + place);
                    continue;
                }
                var at = dev.itzgamesgd.rpgmod.zone.RpgWorld.column(layout, pack.get("trail").getAsString(), pack.get("at").getAsInt(), pack.get("side").getAsInt())
                        .orElseThrow(() -> new AssertionError(file.getKey() + " is on no road"));
                for (PlaceSlot place : layout.places()) {
                    double away = Math.hypot(layout.centerOf(place).x() - at.getX(), layout.centerOf(place).z() - at.getZ());
                    ctx.assertTrue(away > place.radius() + 45, file.getKey() + " is only " + Math.round(away) + " blocks from the middle of " + place.id());
                }
            }
        }
        ctx.succeed();
    }

    @GameTest
    public void rpgWorldTypeIsRegisteredAndListed(GameTestHelper ctx) {
        RegistryAccess registries = ctx.getLevel().registryAccess();
        RegionBiomeSource source = rpgBiomeSource(registries);
        TagKey<WorldPreset> normal = TagKey.create(Registries.WORLD_PRESET, Identifier.withDefaultNamespace("normal"));
        boolean listed = registries.lookupOrThrow(Registries.WORLD_PRESET).get(normal)
                .map(set -> set.stream().anyMatch(h -> h.is(RPG))).orElse(false);
        ctx.assertTrue(listed, "rpgmod:rpg should be in the world type list (tag minecraft:normal)");
        ctx.assertTrue(source.layout().regionIds().equals(java.util.List.of("forest", "plains", "volcano", "winter", "desert")),
                "regions should be forest in the center, then plains, volcano, winter, desert clockwise: " + source.layout().regionIds());
        ctx.assertTrue(registries.lookupOrThrow(Registries.PLACED_FEATURE).get(ZoneModule.BORDER_FEATURE).isPresent(),
                "placed feature rpgmod:region_border should be registered");
        ctx.assertTrue(registries.lookupOrThrow(Registries.PLACED_FEATURE).get(ZoneModule.LAKE_FEATURE).isPresent(),
                "placed feature rpgmod:landmark_lake should be registered");
        // The game numbers grass and ores by the order of the biomes, so it must not differ from launch to launch.
        ctx.assertTrue(source.possibleBiomes().stream().limit(3).map(b -> b.unwrapKey().orElseThrow().identifier().toString()).toList()
                .equals(java.util.List.of("rpgmod:dunes", "minecraft:stony_peaks", "minecraft:river")), "biomes should start with those of desert, the first region by name");
        ctx.succeed();
    }

    @GameTest
    public void regionsLandAtTheirCoordinates(GameTestHelper ctx) {
        RegistryAccess registries = ctx.getLevel().registryAccess();
        RegionBiomeSource source = rpgBiomeSource(registries);
        RegionLayout layout = source.layout();
        BiomeResolver resolver = resolver(registries, source);
        ctx.assertTrue("winter".equals(layout.opposite("plains").orElse(null)), "winter should be opposite plains");
        ctx.assertTrue("desert".equals(layout.opposite("volcano").orElse(null)), "desert should be opposite volcano");
        for (String id : layout.regionIds()) {
            RegionPalette palette = source.palettes().get(id);
            int checked = 0;
            for (double along = 0.2; along <= 0.8; along += 0.15) {
                for (double depth = 0.2; depth <= 0.8; depth += 0.15) {
                    RegionLayout.Point p = layout.relative(id, along, depth);
                    RegionHit hit = layout.at(p.x(), p.z());
                    if (hit.onBorder()) continue;
                    ctx.assertTrue(id.equals(hit.region()), id + " point " + p + " is in " + hit.region());
                    Holder<Biome> biome = biomeAt(resolver, p.x(), p.z());
                    Holder<Biome> landmark = layout.landmarkAt(p.x(), p.z()).map(l -> source.landmarkBiomes().get(l.id())).orElse(null);
                    boolean place = layout.places().stream().filter(s -> source.placeBiomes().containsKey(s.id())).anyMatch(s -> {
                        RegionLayout.Point c = layout.centerOf(s);
                        RegionBiomeSource.PlaceBiome own = source.placeBiomes().get(s.id());
                        return Math.hypot(p.x() - c.x(), p.z() - c.z()) <= s.radius() * own.reach() && biome.equals(own.biome());
                    });
                    ctx.assertTrue(palette.contains(biome) || biome.equals(landmark) || place || source.trailBiomes().values().stream().anyMatch(trail -> biome.equals(trail.biome())), id + " at " + p.blockX() + " " + p.blockZ() + " has biome "
                            + biome.unwrapKey().map(k -> k.identifier().toString()).orElse("?") + ", not one of its own");
                    checked++;
                }
            }
            ctx.assertTrue(checked >= 10, id + " only " + checked + " points checked");
            RpgMod.LOGGER.info("RPG_WORLD region {} middle {} checked {} points", id, layout.middleOf(id), checked);
        }
        RegionLayout.Point river = RegionLayout.polar(0.0, layout.centerRadius());
        Holder<Biome> riverBiome = biomeAt(resolver, river.x(), river.z() - 1);
        ctx.assertTrue(source.palettes().get("plains").river().equals(riverBiome) || source.palettes().get("forest").river().equals(riverBiome),
                "the forest edge north should be a river biome");
        RegionLayout.Point ridge = layout.ringLine(1, layout.centerRadius() + (layout.radius() - layout.centerRadius()) / 2);
        Holder<Biome> ridgeBiome = biomeAt(resolver, ridge.x(), ridge.z());
        ctx.assertTrue(source.palettes().get("plains").peaks().equals(ridgeBiome) || source.palettes().get("volcano").peaks().equals(ridgeBiome),
                "the plains and volcano border should be a peaks biome");
        Holder<Biome> outside = biomeAt(resolver, 0, -(layout.radius() + 400));
        ctx.assertTrue(source.outside().possibleBiomes().contains(outside), "outside the map should be a vanilla biome");
        for (PlaceSlot slot : layout.places()) {
            RegionLayout.Point c = layout.centerOf(slot);
            ctx.assertTrue(slot.region().equals(layout.at(c.x(), c.z()).region()), "place " + slot.id() + " is outside its region");
        }
        ctx.succeed();
    }

    @GameTest
    public void forestHasRegionLevelOne(GameTestHelper ctx) {
        Optional<RegionLevelLookup> levels = RpgMod.services().find(RegionLevelLookup.class);
        ctx.assertTrue(levels.isPresent(), "RegionLevelLookup should be registered");
        ctx.assertTrue(levels.get().levelOf("forest").orElse(-1) == 1, "forest should be level 1");
        ctx.assertTrue(levels.get().levelOf("volcano").isEmpty(), "volcano has no level yet (open in DESIGN §8)");
        ctx.succeed();
    }

    @GameTest
    public void drawsTheWorldMap(GameTestHelper ctx) {
        RegistryAccess registries = ctx.getLevel().registryAccess();
        RegionBiomeSource source = rpgBiomeSource(registries);
        BiomeResolver resolver = resolver(registries, source);
        try {
            BufferedImage image = RpgWorldMap.render(source, resolver, 16, 1.15);
            Path file = RpgWorldMap.write(image, Path.of("rpg-world", "rpg-worldmap.png"));
            System.out.println("RPG_WORLD_MAP " + file + " " + image.getWidth() + "x" + image.getHeight());
            System.out.println("RPG_WORLD_ASCII\n" + RpgWorldMap.ascii(source.layout(), 72));
            RpgWorldMap.printBase64("RPG_WORLD_MAP_B64", "rpg-worldmap.png", image, "png");
        } catch (Exception e) {
            throw new AssertionError("world map failed: " + e, e);
        }
        ctx.succeed();
    }
}
