package dev.itzgamesgd.rpgmod.gametest.world;

import dev.itzgamesgd.rpgmod.zone.layout.Landmark;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.world.RegionBiomeSource;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.presets.WorldPreset;

/**
 * Decisions 0013 and 0014 visual check: a real client joins a dedicated server running the 'RPG' world type, flies to
 * the middle of each region, to each landmark and to each kind of border, and takes a slanted view and a straight-down
 * view at each. It also draws the biome map and the height map of the same world into {@code rpg-world/}, to compare.
 * The chat in the corner shows {@code /rpgmod zone where} for that spot. Opt-in with {@code -Drpgmod.regions=true};
 * {@code -Drpgmod.regions.only=volcano,winter} keeps only the spots whose name contains one of the words. Log markers:
 * {@code RPG_REGION_SHOT <name> <x> <z> <camera y>} and {@code RPG_REGION_THUMB <name> <n>/<total> <base64 jpeg>}.
 */
public final class RegionCaptureClientTest implements FabricClientGameTest {
    private static final long SEED = 20261222L;

    /** Ticks to wait for new ground to be generated, sent and drawn; software rendering is slow. */
    private static final int CHUNK_TIMEOUT = 20 * 240;

    /** Chunks the server sends and the client draws. Whatever a photo should show has to be within 16 times this. */
    private static final int VIEW_DISTANCE = 12;

    /**
     * What to photograph. The straight-down photo is taken {@code above} blocks over (x, z). The slanted one is taken
     * from {@code back} blocks away, {@code up} blocks over the ground of (x, z), looking at it.
     */
    private record Spot(String name, double x, double z, float yaw, int back, int up, int above) {
        Spot {
            if (Math.max(Math.hypot(back, up), above) >= VIEW_DISTANCE * 16) {
                throw new IllegalArgumentException(name + " is photographed from beyond the view distance");
            }
        }
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.regions")) {
            System.out.println("RPG_REGIONS_SKIPPED (set -Drpgmod.regions=true to run)");
            return;
        }
        Properties properties = new Properties();
        properties.setProperty("online-mode", "false");
        properties.setProperty("difficulty", "peaceful");
        properties.setProperty("spawn-monsters", "false");
        properties.setProperty("level-type", "rpgmod:rpg");
        properties.setProperty("level-seed", Long.toString(SEED));
        // The test runs server and client in step, so one slow software-rendered frame looks like a hung server.
        properties.setProperty("max-tick-time", "-1");
        properties.setProperty("view-distance", Integer.toString(VIEW_DISTANCE));
        // The test world is made by the client's world-creation screen before the server starts, so level-type in the
        // server properties is never read. Pick the 'RPG' preset and the seed on that screen instead. The consistent
        // test settings would switch it back to a flat world.
        ResourceKey<WorldPreset> rpg = ResourceKey.create(Registries.WORLD_PRESET,
            Identifier.fromNamespaceAndPath("rpgmod", "rpg"));
        try (TestDedicatedServerContext server = context.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(creator -> {
                    Holder<WorldPreset> preset = creator.getSettings().worldgenLoadContext()
                        .lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(rpg);
                    creator.setWorldType(new WorldCreationUiState.WorldTypeEntry(preset));
                    creator.setSeed(Long.toString(SEED));
                })
                .createServer(properties);
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            // The test framework sets the client to 5 chunks, 80 blocks. Ground further below the camera than that is not
            // drawn, and a straight-down photo then shows the noon moon under the horizon.
            // The server has to be told as well, or it keeps sending 5 chunks.
            context.runOnClient(c -> {
                c.options.renderDistance().set(VIEW_DISTANCE);
                c.options.broadcastOptions();
            });
            connection.waitForClientboundPackets();
            context.waitTicks(20);
            RegionLayout layout = server.computeOnServer(s -> {
                if (!(s.overworld().getChunkSource().getGenerator().getBiomeSource() instanceof RegionBiomeSource source)) {
                    throw new AssertionError("the server world is not the RPG world type: "
                        + s.overworld().getChunkSource().getGenerator().getBiomeSource().getClass().getName());
                }
                command(s, "time set 6000");
                command(s, "gamerule advance_time false");
                command(s, "weather clear");
                command(s, "gamerule spawn_mobs false");
                player(s).setGameMode(GameType.SPECTATOR);
                return source.layout();
            });
            server.runOnServer(s -> drawMaps(s.overworld()));
            int shots = 0;
            for (Spot spot : spots(layout)) {
                int ground = server.computeOnServer(s -> {
                    ServerLevel level = s.overworld();
                    int bx = (int) Math.floor(spot.x());
                    int bz = (int) Math.floor(spot.z());
                    level.getChunk(bx >> 4, bz >> 4);
                    return level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
                });
                double yaw = Math.toRadians(spot.yaw());
                RegionLayout.Point from = new RegionLayout.Point(spot.x() + Math.sin(yaw) * spot.back(), spot.z() - Math.cos(yaw) * spot.back());
                float pitch = (float) Math.toDegrees(Math.atan2(spot.up(), spot.back()));
                capture(context, server, connection, spot, from, ground + spot.up(), pitch, "view");
                capture(context, server, connection, spot, new RegionLayout.Point(spot.x(), spot.z()), ground + spot.above(), 90.0F, "top");
                shots += 2;
            }
            System.out.println("RPG_REGIONS_COMPLETE shots=" + shots);
        }
    }

    private static List<Spot> spots(RegionLayout layout) {
        List<Spot> spots = new ArrayList<>();
        for (String id : layout.regionIds()) {
            RegionLayout.Point p = layout.middleOf(id);
            spots.add(new Spot("region-" + id, p.x(), p.z(), 180.0F, 90, 50, 90));
        }
        // Landmarks are higher and wider, so the camera stands further away.
        for (Landmark landmark : layout.landmarks()) {
            RegionLayout.Point p = layout.centerOf(landmark);
            spots.add(new Spot("landmark-" + landmark.id(), p.x(), p.z(), 180.0F, 150, 60, 130));
        }
        // The river around the forest, crossed going north into the plains.
        RegionLayout.Point river = RegionLayout.polar(0.0, layout.centerRadius());
        spots.add(new Spot("border-river-forest-plains", river.x(), river.z(), 180.0F, 60, 45, 90));
        // The ridge between the plains and the volcano, seen from the plains side.
        RegionLayout.Point ridge = layout.ringLine(1, layout.centerRadius() + (layout.radius() - layout.centerRadius()) * 0.45);
        RegionLayout.Point plainsSide = RegionLayout.polar(layout.startAngle() + layout.sectorAngle() * 0.96,
                Math.hypot(ridge.x(), ridge.z()));
        spots.add(new Spot("border-ridge-plains-volcano", ridge.x(), ridge.z(), yawToward(plainsSide, ridge), 80, 40, 90));
        // The edge of the map, north of the plains, looking out.
        RegionLayout.Point edge = RegionLayout.polar(0.0, layout.radius());
        spots.add(new Spot("border-edge-north", edge.x(), edge.z(), 180.0F, 90, 40, 90));
        String only = System.getProperty("rpgmod.regions.only", "");
        if (!only.isBlank()) spots.removeIf(spot -> Arrays.stream(only.split(",")).noneMatch(spot.name()::contains));
        return spots;
    }

    /** The biome map and the height map of this very world, next to the photos. */
    private static void drawMaps(ServerLevel level) {
        NoiseBasedChunkGenerator generator = (NoiseBasedChunkGenerator) level.getChunkSource().getGenerator();
        RegionBiomeSource source = (RegionBiomeSource) generator.getBiomeSource();
        RandomState random = level.getChunkSource().randomState();
        RpgTerrainGameTests.World world = new RpgTerrainGameTests.World(level, generator, random, source.layout());
        try {
            RpgWorldMap.write(RpgWorldMap.render(source, source.createResolver(random.createClimateSampler(SamplerContext.EMPTY_UNCACHED)), 16, 1.15), Path.of("rpg-world", "rpg-worldmap.png"));
            RpgWorldMap.write(RpgWorldMap.renderHeights(source.layout(), world::plannedHeight, 8, 1.1), Path.of("rpg-world", "rpg-heightmap.png"));
        } catch (IOException e) {
            throw new AssertionError("could not write the maps: " + e, e);
        }
    }

    /** Minecraft yaw (0 = south, 90 = west) that looks from one point to another. */
    private static float yawToward(RegionLayout.Point from, RegionLayout.Point to) {
        return (float) Math.toDegrees(Math.atan2(-(to.x() - from.x()), to.z() - from.z()));
    }

    private static void capture(ClientGameTestContext context, TestDedicatedServerContext server,
                                                TestDedicatedServerConnection connection, Spot spot, RegionLayout.Point from, int y, float pitch,
                                String kind) {
        server.runOnServer(s -> {
            ServerPlayer player = player(s);
            player.teleportTo(s.overworld(), from.x(), y, from.z(), Set.<Relative>of(), spot.yaw(), pitch, true);
            s.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "rpgmod zone where");
        });
        connection.waitForClientboundPackets();
        // The framework's own download wait asks for a square of chunks, but a server only sends a circle.
        context.waitFor(RegionCaptureClientTest::hasGroundInView, CHUNK_TIMEOUT);
        connection.waitForChunksRender(false, CHUNK_TIMEOUT);
        String name = "regions-" + spot.name() + "-" + kind;
        Path file = context.takeScreenshot(name);
        System.out.printf("RPG_REGION_SHOT %s %d %d %d%n", name, (int) from.x(), (int) from.z(), y);
        try {
            BufferedImage full = ImageIO.read(file.toFile());
            BufferedImage thumb = new BufferedImage(480, 270, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = thumb.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(full, 0, 0, 480, 270, null);
            g.dispose();
            RpgWorldMap.printBase64("RPG_REGION_THUMB", name, thumb, "jpg");
        } catch (Exception e) {
            System.out.println("RPG_REGION_THUMB_FAILED " + name + " " + e);
        }
    }

    private static boolean hasGroundInView(Minecraft client) {
        ChunkPos center = client.player.chunkPosition();
        int radius = VIEW_DISTANCE - 1;
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (x * x + z * z <= radius * radius && !client.level.getChunkSource().hasChunk(center.x() + x, center.z() + z)) return false;
            }
        }
        return true;
    }

    private static void command(MinecraftServer s, String command) {
        s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), command);
    }

    private static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }
}
