package dev.itzgamesgd.rpgmod.gametest.world;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.zone.layout.Facing;
import dev.itzgamesgd.rpgmod.zone.layout.Landmark;
import dev.itzgamesgd.rpgmod.zone.layout.LavaFlow;
import dev.itzgamesgd.rpgmod.zone.layout.RegionHit;
import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.world.RegionBiomeSource;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * Decision 0014 checks. The GameTest server has the shipped 'RPG' overworld as a second dimension (see
 * {@code gametestRpgDimension} in build.gradle), so these read the heights its generator gives and generate real
 * chunks at the landmarks: the volcano and its lava, the snow peak, the frozen lake, the dune and the mesa, the flat
 * start town, no sea inside the map, and vanilla ground outside it.
 */
public final class RpgTerrainGameTests {
    static final ResourceKey<Level> RPG_LEVEL = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath("rpgmod-gametest", "rpg"));

    /** The same with a few more places, see build.gradle. */
    static final ResourceKey<Level> PLACES_LEVEL = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath("rpgmod-gametest", "places"));

    /** The RPG dimension with what is needed to ask about its ground without generating chunks. */
    record World(ServerLevel level, NoiseBasedChunkGenerator generator, RandomState random, RegionLayout layout) {
        static World of(GameTestHelper ctx) {
            return of(ctx, RPG_LEVEL);
        }

        static World of(GameTestHelper ctx, ResourceKey<Level> key) {
            ServerLevel level = ctx.getLevel().getServer().getLevel(key);
            if (level == null) throw new AssertionError("the GameTest server has no " + key.identifier() + " dimension");
            if (!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator)
                    || !(generator.getBiomeSource() instanceof RegionBiomeSource source)) {
                throw new AssertionError("the RPG dimension does not use the RPG generator");
            }
            return new World(level, generator, level.getChunkSource().randomState(), source.layout());
        }

        /** First free block above the ground, before surface blocks, plants and borders. Water does not count as ground. */
        int ground(double x, double z) {
            return generator.getBaseHeight((int) Math.floor(x), (int) Math.floor(z), Heightmap.Types.OCEAN_FLOOR_WG, level, random);
        }

        /** The height the terrain files ask for, without the vanilla 3D noise. Fast enough to sample the whole map. */
        float plannedHeight(int x, int z) {
            // Vanilla's depth function is 1 + offset at y 0, and the ground is where it reaches 0, 128 blocks per unit.
            return 128.0F * random.getSampler(generator.generatorSettings().value().noiseRouter().depth())
                    .sampleValue(SamplerContext.EMPTY_UNCACHED, x, 0, z);
        }

        RegionLayout.Point center(String landmark) {
            return layout.centerOf(landmark(landmark));
        }

        Landmark landmark(String id) {
            return layout.landmarks().stream().filter(l -> l.id().equals(id)).findFirst()
                    .orElseThrow(() -> new AssertionError("no landmark " + id));
        }

        /** The real block at a column, generating its chunk. */
        BlockState block(double x, int y, double z) {
            BlockPos pos = BlockPos.containing(x, y, z);
            level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
            return level.getBlockState(pos);
        }

        int realSurface(double x, double z) {
            int bx = (int) Math.floor(x);
            int bz = (int) Math.floor(z);
            level.getChunk(bx >> 4, bz >> 4);
            return level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
        }
    }

    private static void between(GameTestHelper ctx, String what, int low, int high, int value) {
        System.out.println("RPG_TERRAIN " + what + " = " + value + " (expected " + low + " to " + high + ")");
        ctx.assertTrue(value >= low && value <= high, what + " is " + value + ", expected " + low + " to " + high);
    }

    private static void isBlock(GameTestHelper ctx, String what, BlockState state, Block... allowed) {
        System.out.println("RPG_TERRAIN " + what + " = " + state);
        ctx.assertTrue(List.of(allowed).contains(state.getBlock()), what + " is " + state + ", expected one of " + List.of(allowed));
    }

    @GameTest
    public void volcanoHasAHighRimAndALavaLake(GameTestHelper ctx) {
        World w = World.of(ctx);
        Landmark volcano = w.landmark("volcano_peak");
        RegionLayout.Point c = w.layout().centerOf(volcano);
        int level = volcano.lake().level();
        LavaFlow main = volcano.flows().stream().filter(f -> f.id().equals("main")).findFirst().orElseThrow();
        int peak = 0;
        for (int a = 0; a < 360; a += 10) {
            int rim = 0;
            for (double d = 0.16; d <= 0.28; d += 0.02) {
                RegionLayout.Point o = RegionLayout.polar(a, d * volcano.radius());
                rim = Math.max(rim, w.ground(c.x() + o.x(), c.z() + o.z()));
            }
            // One side is breached on purpose: there the lava spills over and drops a step or two into its flow.
            boolean breach = Math.abs(Math.IEEEremainder(a - main.angleAt(0.2), 360.0)) < 20.0;
            int low = breach ? level - 3 : level;
            ctx.assertTrue(rim >= low, "the crater rim at " + a + " degrees is " + rim + ", below " + low);
            peak = Math.max(peak, rim);
        }
        between(ctx, "volcano peak y", 180, 250, peak);
        between(ctx, "crater floor y", 160, level - 4, w.ground(c.x(), c.z()));
        RegionLayout.Point foot = RegionLayout.polar(90, volcano.radius());
        between(ctx, "volcano foot y", 63, 110, w.ground(c.x() + foot.x(), c.z() + foot.z()));
        isBlock(ctx, "crater surface", w.block(c.x(), level - 1, c.z()), Blocks.LAVA);
        isBlock(ctx, "above the lava", w.block(c.x(), level, c.z()), Blocks.AIR);
        RegionLayout.Point slope = RegionLayout.polar(90, volcano.radius() * 0.6);
        double sx = c.x() + slope.x();
        double sz = c.z() + slope.z();
        isBlock(ctx, "volcano slope", w.block(sx, w.realSurface(sx, sz) - 1, sz), Blocks.BASALT, Blocks.SMOOTH_BASALT,
                Blocks.BLACKSTONE, Blocks.MAGMA_BLOCK, Blocks.TUFF, Blocks.GRAVEL, Blocks.COBBLED_DEEPSLATE);

        // Lava runs down the outside too.
        for (LavaFlow flow : volcano.flows()) {
            if (!flow.block().equals("minecraft:lava")) continue;
            int lava = 0;
            int first = 0;
            int last = 0;
            for (double d = Math.max(flow.from(), 0.24); d < flow.to(); d += 0.04) {
                RegionLayout.Point o = RegionLayout.polar(flow.angleAt(d), d * volcano.radius());
                int top = w.realSurface(c.x() + o.x(), c.z() + o.z());
                if (first == 0) first = top;
                last = top;
                for (int dx = -2; dx <= 2; dx++) {
                    double x = c.x() + o.x() + dx;
                    double z = c.z() + o.z();
                    if (w.block(x, w.realSurface(x, z) - 1, z).is(Blocks.LAVA)) lava++;
                }
            }
            System.out.println("RPG_TERRAIN flow " + flow.id() + " from y " + first + " to " + last + ", lava blocks " + lava);
            ctx.assertTrue(lava >= 10, "flow " + flow.id() + " has only " + lava + " lava blocks");
            ctx.assertTrue(first - last >= 40, "flow " + flow.id() + " only drops from " + first + " to " + last);
        }
        ctx.succeed();
    }

    @GameTest
    public void winterHasTheHighestPeakAndAFrozenLake(GameTestHelper ctx) {
        World w = World.of(ctx);
        RegionLayout.Point peak = w.center("winter_peak");
        int top = w.ground(peak.x(), peak.z());
        between(ctx, "winter peak y", 210, 255, top);
        isBlock(ctx, "winter peak surface", w.block(peak.x(), w.realSurface(peak.x(), peak.z()) - 1, peak.z()), Blocks.SNOW_BLOCK,
                Blocks.SNOW, Blocks.STONE);
        Landmark lake = w.landmark("winter_lake");
        RegionLayout.Point c = w.layout().centerOf(lake);
        between(ctx, "winter lake floor y", 80, lake.lake().level() - 4, w.ground(c.x(), c.z()));
        isBlock(ctx, "winter lake surface", w.block(c.x(), lake.lake().level() - 1, c.z()), Blocks.ICE);
        isBlock(ctx, "under the ice", w.block(c.x(), lake.lake().level() - 2, c.z()), Blocks.WATER);
        ctx.succeed();
    }

    @GameTest
    public void desertHasAGreatDuneAndAMesa(GameTestHelper ctx) {
        World w = World.of(ctx);
        RegionLayout.Point dune = w.center("desert_great_dune");
        between(ctx, "great dune y", 115, 150, w.ground(dune.x(), dune.z()));
        isBlock(ctx, "great dune surface", w.block(dune.x(), w.realSurface(dune.x(), dune.z()) - 1, dune.z()), Blocks.SAND);
        RegionLayout.Point mesa = w.center("desert_mesa");
        between(ctx, "mesa top y", 100, 130, w.ground(mesa.x(), mesa.z()));
        ctx.succeed();
    }

    @GameTest
    public void startTownIsFlatAndTheWorldStartsThere(GameTestHelper ctx) {
        World w = World.of(ctx);
        int low = Integer.MAX_VALUE;
        int high = 0;
        for (int x = -96; x <= 96; x += 12) {
            for (int z = -96; z <= 96; z += 12) {
                if (Math.hypot(x, z) > 96) continue;
                int y = w.ground(x, z);
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
        }
        between(ctx, "start town lowest y", 66, 72, low);
        between(ctx, "start town height difference", 0, 5, high - low);
        ctx.assertTrue(w.generator().getOrigin(w.random()).equals(new ChunkPos(0, 0)),
                "the world should start at the middle of the forest");
        ctx.succeed();
    }

    /** No sea inside the map: every named spot is dry land and only the plains rivers and border river dip below sea level. */
    @GameTest
    public void noSeaInsideTheMap(GameTestHelper ctx) {
        World w = World.of(ctx);
        RegionLayout l = w.layout();
        int sea = w.generator().getSeaLevel();
        for (String id : l.regionIds()) {
            RegionLayout.Point p = l.middleOf(id);
            between(ctx, id + " middle y", sea, 255, w.ground(p.x(), p.z()));
        }
        l.slots().forEach(s -> {
            RegionLayout.Point p = l.centerOf(s);
            between(ctx, s.id() + " y", sea, 255, w.ground(p.x(), p.z()));
        });
        Map<String, int[]> count = new HashMap<>();
        for (int x = -l.radius(); x <= l.radius(); x += 16) {
            for (int z = -l.radius(); z <= l.radius(); z += 16) {
                RegionHit hit = l.at(x, z);
                if (!hit.inside() || hit.onBorder()) continue;
                int[] n = count.computeIfAbsent(hit.region(), k -> new int[2]);
                n[0]++;
                if (w.plannedHeight(x, z) < sea) n[1]++;
            }
        }
        for (String id : l.regionIds()) {
            int[] n = count.get(id);
            double share = 100.0 * n[1] / n[0];
            System.out.printf("RPG_TERRAIN %s below sea level: %.1f%% of %d columns%n", id, share, n[0]);
            double allowed = id.equals("plains") ? 8.0 : 0.5;
            ctx.assertTrue(share <= allowed, id + " has " + share + "% of its ground below sea level, allowed " + allowed + "%");
        }
        ctx.succeed();
    }

    /** The rivers of the plains are ground below sea level, so every one of them has to hold water up to sea level. */
    @GameTest
    public void plainsRiversHoldWater(GameTestHelper ctx) {
        World w = World.of(ctx);
        RegionLayout l = w.layout();
        int sea = w.generator().getSeaLevel();
        List<RegionLayout.Point> riverbeds = new ArrayList<>();
        for (int x = -l.radius(); x <= l.radius(); x += 48) {
            for (int z = -l.radius(); z <= l.radius(); z += 48) {
                RegionHit hit = l.at(x, z);
                if (hit.inside() && !hit.onBorder() && hit.region().equals("plains") && w.ground(x, z) < sea) {
                    riverbeds.add(new RegionLayout.Point(x, z));
                }
            }
        }
        int step = Math.max(1, riverbeds.size() / 16);
        List<String> dry = new ArrayList<>();
        int checked = 0;
        for (int i = 0; i < riverbeds.size(); i += step) {
            RegionLayout.Point p = riverbeds.get(i);
            checked++;
            BlockState top = w.block(p.x(), sea - 1, p.z());
            if (!top.is(Blocks.WATER)) dry.add(p + " ground " + w.ground(p.x(), p.z()) + " " + top.getBlock());
        }
        System.out.println("RPG_TERRAIN plains rivers: " + dry.size() + " dry of " + checked + " " + dry);
        ctx.assertTrue(checked > 0, "no river found in the plains");
        ctx.assertTrue(dry.isEmpty(), "dry riverbeds in the plains: " + dry);
        ctx.succeed();
    }

    /** The borders of decision 0013 still stand on the new ground: river, stone ridge, deepslate ridge. */
    @GameTest
    public void bordersStandOnTheNewGround(GameTestHelper ctx) {
        World w = World.of(ctx);
        RegionLayout l = w.layout();
        int sea = w.generator().getSeaLevel();
        RegionLayout.Point river = RegionLayout.polar(20, l.centerRadius());
        isBlock(ctx, "border river", w.block(river.x(), sea - 1, river.z()), Blocks.WATER);
        RegionLayout.Point ridge = l.ringLine(1, (l.centerRadius() + l.radius()) / 2);
        isBlock(ctx, "region ridge", w.block(ridge.x(), w.ground(ridge.x(), ridge.z()) + 10, ridge.z()), Blocks.STONE);
        RegionLayout.Point edge = RegionLayout.polar(20, l.radius());
        isBlock(ctx, "map edge ridge", w.block(edge.x(), Math.max(sea, w.ground(edge.x(), edge.z())) + 30, edge.z()), Blocks.DEEPSLATE);
        ctx.succeed();
    }

    /** Past the edge blend the ground is exactly what the vanilla overworld makes with this seed. */
    @GameTest
    public void outsideTheMapIsVanilla(GameTestHelper ctx) {
        World w = World.of(ctx);
        NoiseGeneratorSettings vanillaSettings = w.level().registryAccess().lookupOrThrow(Registries.NOISE_SETTINGS)
                .getOrThrow(NoiseGeneratorSettings.OVERWORLD).value();
        NoiseBasedChunkGenerator vanilla = new NoiseBasedChunkGenerator(w.generator().getBiomeSource(),
                Holder.direct(vanillaSettings));
        RandomState random = RandomState.create(w.level().registryAccess().lookupOrThrow(Registries.NOISE), w.level().getSeed(), vanillaSettings);
        for (int a = 0; a < 360; a += 15) {
            RegionLayout.Point p = RegionLayout.polar(a, w.layout().radius() + 100 + a);
            int expected = vanilla.getBaseHeight(p.blockX(), p.blockZ(), Heightmap.Types.OCEAN_FLOOR_WG, w.level(), random);
            ctx.assertTrue(w.ground(p.x(), p.z()) == expected, "ground outside the map at " + p + " is " + w.ground(p.x(), p.z())
                    + ", vanilla has " + expected);
        }
        ctx.succeed();
    }

    /** A world saves its terrain written out in full, and reads back the same ground without the mod's terrain files. */
    @GameTest
    public void savedWorldKeepsItsTerrain(GameTestHelper ctx) {
        savedWorldKeepsItsTerrain(ctx, World.of(ctx));
        // Here some places have a height that was found and not written down.
        savedWorldKeepsItsTerrain(ctx, World.of(ctx, PLACES_LEVEL));
        ctx.succeed();
    }

    private static void savedWorldKeepsItsTerrain(GameTestHelper ctx, World w) {
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, w.level().registryAccess());
        JsonElement saved = ChunkGenerator.CODEC.encodeStart(ops, w.generator()).getOrThrow();
        String text = saved.toString();
        System.out.println("RPG_TERRAIN saved generator: " + text.length() / 1024 + " KiB of JSON");
        // Written out carelessly, vanilla's functions are repeated inside each other and this passes 1 MiB.
        ctx.assertTrue(text.length() < 400 * 1024, "the saved generator is " + text.length() + " characters");
        ctx.assertTrue("minecraft:noise".equals(saved.getAsJsonObject().get("type").getAsString()), "a world should save minecraft:noise");
        ctx.assertFalse(text.contains("\"rpgmod:terrain/"), "saved terrain should not depend on the mod's terrain files");
        NoiseBasedChunkGenerator read = (NoiseBasedChunkGenerator) ChunkGenerator.CODEC.parse(ops, saved).getOrThrow();
        RandomState random = RandomState.create(w.level().registryAccess().lookupOrThrow(Registries.NOISE), w.level().getSeed(),
                read.generatorSettings().value());
        w.layout().slots().forEach(s -> {
            RegionLayout.Point p = w.layout().centerOf(s);
            int y = read.getBaseHeight(p.blockX(), p.blockZ(), Heightmap.Types.OCEAN_FLOOR_WG, w.level(), random);
            ctx.assertTrue(y == w.ground(p.x(), p.z()), s.id() + " moved from " + w.ground(p.x(), p.z()) + " to " + y + " after saving");
        });
    }

    /** A world saved before decision 0016 has each place's reach in its terrain and none in its layout. It has to load unchanged. */
    @GameTest
    public void olderWorldsKeepTheirPlaces(GameTestHelper ctx) {
        World w = World.of(ctx);
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, w.level().registryAccess());
        JsonElement old = JsonParser.parseString("""
                {"type": "rpgmod:at_places", "input": 100.0, "places": {"winter_boss": {"value": 134.0, "reach": 2.0}},
                 "spots": [{"x": 10.0, "z": 1822.0, "inner": 96.0, "outer": 192.0, "value": 134.0}]}""");
        DensityFunction read = DensityFunction.CODEC.parse(ops, old).getOrThrow();
        ctx.assertTrue(w.random().sampleBlockValueUncached(read, 10, 0, 1822) == 134.0F, "the place should be level");
        ctx.assertTrue(w.random().sampleBlockValueUncached(read, 10 + 144, 0, 1822) == 117.0F, "halfway down its slope");
        ctx.assertTrue(w.random().sampleBlockValueUncached(read, 10 + 192, 0, 1822) == 100.0F, "beyond it");
        JsonObject layout = w.layout().toJson();
        layout.remove("place_kinds");
        layout.getAsJsonArray("places").forEach(p -> {
            p.getAsJsonObject().remove("reach");
            p.getAsJsonObject().remove("facing");
        });
        for (PlaceSlot slot : RegionLayout.parse(layout).places()) {
            ctx.assertTrue(slot.range() == slot.radius() && slot.facing() == Facing.NORTH, slot + " should be as it was");
        }
        ctx.succeed();
    }

    @GameTest
    public void drawsTheHeightMap(GameTestHelper ctx) {
        World w = World.of(ctx);
        try {
            BufferedImage image = RpgWorldMap.renderHeights(w.layout(), w::plannedHeight, 8, 1.1);
            System.out.println("RPG_HEIGHT_MAP " + RpgWorldMap.write(image, Path.of("rpg-world", "rpg-heightmap.png")));
        } catch (Exception e) {
            throw new AssertionError("height map failed: " + e, e);
        }
        ctx.succeed();
    }
}
