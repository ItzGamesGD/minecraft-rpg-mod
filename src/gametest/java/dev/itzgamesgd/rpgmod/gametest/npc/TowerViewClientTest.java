package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Decision 0088 in a real new 'RPG' world: the road through the dark wood, its beasts, the resting place and the mage
 * tower. Opt-in with {@code -Drpgmod.towerview=true}, one of its parts with {@code -Drpgmod.towerview.part=road|beasts|tower}.
 */
public final class TowerViewClientTest implements FabricClientGameTest {
    private static final String ROAD = "tower_road";
    private static final List<Goblin.Kind> BEASTS = List.of(Goblin.Kind.SHADE_WOLF, Goblin.Kind.STONEBACK_BOAR, Goblin.Kind.ONE_EYED_WOLF);

    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.towerview")) {
            System.out.println("RPG_TOWERVIEW_SKIPPED (set -Drpgmod.towerview=true to run)");
            return;
        }
        this.context = context;
        String part = System.getProperty("rpgmod.towerview.part", "");
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal");
             TestDedicatedServerConnection joined = started.connect()) {
            server = started;
            connection = joined;
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(10));
            server.runOnServer(s -> {
                for (String command : new String[] {"time set 6000", "weather clear", "execute as @a run rpgmod class choose swordsman"}) RpgWorldView.command(s, command);
                // Past the story of the forest, so that nobody comes running into the pictures.
                for (int i = 0; i < 120; i++) RpgWorldView.command(s, "rpgmod quest skip @p");
                RpgWorldView.player(s).setGameMode(GameType.CREATIVE);
            });
            context.waitTicks(60);
            // Nothing but the world in the pictures.
            context.getInput().pressKey(options -> options.keyToggleGui);
            if (part.isEmpty() || part.equals("road")) road();
            if (part.isEmpty() || part.equals("fights")) fights();
            if (part.isEmpty() || part.equals("beasts")) beasts();
            if (part.isEmpty() || part.equals("tower")) tower();
            System.out.println("RPG_TOWERVIEW_COMPLETE");
        }
    }

    private BlockPos column(int at, int side) {
        return server.computeOnServer(s -> new RpgWorld().column(s, ROAD, at, side).orElseThrow());
    }

    /** What one sees going down the road, looking the way it goes. */
    private void road() {
        for (int at : new int[] {10, 300, 340, 468, 608, 733, 860, 928, 1080, 1238, 1364, 1500}) {
            BlockPos here = column(at, 0), on = column(at + 12, 0);
            RpgWorldView.go(server, connection, here, 0, (float) Math.toDegrees(Math.atan2(here.getX() - on.getX(), on.getZ() - here.getZ())), 2);
            RpgWorldView.shot(context, connection, "road-%04d".formatted(at));
        }
    }

    /** Where packs wait the land around the road is level, so that nothing falls down a cliff there (decision 0104). */
    private void fights() {
        for (int at : new int[] {415, 530, 690, 775, 985, 1085, 1190, 1290}) {
            BlockPos here = column(at, 0);
            RpgWorldView.go(server, connection, here, 14, 30, 50);
            context.waitTicks(20);
            int[] found = server.computeOnServer(s -> {
                int road = s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, here.getX(), here.getZ());
                int level = 0, all = 0, deepest = 0;
                for (BlockPos off : BlockPos.betweenClosed(-8, 0, -8, 8, 0, 8)) {
                    if (Math.hypot(off.getX(), off.getZ()) > 8) continue;
                    BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(here.getX() + off.getX(), road + 8, here.getZ() + off.getZ());
                    // The ground, not what grows on it.
                    while (pos.getY() > road - 30 && !s.overworld().getBlockState(pos).is(BlockTags.SUBSTRATE_OVERWORLD) && !s.overworld().getBlockState(pos).is(BlockTags.BASE_STONE_OVERWORLD) && !s.overworld().getBlockState(pos).is(Blocks.DIRT_PATH) && !s.overworld().getBlockState(pos).is(Blocks.GRAVEL)) pos.move(0, -1, 0);
                    int step = pos.getY() + 1 - road;
                    all++;
                    if (Math.abs(step) <= 2) level++;
                    deepest = Math.min(deepest, step);
                }
                return new int[] {100 * level / all, deepest};
            });
            System.out.printf("RPG_TOWERVIEW fight at %d: %d%% level, the deepest %d%n", at, found[0], found[1]);
            RpgWorldView.shot(context, connection, "fight-%04d".formatted(at));
            if (found[0] < 80 || found[1] < -5) throw new AssertionError("at " + at + " only " + found[0] + "% is level and something lies " + found[1]);
        }
    }

    /** Each beast by itself from its side and front, then all of its attacks on someone who stands there. */
    private void beasts() {
        BlockPos here = column(560, 0);
        RpgWorldView.go(server, connection, here, 0, 0, 10);
        for (Goblin.Kind kind : BEASTS) {
            clear();
            for (int i = 0; i < 2; i++) {
                int turn = i;
                server.runOnServer(s -> {
                    Goblin beast = spawn(s, kind, turn * 3 - 1, 4);
                    beast.setNoAi(true);
                    beast.setYRot(turn == 0 ? 180 : 100);
                    beast.setYBodyRot(beast.getYRot());
                    beast.setYHeadRot(beast.getYRot());
                });
            }
            RpgWorldView.shot(context, connection, "beast-" + kind.name().toLowerCase(java.util.Locale.ROOT));
            clear();
            server.runOnServer(s -> {
                RpgWorldView.player(s).setGameMode(GameType.SURVIVAL);
                Goblin beast = spawn(s, kind, 0, 7);
                beast.setTarget(RpgWorldView.player(s));
            });
            context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            // Pictures of what it does whenever it raises itself for a blow.
            int taken = 0;
            float least = 1000;
            for (int tick = 0; tick < 500 && taken < 12; tick++) {
                context.waitTicks(1);
                least = Math.min(least, server.computeOnServer(s -> {
                    float health = RpgWorldView.player(s).getHealth();
                    RpgWorldView.player(s).setHealth(RpgWorldView.player(s).getMaxHealth());
                    return health;
                }));
                boolean winding = server.computeOnServer(s -> all(s).stream().anyMatch(Goblin::windingUp));
                if (!winding) continue;
                for (int i = 0; i < 4; i++) {
                    turn();
                    context.takeScreenshot("fight-%s-%02d".formatted(kind.name().toLowerCase(java.util.Locale.ROOT), taken++));
                    context.waitTicks(6);
                }
            }
            context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
            if (taken == 0) throw new AssertionError(kind + " never attacks");
            System.out.println("RPG_TOWERVIEW " + kind + " pictures " + taken + ", least health " + least);
            server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.CREATIVE));
        }
        clear();
    }

    /** Looks past what is nearest, so that both stand beside each other. */
    private void turn() {
        server.runOnServer(s -> all(s).stream().findFirst().ifPresent(beast -> {
            var player = RpgWorldView.player(s);
            float yaw = (float) Math.toDegrees(Math.atan2(player.getX() - beast.getX(), beast.getZ() - player.getZ())) + 62;
            player.teleportTo(s.overworld(), player.getX(), player.getY(), player.getZ(), java.util.Set.<Relative>of(), yaw, 12, true);
        }));
        context.waitTicks(2);
    }

    private static List<Goblin> all(MinecraftServer s) {
        return s.overworld().getEntitiesOfClass(Goblin.class, RpgWorldView.player(s).getBoundingBox().inflate(40));
    }

    private static Goblin spawn(MinecraftServer s, Goblin.Kind kind, int dx, int dz) {
        BlockPos at = RpgWorldView.player(s).blockPosition().offset(dx, 0, dz);
        // The ground, and not the cap of a mushroom above it.
        while (!s.overworld().getBlockState(at).getCollisionShape(s.overworld(), at).isEmpty()) at = at.above();
        while (s.overworld().getBlockState(at.below()).getCollisionShape(s.overworld(), at.below()).isEmpty()) at = at.below();
        Goblin beast = Goblins.type(kind).spawn(s.overworld(), at, EntitySpawnReason.COMMAND);
        beast.setPersistenceRequired();
        return beast;
    }

    private void clear() {
        server.runOnServer(s -> RpgWorldView.command(s, "kill @e[type=!minecraft:player,type=!minecraft:mannequin]"));
        context.waitTicks(30);
    }

    private void tower() {
        look("forest_rest", "rest-1-road", -5, -17, 1, 20, 6);
        look("forest_rest", "rest-2-stones", -4, 7, 1, -130, 0);
        look("forest_rest", "rest-3-above", -14, -14, 14, -45, 35);
        look("mage_tower", "tower-1-road", 0, -62, 16, 0, -14);
        look("mage_tower", "tower-2-gate", 0, -46, 2, 0, -18);
        look("mage_tower", "tower-3-above", 48, -48, 60, 45, 22);
        look("mage_tower", "tower-4-side", -58, 40, 30, -125, 0);
        look("mage_tower", "tower-5-yard", -19, -14, 3, -60, -10);
        look("mage_tower", "tower-6-greenhouse", 19, 6, 1, -90, 0);
        look("mage_tower", "hall-0", 0, -7, 1, 0, 0);
        for (int floor = 1; floor <= 6; floor++) look("mage_tower", "hall-" + floor, 0, floor % 2 == 0 ? 4 : -4, floor * 9 + 1, floor % 2 == 0 ? 180 : 0, 12);
        server.runOnServer(s -> RpgWorldView.command(s, "time set 18000"));
        look("mage_tower", "night-1-road", 0, -62, 16, 0, -14);
        look("mage_tower", "night-2-above", 48, -48, 60, 45, 22);
        look("forest_rest", "night-3-rest", -14, -14, 10, -45, 25);
    }

    /** From a point of a place's own plan, so many blocks above its ground. */
    private void look(String place, String name, int x, int z, int up, float yaw, float pitch) {
        server.runOnServer(s -> {
            var anchor = new RpgWorld().anchor(s, place).orElseThrow();
            var middle = anchor.column(place.equals("mage_tower") ? 0 : -5, place.equals("mage_tower") ? -20 : 0);
            var level = s.overworld();
            level.getChunk(middle.getX() >> 4, middle.getZ() >> 4);
            int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, middle.getX(), middle.getZ()) - 1;
            var at = anchor.column(x, z);
            var player = RpgWorldView.player(s);
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.teleportTo(level, at.getX() + 0.5, ground + up, at.getZ() + 0.5, java.util.Set.<Relative>of(), anchor.yaw(yaw), pitch, true);
        });
        connection.waitForClientboundPackets();
        RpgWorldView.shot(context, connection, name);
    }
}
