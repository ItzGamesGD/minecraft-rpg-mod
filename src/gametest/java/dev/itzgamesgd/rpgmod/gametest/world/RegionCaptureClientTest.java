package dev.itzgamesgd.rpgmod.gametest.world;

import dev.itzgamesgd.rpgmod.zone.layout.Landmark;
import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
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
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.presets.WorldPreset;

/**
 * Decisions 0013 to 0015 visual check: a real client joins a dedicated server running the 'RPG' world type, flies to
 * the middle of each region, to each landmark and to each kind of border, and takes a slanted view and a straight-down
 * view at each. Each place gets the same two, whether it is built or only reserved (decision 0016). It also draws the biome map and the height map of the same world into {@code rpg-world/}, to compare.
 * The chat in the corner shows {@code /rpgmod zone where} for that spot. Opt-in with {@code -Drpgmod.regions=true};
 * {@code -Drpgmod.regions.only=volcano,winter} keeps only the spots whose name contains one of the words, and {@code only=wild} (or {@code wild-goblin_den}) photographs scattered structures. Log markers:
 * {@code RPG_REGION_SHOT <name> <x> <z> <camera y>} and {@code RPG_REGION_THUMB <name> <n>/<total> <base64 jpeg>}.
 */
public final class RegionCaptureClientTest implements FabricClientGameTest {
    private static final long SEED = 20261222L;

    private static final String ONLY = System.getProperty("rpgmod.regions.only", "");

    /** Ticks to wait for new ground to be generated, sent and drawn; software rendering is slow. */
    private static final int CHUNK_TIMEOUT = 20 * 240;

    /**
     * Chunks the server sends and the client draws. Whatever a photo should show has to be within 16 times this. Making
     * the ground takes most of the time, so structures are photographed with no more than each needs, up to the widest.
     */
    private static final int VIEW_DISTANCE = 12;
    private static final int WIDEST_VIEW = 15;
    private static final int FARTHEST_VIEW = 28;

    /**
     * What to photograph. The straight-down photo is taken {@code above} blocks over (x, z). The slanted one is taken
     * from {@code back} blocks away, {@code up} blocks over the ground of (x, z), looking at it. No straight-down photo
     * if {@code above} is 0.
     */
    private record Spot(String name, double x, double z, float yaw, int back, int up, int above, int view) {
        Spot(String name, double x, double z, float yaw, int back, int up, int above) {
            this(name, x, z, yaw, back, up, above, VIEW_DISTANCE);
        }

        Spot {
            if (Math.max(Math.hypot(back, up), above) >= view * 16) {
                throw new IllegalArgumentException(name + " is photographed from beyond the view distance");
            }
        }
    }

    /**
     * A structure to photograph (decision 0015), from its front. {@code middle} is the middle of its ground; the camera
     * stands {@code back} blocks away and {@code up} blocks higher, or above the trees and hills there, and looks a third
     * of the way up the structure.
     */
    private record StructureSpot(String name, BlockPos middle, float yaw, int back, int up, int height, int above, int view) {
        static StructureSpot of(String kind, RpgStructureGameTests.Standing s, int back, int up) {
            Direction front = s.rotation().rotate(Direction.SOUTH);
            return new StructureSpot(kind + "-" + s.id(), s.middle(), front.getOpposite().toYRot(), back, up,
                    s.structure().min().getY() + s.structure().size().getY(), 0,
                    Math.clamp((back + s.structure().reach()) / 16 + 2, 7, WIDEST_VIEW));
        }

        /** The same, and one from straight above, from so high that the whole place is in it. */
        StructureSpot withTop(PlaceSlot slot) {
            int above = Math.min(height + slot.radius() * 3 / 2 + 10, WIDEST_VIEW * 16 - 10);
            return new StructureSpot(name, middle, yaw, back, up, height, above, Math.max(view, Math.min(above / 16 + 2, WIDEST_VIEW)));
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
        properties.setProperty("view-distance", Integer.toString(ONLY.contains("far-") ? FARTHEST_VIEW : WIDEST_VIEW));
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
            see(context, connection, VIEW_DISTANCE);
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
            // Decision 0015: a new world starts on the plaza, not in the crown of the World Tree.
            server.runOnServer(s -> {
                BlockPos spawn = s.overworld().getRespawnData().pos();
                System.out.println("RPG_REGION_START " + spawn.toShortString());
                if (spawn.getX() != layout.start().blockX() || spawn.getZ() != layout.start().blockZ() || spawn.getY() > 80) {
                    throw new AssertionError("a new world starts at " + spawn);
                }
            });
            server.runOnServer(s -> checkPlaceList(s, layout));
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
                see(context, connection, spot.view());
                double yaw = Math.toRadians(spot.yaw());
                RegionLayout.Point from = new RegionLayout.Point(spot.x() + Math.sin(yaw) * spot.back(), spot.z() - Math.cos(yaw) * spot.back());
                float pitch = (float) Math.toDegrees(Math.atan2(spot.up(), spot.back()));
                capture(context, server, connection, spot.name(), spot.yaw(), from, ground + spot.up(), pitch, "view");
                shots++;
                if (spot.above() == 0) continue;
                capture(context, server, connection, spot.name(), spot.yaw(), new RegionLayout.Point(spot.x(), spot.z()), ground + spot.above(), 90.0F, "top");
                shots++;
            }
            List<StructureSpot> structures = server.computeOnServer(s -> structureSpots(world(s.overworld())));
            for (StructureSpot spot : structures) {
                double yaw = Math.toRadians(spot.yaw());
                RegionLayout.Point from = new RegionLayout.Point(spot.middle().getX() + 0.5 + Math.sin(yaw) * spot.back(),
                        spot.middle().getZ() + 0.5 - Math.cos(yaw) * spot.back());
                int y = server.computeOnServer(s -> {
                    s.overworld().getChunk(from.blockX() >> 4, from.blockZ() >> 4);
                    int top = s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, from.blockX(), from.blockZ());
                    return Math.max(spot.middle().getY() + spot.up(), top + 5);
                });
                float pitch = (float) Math.toDegrees(Math.atan2(y + 1.6 - spot.middle().getY() - spot.height() / 3.0, spot.back()));
                see(context, connection, spot.view());
                capture(context, server, connection, spot.name(), spot.yaw(), from, y, pitch, "view");
                shots++;
                if (spot.above() == 0) continue;
                capture(context, server, connection, spot.name(), spot.yaw(), new RegionLayout.Point(spot.middle().getX() + 0.5, spot.middle().getZ() + 0.5),
                        spot.middle().getY() + spot.above(), 90.0F, "top");
                shots++;
            }
            // One place at a time: making the ground of all of them in one go stops the server for so long that the player is dropped.
            for (PlaceSlot slot : layout.places()) {
                server.runOnServer(s -> checkTeleport(s, layout, slot));
                connection.waitForClientboundPackets();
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
        // The whole volcano from outside its foot, on all four sides. That takes a lot of ground, so only when asked for.
        if (ONLY.contains("far-")) {
            for (Landmark landmark : layout.landmarks()) {
                RegionLayout.Point p = layout.centerOf(landmark);
                for (int yaw = 0; yaw < 360; yaw += 90) {
                    spots.add(new Spot("far-" + landmark.id() + "-" + yaw, p.x(), p.z(), yaw, landmark.radius() + 20, 0, 0, FARTHEST_VIEW));
                }
            }
        }
        if (!ONLY.isBlank()) spots.removeIf(spot -> !asked(spot.name()));
        return spots;
    }

    /** Each place, with its structure or as reserved land, and, only when asked for by name, the first of each scattered kind. */
    private static List<StructureSpot> structureSpots(RpgTerrainGameTests.World world) {
        List<StructureSpot> spots = new ArrayList<>();
        List<RpgStructureGameTests.Standing> placed = RpgStructureGameTests.placed(world);
        for (PlaceSlot slot : world.layout().places()) {
            RpgStructureGameTests.Standing s = placed.stream().filter(p -> p.structure().place().orElseThrow().equals(slot.id())).findFirst().orElse(null);
            if (s != null) {
                int reach = s.structure().reach();
                spots.add(StructureSpot.of("place", s, reach > 40 ? reach * 7 / 5 : 75, reach > 40 ? reach * 4 / 5 : 40).withTop(slot));
                continue;
            }
            // Only reserved: a photo of the land.
            RegionLayout.Point c = world.layout().centerOf(slot);
            BlockPos middle = new BlockPos(c.blockX(), world.ground(c.x(), c.z()) - 1, c.blockZ());
            spots.add(new StructureSpot("place-" + slot.id(), middle, 180.0F, slot.radius() * 7 / 5, slot.radius() * 4 / 5, 0, 0, 12).withTop(slot));
        }
        if (ONLY.contains("wild")) {
            for (RpgStructureGameTests.Standing s : RpgStructureGameTests.firstOfEachKind(RpgStructureGameTests.scattered(world))) {
                int reach = Math.max(s.structure().reach(), s.structure().size().getY() / 2);
                spots.add(StructureSpot.of("wild", s, reach * 2 + 6, reach + 6));
            }
        }
        if (!ONLY.isBlank()) spots.removeIf(spot -> !asked(spot.name()));
        return spots;
    }

    private static boolean asked(String name) {
        return Arrays.stream(ONLY.split(",")).anyMatch(name::contains);
    }

    private static RpgTerrainGameTests.World world(ServerLevel level) {
        NoiseBasedChunkGenerator generator = (NoiseBasedChunkGenerator) level.getChunkSource().getGenerator();
        return new RpgTerrainGameTests.World(level, generator, level.getChunkSource().randomState(),
                ((RegionBiomeSource) generator.getBiomeSource()).layout());
    }

    /** The biome map and the height map of this very world, next to the photos. */
    private static void drawMaps(ServerLevel level) {
        NoiseBasedChunkGenerator generator = (NoiseBasedChunkGenerator) level.getChunkSource().getGenerator();
        RegionBiomeSource source = (RegionBiomeSource) generator.getBiomeSource();
        RandomState random = level.getChunkSource().randomState();
        RpgTerrainGameTests.World world = world(level);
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
                                                TestDedicatedServerConnection connection, String spot, float yaw, RegionLayout.Point from,
                                int y, float pitch, String kind) {
        server.runOnServer(s -> {
            ServerPlayer player = player(s);
            player.teleportTo(s.overworld(), from.x(), y, from.z(), Set.<Relative>of(), yaw, pitch, true);
            s.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "rpgmod zone where");
        });
        connection.waitForClientboundPackets();
        // The framework's own download wait asks for a square of chunks, but a server only sends a circle.
        context.waitFor(RegionCaptureClientTest::hasGroundInView, CHUNK_TIMEOUT);
        connection.waitForChunksRender(false, CHUNK_TIMEOUT);
        String name = "regions-" + spot + "-" + kind;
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

    private static void see(ClientGameTestContext context, TestDedicatedServerConnection connection, int chunks) {
        context.runOnClient(c -> {
            c.options.renderDistance().set(chunks);
            c.options.broadcastOptions();
        });
        connection.waitForClientboundPackets();
        context.waitTicks(20);
    }

    private static boolean hasGroundInView(Minecraft client) {
        ChunkPos center = client.player.chunkPosition();
        int radius = client.options.renderDistance().get() - 1;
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

    /** {@code /rpgmod zone list} needs a running RPG world, which the GameTest server does not have. */
    private static void checkPlaceList(MinecraftServer s, RegionLayout layout) {
        List<String> said = new ArrayList<>();
        CommandSource listener = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                said.add(message.getString().strip());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        CommandSourceStack source = player(s).createCommandSourceStack().withSource(listener).withPermission(PermissionSet.ALL_PERMISSIONS);
        s.getCommands().performPrefixedCommand(source, "rpgmod zone list");
        said.forEach(line -> System.out.println("RPG_REGION_LIST " + line));
        for (PlaceSlot slot : layout.places()) {
            String state = slot.id().equals("volcano_town") ? "reserved" : "built";
            if (said.stream().noneMatch(l -> l.startsWith("place " + slot.id() + " " + slot.kind() + " " + state) && l.endsWith("facing north"))) {
                throw new AssertionError("/rpgmod zone list does not say that " + slot.id() + " is " + state + ": " + said);
            }
        }
    }

    private static void checkTeleport(MinecraftServer s, RegionLayout layout, PlaceSlot slot) {
        ServerPlayer player = player(s);
        s.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(PermissionSet.ALL_PERMISSIONS), "rpgmod zone tp " + slot.id());
        RegionLayout.Point c = layout.centerOf(slot);
        System.out.println("RPG_REGION_TP " + slot.id() + " " + player.blockPosition().toShortString());
        if (Math.hypot(player.getX() - c.x(), player.getZ() - c.z()) > slot.radius() + 2.0
                || !s.overworld().getBlockState(player.blockPosition().below()).isSolidRender()) {
            throw new AssertionError("/rpgmod zone tp " + slot.id() + " went to " + player.position());
        }
    }

    private static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }
}
