package dev.itzgamesgd.rpgmod.gametest.npc;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.quest.Requests;
import dev.itzgamesgd.rpgmod.quest.RequestsView;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Properties;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Decision 0081: what the story does to the world, stage after stage. {@code -Drpgmod.sightview.part} is {@code village},
 * {@code road}, {@code capital} or {@code hunting}, {@code favors} or {@code land} for what decision 0085 added, or
 * {@code props} for everything it is put together from, each beside someone ({@code -Drpgmod.sightview.only=tent,cart} for
 * some of it; of the other parts, {@code only} names the pictures). Opt-in with {@code -Drpgmod.sightview=true}.
 */
public final class SightViewClientTest implements FabricClientGameTest {
    private static final int FLOOR = 100;
    private static final List<String> FAVORS = List.of("hide_and_seek", "hunters_bow", "old_promise", "withered_flowers");
    /** As a stage: after the last one. */
    private static final String OVER = "";

    /** A spot in each town with nothing above its street. */
    private static final Map<String, int[]> STREETS = Map.of("forest_village", new int[] {0, 22}, "plains_town", new int[] {0, 34});

    /**
     * One picture.
     *
     * @param story  the stage it is looked at in
     * @param where  a place, whose plan the two spots are in, or a road, of which they are how far along and how far to the side
     * @param above  how far over the ground the player stands
     * @param sight  what is looked at if it looks for its own ground: only the way from the one spot to the other counts then
     * @param near   where the player is put next if it does not wait for them, and how many ticks later the picture is taken; or nothing
     * @param before what the player does first
     */
    private record View(String name, String story, String where, int[] from, int[] at, int above, String sight, int[] near, Consumer<ServerPlayer> before) {
        private View of(String sight) {
            return new View(name, story, where, from, at, above, sight, near, before);
        }

        private View soon(int x, int z, int ticks) {
            return new View(name, story, where, from, at, above, sight, new int[] {x, z, ticks}, before);
        }

        private View after(Consumer<ServerPlayer> first) {
            return new View(name, story, where, from, at, above, sight, near, before.andThen(first));
        }

        private View favor(String at) {
            return after(player -> SightViewClientTest.favor(player, at));
        }
    }

    private static View view(String name, String story, String where, int fromX, int fromZ, int atX, int atZ, int above) {
        return new View(name, story, where, new int[] {fromX, fromZ}, new int[] {atX, atZ}, above, "", new int[0], player -> {
        });
    }

    private static final Map<String, List<View>> VIEWS = Map.of(
            "village", List.of(
                    view("searchers", "first_road.road", "forest_village", 0, 67, 0, 59, 0),
                    view("trains", "first_road.guard", "forest_village", -7, 3, -13, -1, 0),
                    view("stuck", "undercroft.ask", "forest_village", -1, -12, 1, -20, 0),
                    view("patrol_gate", "undercroft.search", "forest_village", 1, 63, -3, 55, 0),
                    view("patrol_captain", "undercroft.search", "forest_village", 2, 19, 0, 12, 0),
                    view("barricades_gate", "undercroft.smith", "forest_village", 0, 52, 1, 40, 0),
                    view("barricades_south", "undercroft.smith", "forest_village", 0, 34, 0, 22, 0),
                    view("barricades_hurt", "undercroft.smith", "forest_village", 2, 15, 7, 12, 0),
                    view("barricades_builder", "undercroft.smith", "forest_village", -1, 22, -5, 19, 0),
                    view("barricades_north", "undercroft.smith", "forest_village", 0, -38, 0, -28, 0),
                    view("barricades_east", "undercroft.smith", "forest_village", 13, 0, 20, 1, 0),
                    view("holes_west", "village_nights.morning", "forest_village", -4, -6, -8, -11, 1),
                    view("holes_east", "village_nights.morning", "forest_village", 13, -1, 19, -3, 0),
                    view("thanks", "village_nights.thanks", "forest_village", 0, 1, 1, -8, 1),
                    view("thanks_stones", "village_nights.thanks", "forest_village", -3, -7, -7, -11, 0),
                    view("guards", "merchant_road.merchant", "forest_village", 0, -50, 2, -57, 0),
                    view("after_trophy", "merchant_road.merchant", "forest_village", -3, -7, -6, -11, 0),
                    view("after_mounds", "merchant_road.merchant", "forest_village", 13, -1, 19, -3, 0),
                    view("over_square", OVER, "forest_village", 0, 4, 0, -8, 1)),
            "road", List.of(
                    view("robbed", "first_road.kingdom", "forest_road", 556, 0, 566, 4, 0).of("peddler_robbed"),
                    view("robbed_near", "first_road.kingdom", "forest_road", 562, 1, 568, 6, 0).of("peddler_robbed"),
                    view("wreck", "undercroft.ask", "forest_road", 523, 0, 531, 4, 0).of("wrecked_cart"),
                    view("waits", "merchant_road.ask", "forest_road", 485, 1, 492, 0, 0).of("merchant_waits"),
                    view("stranger", "merchant_road.ride", "forest_road", 496, 0, 503, 9, 0).of("stranger_watches")),
            "capital", List.of(
                    view("held_gate", "first_road.guard", "plains_town", 0, 84, 0, 74, 0),
                    view("held_inside", "first_road.guard", "plains_town", 3, 58, 0, 68, 1),
                    view("notice_bandits", "first_road.guard", "plains_town", -23, 23, -23, 26, 0),
                    view("patrol_leaves", "undercroft.ask", "plains_town", -7, 22, -14, 25, 0),
                    view("notice_ruin", "undercroft.ask", "plains_town", -23, 23, -23, 26, 0),
                    view("peddler", "undercroft.ask", "plains_town", 13, 49, 15, 43, 0),
                    view("brought_in", "undercroft.wake", "plains_town", -23, 24, -21, 25, 0),
                    view("notice_nights", "undercroft.smith", "plains_town", -23, 23, -23, 26, 0),
                    view("notice_road", "merchant_road.ask", "plains_town", -23, 23, -23, 26, 0),
                    view("hurt", "merchant_road.upgrade", "plains_town", -17, 23, -19, 26, 0),
                    view("steel", "merchant_road.upgrade", "plains_town", -41, -6, -46, -9, 0),
                    view("cart", "merchant_road.upgrade", "plains_town", 2, 60, 11, 63, 0),
                    view("notice_deputy", "merchant_road.upgrade", "plains_town", -23, 23, -23, 26, 0),
                    view("notice_buyer", "stone_buyer.merchant", "plains_town", -23, 23, -23, 26, 0),
                    view("hunters", "spreading_stones.ask", "plains_town", -12, 23, -16, 25, 0),
                    view("hunters_near", "spreading_stones.ask", "plains_town", -18, 23, -16, 25, 0),
                    view("notice_stones", "spreading_stones.ask", "plains_town", -23, 23, -23, 26, 0),
                    view("celebration", OVER, "plains_town", -9, 23, -15, 25, 0),
                    view("celebration_street", OVER, "plains_town", 0, 70, 0, 50, 1),
                    view("courier", OVER, "plains_town", -20, 24, -24, 22, 0),
                    view("notice_thanks", OVER, "plains_town", -23, 23, -23, 26, 0)),
            "hunting", List.of(
                    view("camp", "undercroft.ask", "forest_hunting", 8, 42, 12, 35, 1),
                    view("camp_near", "undercroft.ask", "forest_hunting", 11, 39, 14, 36, 0),
                    view("left", "spreading_stones.ask", "forest_hunting", 8, 42, 12, 35, 1),
                    view("spread_gate", "spreading_stones.ask", "forest_hunting", 10, 39, 18, 39, 0),
                    view("spread_east", "spreading_stones.ask", "forest_hunting", 14, 28, 20, 20, 2),
                    view("spread_west", "spreading_stones.ask", "forest_hunting", -11, 32, -18, 27, 2),
                    view("dead_gate", OVER, "forest_hunting", 10, 39, 18, 39, 0)),
            "favors", List.of(
                    view("mother", "undercroft.smith", "plains_town", -12, 20, -14, 15, 0),
                    view("child_elf", "undercroft.smith", "plains_town", -19, 39, -21, 37, 0).favor("hide_and_seek.elf"),
                    view("child_dwarf", "undercroft.smith", "plains_town", -44, -14, -47, -17, 0).favor("hide_and_seek.dwarf"),
                    view("child_demon", "undercroft.smith", "plains_town", 28, 4, 30, 8, 0).favor("hide_and_seek.demon"),
                    view("children_back", "undercroft.smith", "plains_town", -13, 20, -14, 15, 0).favor("hide_and_seek.thanks"),
                    view("children_play", "undercroft.smith", "plains_town", -11, 14, -15, 18, 0).favor("hide_and_seek.over"),
                    view("children_player", "undercroft.smith", "plains_town", -11, 14, -15, 18, 0).after(player -> unlock(player, "plays_demon_king")),
                    view("herbalist", "merchant_road.ask", "forest_village", -8, 2, -10, 7, 0),
                    view("withered_first", "merchant_road.ask", "forest_village", 30, 67, 30, 72, 0).of("withered_first").favor("withered_flowers.first"),
                    view("withered_second", "merchant_road.ask", "forest_village", 54, 101, 54, 106, 0).of("withered_second").favor("withered_flowers.second"),
                    view("flower_elf", "merchant_road.ask", "forest_village", 76, 119, 76, 140, 0).of("flower_alive").favor("withered_flowers.third").soon(76, 135, 8),
                    view("flower_alive", "merchant_road.ask", "forest_village", 76, 136, 76, 140, 0).of("flower_alive").favor("withered_flowers.third"),
                    view("flower_pot", "merchant_road.ask", "forest_village", -8, 3, -12, 5, 0).favor("withered_flowers.over").after(player -> unlock(player, "flower_brought")),
                    view("old_man", "stone_buyer.pay", "plains_town", -19, 7, -17, 10, 0),
                    view("old_stele", "stone_buyer.pay", "forest_stones", -10, 2, -13, 0, 0).favor("old_promise.stele"),
                    view("old_chisel", "stone_buyer.pay", "forest_stones", -12, 4, -11, 7, 0).favor("old_promise.chisel"),
                    view("hunter", "breakthrough.highest", "plains_town", -15, 21, -15, 25, 0),
                    view("bow_lost", "breakthrough.highest", "forest_hunting", 30, 13, 30, 10, 0).of("bow_lost").favor("hunters_bow.bow"),
                    view("hunters_well", "breakthrough.highest", "plains_town", -15, 21, -15, 25, 0).favor("hunters_bow.over")),
            "land", List.of(
                    view("grave", "first_road.road", "forest_village", 11, -20, 12, -24, 0),
                    view("pond", "first_road.road", "forest_village", -5, -16, -9, -20, 0),
                    view("stumps_village", "first_road.road", "forest_road", 507, -3, 512, -8, 0).of("stumps_village"),
                    view("wood_cutting", "first_road.road", "forest_road", 548, -3, 552, -9, 0).of("wood_cutting"),
                    view("stumps_road", "first_road.road", "forest_road", 759, 3, 764, 9, 0).of("stumps_road"),
                    view("stumps_kingdom", "first_road.road", "forest_road", 859, -3, 864, -9, 0).of("stumps_kingdom"),
                    view("new_house", "first_road.road", "plains_town", -46, 8, -43, 13, 0),
                    view("elf", "guild_start.request", "forest_road", 685, 0, 709, 12, 0).of("elf_watches").soon(703, 3, 6),
                    view("elf_leaves", "guild_start.request", "forest_road", 685, 0, 709, 12, 0).of("elf_watches").soon(703, 3, 28),
                    view("clearing", "bandit_chief.back", "forest_clearing", 0, 5, -7, 2, 0),
                    view("clearing_near", "bandit_chief.back", "forest_clearing", -3, 6, -8, 3, 0),
                    view("splinters", "merchant_road.go", "forest_hideout", 1, -19, 1, -23, 0),
                    view("notice_hood", "stone_buyer.merchant", "plains_town", -23, 24, -23, 26, 0),
                    view("leaves", "stone_buyer.merchant", "forest_hunting", 2, 38, 2, 46, 0)));

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.sightview")) {
            System.out.println("RPG_SIGHTVIEW_SKIPPED (set -Drpgmod.sightview=true to run)");
            return;
        }
        String part = System.getProperty("rpgmod.sightview.part", "");
        List<String> only = Stream.of(System.getProperty("rpgmod.sightview.only", "").split(",")).filter(name -> !name.isEmpty()).toList();
        if (part.equals("props")) props(context, only);
        else world(context, VIEWS.get(part).stream().filter(view -> only.isEmpty() || only.contains(view.name)).toList());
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
                    if (view.story.equals(OVER)) QuestSkips.over(player);
                    else QuestSkips.to(player, view.story);
                    view.before.accept(player);
                    stand(player, view);
                    // As if they had not seen what was here before.
                    NpcModule.sights().breakUp(player);
                });
                if (!view.sight.isEmpty()) {
                    // What is around it has to be there before it can look for its ground.
                    for (int i = 0; i < 60 && !server.computeOnServer(s -> NpcModule.sights().grounds().containsKey(RpgIds.id(view.sight))); i++) context.waitTicks(10);
                    server.runOnServer(s -> follow(RpgWorldView.player(s), view, view.from));
                }
                if (view.near.length > 0) {
                    context.waitTicks(20);
                    server.runOnServer(s -> follow(RpgWorldView.player(s), view, view.near));
                    connection.waitForChunksRender(false, RpgWorldView.CHUNK_TIMEOUT);
                    context.waitTicks(view.near[2]);
                    context.takeScreenshot(view.name);
                } else shot(context, connection, view.name);
                System.out.println("RPG_SIGHTVIEW " + view.name + " " + server.computeOnServer(s -> NpcModule.sights().figures(RpgWorldView.player(s)).stream()
                        .map(one -> one.position().toString()).toList()));
            }
            if (System.getProperty("rpgmod.sightview.part", "").equals("road")) carts(context, server, connection);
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

    /** Does somebody's favor up to one stage of it, or to the end if that is {@code over}. One stands on the board at a time, so others may have to be done first. */
    private static void favor(ServerPlayer player, String at) {
        Requests requests = QuestModule.quests().requests();
        String favor = at.substring(0, at.indexOf('.'));
        for (int i = 0; i < 40; i++) {
            String now = requests.view(player).offers().stream().filter(RequestsView.Entry::taken).findFirst().map(entry -> ((TranslatableContents) entry.goal().getContents()).getKey()).orElse("");
            if (now.equals("request.rpgmod." + at)) return;
            if (!now.isEmpty()) {
                RpgWorldView.command(player.level().getServer(), "rpgmod request finish " + player.getScoreboardName());
                continue;
            }
            Optional<String> next = requests.offers(player).stream().filter(FAVORS::contains).findFirst();
            // The board has them in this order, so what it does not come to any more is over.
            if (at.endsWith(".over") && next.filter(offered -> offered.compareTo(favor) <= 0).isEmpty()) return;
            requests.take(player, next.orElseThrow(() -> new AssertionError("nobody asks for " + favor)));
        }
        throw new AssertionError("never got to " + at);
    }

    private static void unlock(ServerPlayer player, String unlock) {
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), profile -> profile.withUnlock(unlock));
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

    /** Some look for their own ground. The picture is taken from as far before it, on the road or in the place. */
    private static void follow(ServerPlayer player, View view, int[] spot) {
        MinecraftServer server = player.level().getServer();
        Vec3 middle = NpcModule.sights().middle(view.sight).orElseThrow(() -> new AssertionError("no room for " + view.name));
        OptionalInt along = new RpgWorld().along(server, view.where, middle.x, middle.z, 32);
        if (along.isPresent()) {
            look(player, byRoad(player, view.where, along.getAsInt() + spot[0] - view.at[0], spot[1], middle), middle);
            return;
        }
        BlockPos from = BlockPos.containing(middle).offset(column(server, view.where, spot[0], spot[1])).subtract(column(server, view.where, view.at[0], view.at[1]));
        look(player, clear(player, middle, from), middle);
    }

    /** That far along the road and beside it, on the side it is on, or a few steps before or behind if more of it is to be seen from there. */
    private static Vec3 byRoad(ServerPlayer player, String road, int at, int aside, Vec3 middle) {
        MinecraftServer server = player.level().getServer();
        int side = ground(server, road, new int[] {at, aside}).distanceTo(middle) <= ground(server, road, new int[] {at, -aside}).distanceTo(middle) ? aside : -aside;
        List<Vec3> marks = Stream.concat(Stream.of(middle), NpcModule.sights().figures(player).stream().map(Entity::position).filter(there -> there.distanceTo(middle) < 8)).toList();
        Vec3 best = null;
        long most = -1;
        for (int out : new int[] {side, 0}) for (int step = 0; step < 17; step++) {
            Vec3 there = ground(server, road, new int[] {at + (step % 2 == 0 ? step / 2 : -(step + 1) / 2), out});
            Vec3 eyes = there.add(0, player.getEyeHeight(), 0);
            long seen = marks.stream().flatMap(mark -> {
                // Not only a narrow bit of it between two trees.
                Vec3 to = mark.add(0, mark == middle ? 0.5 : 1.2, 0), across = to.subtract(eyes).cross(new Vec3(0, 1, 0)).normalize().scale(0.5);
                return Stream.of(to.subtract(across), to, to.add(across));
            }).filter(to -> player.level().clip(new ClipContext(eyes, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS).count();
            if (seen <= most) continue;
            most = seen;
            best = there;
        }
        return best;
    }

    /** As far from it as that spot, but on the first side from which no tree is in the way. */
    private static Vec3 clear(ServerPlayer player, Vec3 middle, BlockPos from) {
        ServerLevel level = player.level();
        Vec3 out = Vec3.atBottomCenterOf(from).subtract(middle).multiply(1, 0, 1);
        Vec3 first = null;
        for (int turn = 0; turn < 24; turn++) {
            BlockPos column = BlockPos.containing(middle.add(out.yRot((float) Math.toRadians((turn % 2 == 0 ? turn : -turn - 1) * 7.5))));
            level.getChunk(column.getX() >> 4, column.getZ() >> 4);
            Vec3 there = Vec3.atBottomCenterOf(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column));
            if (first == null) first = there;
            ClipContext line = new ClipContext(there.add(0, player.getEyeHeight(), 0), middle.add(0, 0.9, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
            if (level.clip(line).getType() == HitResult.Type.MISS) return there;
        }
        return first;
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
        server.runOnServer(s -> QuestSkips.to(RpgWorldView.player(s), "stone_buyer.merchant"));
        for (int at = 500, seen = 0; at < 660 && seen < 3; at += 40) {
            int mark = at;
            server.runOnServer(s -> stand(RpgWorldView.player(s), view("", "", "forest_road", mark, 5, mark + 10, 0, 0)));
            context.waitTicks(40);
            List<Vec3> drivers = server.computeOnServer(s -> NpcModule.sights().figures(RpgWorldView.player(s)).stream().filter(Entity::isPassenger).map(Entity::position)
                    .filter(there -> there.distanceTo(RpgWorldView.player(s).position()) < 40).toList());
            System.out.println("RPG_SIGHTVIEW carts near " + mark + ": " + drivers);
            for (Vec3 driver : drivers) {
                server.runOnServer(s -> {
                    ServerPlayer player = RpgWorldView.player(s);
                    int along = new RpgWorld().along(s, "forest_road", driver.x, driver.z, 12).orElse(mark);
                    stand(player, view("", "", "forest_road", along + 8, 2, along, 0, 0));
                });
                shot(context, connection, "cart_" + ++seen);
            }
        }
    }

    // ---- what it is put together from

    private static void props(ClientGameTestContext context, List<String> only) {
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
        if (!only.isEmpty()) all = only;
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
