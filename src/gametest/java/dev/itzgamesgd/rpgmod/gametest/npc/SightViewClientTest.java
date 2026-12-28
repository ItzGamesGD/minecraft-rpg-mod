package dev.itzgamesgd.rpgmod.gametest.npc;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Decision 0081: what the story does to the world, stage after stage. {@code -Drpgmod.sightview.part} is {@code village},
 * {@code road}, {@code capital} or {@code hunting}, or {@code props} for everything it is put together from, each beside
 * someone ({@code -Drpgmod.sightview.only=tent,cart} for some of it). Opt-in with {@code -Drpgmod.sightview=true}.
 */
public final class SightViewClientTest implements FabricClientGameTest {
    private static final int FLOOR = 100;
    /** As a stage: after the last one. */
    private static final int OVER = 99;

    /** The sight that a picture beside the road shows. */
    private static final Map<String, String> BESIDE = Map.of("robbed", "peddler_robbed", "robbed_near", "peddler_robbed", "wreck", "wrecked_cart", "waits", "merchant_waits",
            "stranger", "stranger_watches");

    /** A spot in each town with nothing above its street. */
    private static final Map<String, int[]> STREETS = Map.of("forest_village", new int[] {0, 22}, "plains_town", new int[] {0, 34});

    /**
     * One picture.
     *
     * @param stage of the quest, from which on it is looked at
     * @param where a place, whose plan the two spots are in, or a road, of which they are how far along and how far to the side
     * @param above how far over the ground the player stands
     */
    private record View(String name, String quest, int stage, String where, int[] from, int[] at, int above) {
    }

    private static View view(String name, String quest, int stage, String where, int fromX, int fromZ, int atX, int atZ, int above) {
        return new View(name, quest, stage, where, new int[] {fromX, fromZ}, new int[] {atX, atZ}, above);
    }

    private static final Map<String, List<View>> VIEWS = Map.of(
            "village", List.of(
                    view("searchers", "first_road", 0, "forest_village", 0, 67, 0, 59, 0),
                    view("trains", "first_road", 7, "forest_village", -7, 3, -13, -1, 0),
                    view("stuck", "undercroft", 0, "forest_village", -1, -12, 1, -20, 0),
                    view("patrol_gate", "undercroft", 1, "forest_village", 1, 63, -3, 55, 0),
                    view("patrol_captain", "undercroft", 1, "forest_village", 2, 19, 0, 12, 0),
                    view("barricades_gate", "undercroft", 3, "forest_village", 0, 52, 1, 40, 0),
                    view("barricades_south", "undercroft", 3, "forest_village", 0, 34, 0, 22, 0),
                    view("barricades_hurt", "undercroft", 3, "forest_village", 2, 15, 7, 12, 0),
                    view("barricades_builder", "undercroft", 3, "forest_village", -1, 22, -5, 19, 0),
                    view("barricades_north", "undercroft", 3, "forest_village", 0, -38, 0, -28, 0),
                    view("barricades_east", "undercroft", 3, "forest_village", 13, 0, 20, 1, 0),
                    view("holes_west", "village_nights", 2, "forest_village", -4, -6, -8, -11, 1),
                    view("holes_east", "village_nights", 2, "forest_village", 13, -1, 19, -3, 0),
                    view("thanks", "village_nights", 6, "forest_village", 0, 1, 1, -8, 1),
                    view("thanks_stones", "village_nights", 6, "forest_village", -3, -7, -7, -11, 0),
                    view("guards", "merchant_road", 0, "forest_village", 0, -50, 2, -57, 0),
                    view("after_trophy", "merchant_road", 2, "forest_village", -3, -7, -6, -11, 0),
                    view("after_mounds", "merchant_road", 2, "forest_village", 13, -1, 19, -3, 0),
                    view("over_square", "undercroft_again", OVER, "forest_village", 0, 4, 0, -8, 1)),
            "road", List.of(
                    view("robbed", "first_road", 6, "forest_road", 556, 0, 566, 4, 0),
                    view("robbed_near", "first_road", 6, "forest_road", 562, 1, 568, 6, 0),
                    view("wreck", "undercroft", 0, "forest_road", 523, 0, 531, 4, 0),
                    view("waits", "merchant_road", 0, "forest_road", 485, 1, 492, 0, 0),
                    view("stranger", "merchant_road", 1, "forest_road", 496, 0, 503, 9, 0)),
            "capital", List.of(
                    view("held_gate", "first_road", 7, "plains_town", 0, 84, 0, 74, 0),
                    view("held_inside", "first_road", 7, "plains_town", 3, 58, 0, 68, 1),
                    view("notice_bandits", "first_road", 7, "plains_town", -23, 23, -23, 26, 0),
                    view("patrol_leaves", "undercroft", 0, "plains_town", -7, 22, -14, 25, 0),
                    view("notice_ruin", "undercroft", 0, "plains_town", -23, 23, -23, 26, 0),
                    view("peddler", "undercroft", 0, "plains_town", 13, 49, 15, 43, 0),
                    view("brought_in", "undercroft", 2, "plains_town", -23, 24, -21, 25, 0),
                    view("notice_nights", "undercroft", 3, "plains_town", -23, 23, -23, 26, 0),
                    view("notice_road", "merchant_road", 0, "plains_town", -23, 23, -23, 26, 0),
                    view("hurt", "merchant_road", 3, "plains_town", -17, 23, -19, 26, 0),
                    view("steel", "merchant_road", 3, "plains_town", -41, -6, -46, -9, 0),
                    view("cart", "merchant_road", 3, "plains_town", 2, 60, 11, 63, 0),
                    view("notice_deputy", "merchant_road", 3, "plains_town", -23, 23, -23, 26, 0),
                    view("notice_buyer", "stone_buyer", 0, "plains_town", -23, 23, -23, 26, 0),
                    view("hunters", "spreading_stones", 0, "plains_town", -12, 23, -16, 25, 0),
                    view("hunters_near", "spreading_stones", 0, "plains_town", -18, 23, -16, 25, 0),
                    view("notice_stones", "spreading_stones", 0, "plains_town", -23, 23, -23, 26, 0),
                    view("celebration", "undercroft_again", OVER, "plains_town", -9, 23, -15, 25, 0),
                    view("celebration_street", "undercroft_again", OVER, "plains_town", 0, 70, 0, 50, 1),
                    view("courier", "undercroft_again", OVER, "plains_town", -20, 24, -24, 22, 0),
                    view("notice_thanks", "undercroft_again", OVER, "plains_town", -23, 23, -23, 26, 0)),
            "hunting", List.of(
                    view("camp", "undercroft", 0, "forest_hunting", 8, 42, 12, 35, 1),
                    view("camp_near", "undercroft", 0, "forest_hunting", 11, 39, 14, 36, 0),
                    view("left", "spreading_stones", 0, "forest_hunting", 8, 42, 12, 35, 1),
                    view("spread_gate", "spreading_stones", 0, "forest_hunting", 10, 39, 18, 39, 0),
                    view("spread_east", "spreading_stones", 0, "forest_hunting", 14, 28, 20, 20, 2),
                    view("spread_west", "spreading_stones", 0, "forest_hunting", -11, 32, -18, 27, 2),
                    view("dead_gate", "undercroft_again", OVER, "forest_hunting", 10, 39, 18, 39, 0)));

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.sightview")) {
            System.out.println("RPG_SIGHTVIEW_SKIPPED (set -Drpgmod.sightview=true to run)");
            return;
        }
        String part = System.getProperty("rpgmod.sightview.part", "");
        if (part.equals("props")) props(context);
        else world(context, VIEWS.get(part));
    }

    // ---- where it belongs

    private static void world(ClientGameTestContext context, List<View> views) {
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "peaceful"); TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            server.runOnServer(s -> {
                for (String command : List.of("time set 4000", "weather clear", "execute as @a run rpgmod class choose swordsman", "rpgmod level set @a 9")) RpgWorldView.command(s, command);
                RpgWorldView.player(s).setGameMode(GameType.CREATIVE);
            });
            context.getInput().pressKey(InputConstants.KEY_F1);
            for (View view : views) {
                server.runOnServer(s -> {
                    ServerPlayer player = RpgWorldView.player(s);
                    if (view.stage == OVER) over(player);
                    else QuestSkips.to(player, view.quest, view.stage);
                    stand(player, view);
                    // As if they had not seen what was here before.
                    NpcModule.sights().breakUp(player);
                });
                if (BESIDE.containsKey(view.name)) {
                    // The road around it has to be there before it can look for its ground.
                    for (int i = 0; i < 60 && !server.computeOnServer(s -> NpcModule.sights().grounds().containsKey(RpgIds.id(BESIDE.get(view.name)))); i++) context.waitTicks(10);
                    server.runOnServer(s -> follow(RpgWorldView.player(s), view));
                }
                shot(context, connection, view.name);
                System.out.println("RPG_SIGHTVIEW " + view.name + " " + server.computeOnServer(s -> NpcModule.sights().figures(RpgWorldView.player(s)).stream()
                        .map(one -> one.position().toString()).toList()));
            }
            if (views.getFirst().where.equals("forest_road")) carts(context, server, connection);
            System.out.println("RPG_SIGHTVIEW_GROUNDS " + server.computeOnServer(s -> NpcModule.sights().grounds()));
            System.out.println("RPG_SIGHTVIEW_COMPLETE");
        }
    }

    /** Whoever is to speak next opens their window as soon as one is near. */
    private static void shot(ClientGameTestContext context, TestDedicatedServerConnection connection, String name) {
        context.waitTicks(20);
        connection.waitForClientboundPackets();
        context.setScreen(() -> null);
        RpgWorldView.shot(context, connection, name);
    }

    private static void over(ServerPlayer player) {
        for (int i = 0; i < 60 && QuestModule.quests().current(player).isPresent(); i++) {
            RpgWorldView.command(player.level().getServer(), "rpgmod quest skip " + player.getScoreboardName());
        }
    }

    private static BlockPos column(MinecraftServer server, String where, int x, int z) {
        RpgWorld world = new RpgWorld();
        return world.anchor(server, where).map(anchor -> anchor.column(x, z)).or(() -> world.column(server, where, x, z)).orElseThrow();
    }

    /** Puts the player at the one spot of a picture, looking at the other. */
    private static void stand(ServerPlayer player, View view) {
        MinecraftServer server = player.level().getServer();
        player.getAbilities().flying = view.above > 0;
        player.onUpdateAbilities();
        look(player, ground(server, view.where, view.from).add(0, view.above, 0), ground(server, view.where, view.at));
    }

    private static void look(ServerPlayer player, Vec3 from, Vec3 at) {
        Vec3 way = at.add(0, 0.9, 0).subtract(from.add(0, player.getEyeHeight(), 0));
        player.teleportTo(player.level(), from.x, from.y, from.z, Set.of(), (float) (Math.toDegrees(Math.atan2(way.z, way.x)) - 90),
                (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), true);
    }

    /** Beside a road each has looked for its own ground; the picture is taken from the road before it. */
    private static void follow(ServerPlayer player, View view) {
        MinecraftServer server = player.level().getServer();
        Vec3 middle = NpcModule.sights().middle(BESIDE.get(view.name)).orElseThrow(() -> new AssertionError("no room for " + view.name));
        int along = new RpgWorld().along(server, "forest_road", middle.x, middle.z, 32).orElse(view.at[0]);
        look(player, ground(server, view.where, new int[] {along + view.from[0] - view.at[0], view.from[1]}), middle);
    }

    private static Vec3 ground(MinecraftServer server, String where, int[] spot) {
        ServerLevel level = server.overworld();
        BlockPos column = column(server, where, spot[0], spot[1]);
        level.getChunk(column.getX() >> 4, column.getZ() >> 4);
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
        // In a town there may be a roof above.
        if (STREETS.containsKey(where)) {
            BlockPos open = column(server, where, STREETS.get(where)[0], STREETS.get(where)[1]);
            level.getChunk(open.getX() >> 4, open.getZ() >> 4);
            int street = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, open.getX(), open.getZ());
            for (BlockPos feet : BlockPos.betweenClosed(column.atY(street - 2), column.atY(street + 2))) {
                if (!level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty() && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()) return Vec3.atBottomCenterOf(feet);
            }
        }
        return Vec3.atBottomCenterOf(top);
    }

    /** The carts on the open road, wherever they are just now. */
    private static void carts(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
        server.runOnServer(s -> QuestSkips.to(RpgWorldView.player(s), "stone_buyer", 0));
        for (int at = 500, seen = 0; at < 660 && seen < 2; at += 40) {
            int mark = at;
            server.runOnServer(s -> stand(RpgWorldView.player(s), view("", "", 0, "forest_road", mark, 5, mark + 10, 0, 0)));
            context.waitTicks(40);
            List<Vec3> drivers = server.computeOnServer(s -> NpcModule.sights().figures(RpgWorldView.player(s)).stream().filter(Entity::isPassenger).map(Entity::position)
                    .filter(there -> there.distanceTo(RpgWorldView.player(s).position()) < 40).toList());
            System.out.println("RPG_SIGHTVIEW carts near " + mark + ": " + drivers);
            for (Vec3 driver : drivers) {
                server.runOnServer(s -> {
                    ServerPlayer player = RpgWorldView.player(s);
                    int along = new RpgWorld().along(s, "forest_road", driver.x, driver.z, 12).orElse(mark);
                    stand(player, view("", "", 0, "forest_road", along + 8, 2, along, 0, 0));
                });
                shot(context, connection, "cart_" + ++seen);
            }
        }
    }

    // ---- what it is put together from

    private static void props(ClientGameTestContext context) {
        System.setProperty("rpgmod.classSelect.autoOpen", "false");
        RpgWorldView.korean(context);
        Properties properties = new Properties();
        properties.setProperty("online-mode", "false");
        properties.setProperty("server-port", System.getProperty("rpgmod.view.port", "25565"));
        properties.setProperty("spawn-monsters", "false");
        List<String> all;
        try (Stream<Path> files = Files.list(Path.of(RpgWorldView.RESOURCES, "data/rpgmod/props"))) {
            all = files.map(file -> file.getFileName().toString().replace(".json", "")).sorted().toList();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        String only = System.getProperty("rpgmod.sightview.only", "");
        if (!only.isEmpty()) all = List.of(only.split(","));
        try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties);
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            server.runOnServer(s -> {
                for (BlockPos at : BlockPos.betweenClosed(-12, FLOOR, -40, 12, FLOOR, 12)) s.overworld().setBlockAndUpdate(at, Blocks.GRASS_BLOCK.defaultBlockState());
                RpgWorldView.command(s, "time set 4000");
                RpgWorldView.player(s).setGameMode(GameType.CREATIVE);
                RpgWorldView.player(s).getAbilities().flying = true;
                RpgWorldView.player(s).onUpdateAbilities();
            });
            context.getInput().pressKey(InputConstants.KEY_F1);
            for (int first = 0; first < all.size(); first += 2) {
                List<String> two = all.subList(first, Math.min(all.size(), first + 2));
                server.runOnServer(s -> {
                    ServerPlayer player = RpgWorldView.player(s);
                    player.teleportTo(s.overworld(), 0.5, FLOOR + 2.2, 5.4, Set.of(), 180, 24, true);
                    NpcModule.sights().breakUp(player);
                    for (int i = 0; i < two.size(); i++) {
                        NpcModule.sights().camp(player, "view" + i, JsonParser.parseString("""
                                {"place": "none", "ground": [0, 0], "things": [{"prop": "%s", "at": [0, 0], "yaw": 25}],
                                 "people": {"one": {"at": [2.4, -0.6], "yaw": 0, "skin": "merchant"}}}""".formatted(two.get(i))), new BlockPos(i * 6 - 4, FLOOR + 1, 0));
                    }
                });
                context.waitTicks(25);
                connection.waitForClientboundPackets();
                context.runOnClient(c -> c.gui.toastManager().clear());
                context.takeScreenshot("prop-" + String.join("-", two));
            }
            System.out.println("RPG_SIGHTVIEW_COMPLETE");
        }
    }
}
