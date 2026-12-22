package dev.itzgamesgd.rpgmod.gametest.world;

import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.world.RegionBiomeSource;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.presets.WorldPreset;

/**
 * Decision 0013 visual check: a real client joins a dedicated server running the 'RPG' world type, flies to the middle
 * of each region and to each kind of border, and takes a slanted view and a straight-down view at each. The chat in
 * the corner shows {@code /rpgmod zone where} for that spot. Opt-in with {@code -Drpgmod.regions=true}. Log markers:
 * {@code RPG_REGION_SHOT <name> <x> <z> <surface y>} and {@code RPG_REGION_THUMB <name> <n>/<total> <base64 jpeg>}.
 */
public final class RegionCaptureClientTest implements FabricClientGameTest {
    private static final long SEED = 20261222L;

    private record Spot(String name, double x, double z, float yaw) {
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
        properties.setProperty("view-distance", "12");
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
            int shots = 0;
            for (Spot spot : spots(layout)) {
                int surface = server.computeOnServer(s -> {
                    ServerLevel level = s.overworld();
                    int bx = (int) Math.floor(spot.x());
                    int bz = (int) Math.floor(spot.z());
                    level.getChunk(bx >> 4, bz >> 4);
                    return level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
                });
                shots += capture(context, server, connection, spot, surface + 45, 25.0F, "view");
                shots += capture(context, server, connection, spot, surface + 90, 90.0F, "top");
            }
            System.out.println("RPG_REGIONS_COMPLETE shots=" + shots);
        }
    }

    private static List<Spot> spots(RegionLayout layout) {
        List<Spot> spots = new ArrayList<>();
        for (String id : layout.regionIds()) {
            RegionLayout.Point p = layout.middleOf(id);
            spots.add(new Spot("region-" + id, p.x(), p.z(), 180.0F));
        }
        // The river around the forest, crossed going north into the plains.
        RegionLayout.Point river = RegionLayout.polar(0.0, layout.centerRadius() - 40);
        spots.add(new Spot("border-river-forest-plains", river.x(), river.z(), 180.0F));
        // The ridge between the plains and the volcano, seen from the plains side.
        RegionLayout.Point ridge = layout.ringLine(1, layout.centerRadius() + (layout.radius() - layout.centerRadius()) * 0.45);
        RegionLayout.Point plainsSide = RegionLayout.polar(layout.startAngle() + layout.sectorAngle() * 0.96,
                Math.hypot(ridge.x(), ridge.z()));
        spots.add(new Spot("border-ridge-plains-volcano", plainsSide.x(), plainsSide.z(), yawToward(plainsSide, ridge)));
        // The edge of the map, north of the plains, looking out.
        RegionLayout.Point edge = RegionLayout.polar(0.0, layout.radius() - 70);
        spots.add(new Spot("border-edge-north", edge.x(), edge.z(), 180.0F));
        return spots;
    }

    /** Minecraft yaw (0 = south, 90 = west) that looks from one point to another. */
    private static float yawToward(RegionLayout.Point from, RegionLayout.Point to) {
        return (float) Math.toDegrees(Math.atan2(-(to.x() - from.x()), to.z() - from.z()));
    }

    private static int capture(ClientGameTestContext context, TestDedicatedServerContext server,
                               TestDedicatedServerConnection connection, Spot spot, int y, float pitch, String kind) {
        server.runOnServer(s -> {
            ServerPlayer player = player(s);
            player.teleportTo(s.overworld(), spot.x(), y, spot.z(), Set.<Relative>of(), spot.yaw(), pitch, true);
            s.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "rpgmod zone where");
        });
        connection.waitForClientboundPackets();
        context.waitTicks(260);
        connection.waitForClientboundPackets();
        String name = "regions-" + spot.name() + "-" + kind;
        Path file = context.takeScreenshot(name);
        System.out.printf("RPG_REGION_SHOT %s %d %d %d%n", name, (int) spot.x(), (int) spot.z(), y);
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
        return 1;
    }

    private static void command(MinecraftServer s, String command) {
        s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), command);
    }

    private static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }
}
