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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Decision 0091 in a real new 'RPG' world: the road to the sapphire mine, its three grounds and the orcs who hold it.
 * Opt-in with {@code -Drpgmod.mineview=true}, one of its parts with {@code -Drpgmod.mineview.part=road|orcs|mine}.
 */
public final class MineViewClientTest implements FabricClientGameTest {
    private static final String ROAD = "mine_road";
    private static final List<Goblin.Kind> ORCS = List.of(Goblin.Kind.ORC_WARRIOR, Goblin.Kind.ORC_SHIELD, Goblin.Kind.ORC_JAVELIN, Goblin.Kind.ORC_CENTURION);

    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.mineview")) {
            System.out.println("RPG_MINEVIEW_SKIPPED (set -Drpgmod.mineview=true to run)");
            return;
        }
        this.context = context;
        String part = System.getProperty("rpgmod.mineview.part", "");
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
            if (part.isEmpty() || part.equals("orcs")) orcs();
            if (part.isEmpty() || part.equals("mine")) mine();
            System.out.println("RPG_MINEVIEW_COMPLETE");
        }
    }

    private BlockPos column(int at, int side) {
        return server.computeOnServer(s -> new RpgWorld().column(s, ROAD, at, side).orElseThrow());
    }

    /** What one sees going down the road, looking the way it goes. */
    private void road() {
        for (int at : new int[] {4, 60, 106, 170, 232, 290, 340, 390}) {
            BlockPos here = column(at, 0), on = column(at + 12, 0);
            RpgWorldView.go(server, connection, here, 0, (float) Math.toDegrees(Math.atan2(here.getX() - on.getX(), on.getZ() - here.getZ())), 2);
            RpgWorldView.shot(context, connection, "road-%04d".formatted(at));
        }
    }

    /** Each orc by itself from its side and front, then all of its attacks on someone who stands there. */
    private void orcs() {
        look("line-0", 0, -29, -8, 180, 0);
        clear();
        server.runOnServer(s -> {
            for (Goblin.Kind kind : ORCS) {
                Goblin orc = spawn(s, kind, kind.ordinal() * 2 - Goblin.Kind.ORC_WARRIOR.ordinal() * 2 - 3, -5);
                orc.setNoAi(true);
                orc.setYRot(20);
                orc.setYBodyRot(20);
                orc.setYHeadRot(10);
            }
        });
        RpgWorldView.shot(context, connection, "line-1");
        BlockPos here = column(190, 0);
        RpgWorldView.go(server, connection, here, 0, 0, 10);
        for (Goblin.Kind kind : ORCS) {
            clear();
            for (int i = 0; i < 2; i++) {
                int turn = i;
                server.runOnServer(s -> {
                    Goblin orc = spawn(s, kind, turn * 3 - 1, 4);
                    orc.setNoAi(true);
                    orc.setYRot(turn == 0 ? 180 : 100);
                    orc.setYBodyRot(orc.getYRot());
                    orc.setYHeadRot(orc.getYRot());
                });
            }
            RpgWorldView.shot(context, connection, "orc-" + kind.name().toLowerCase(java.util.Locale.ROOT));
            clear();
            server.runOnServer(s -> {
                RpgWorldView.player(s).setGameMode(GameType.SURVIVAL);
                Goblin orc = spawn(s, kind, 0, 7);
                orc.setTarget(RpgWorldView.player(s));
            });
            context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            // Pictures of what it does whenever it raises itself for a blow.
            int taken = 0;
            float least = 1000;
            for (int tick = 0; tick < 500 && taken < 16; tick++) {
                context.waitTicks(1);
                least = Math.min(least, server.computeOnServer(s -> {
                    float health = RpgWorldView.player(s).getHealth();
                    RpgWorldView.player(s).setHealth(RpgWorldView.player(s).getMaxHealth());
                    return health;
                }));
                boolean winding = server.computeOnServer(s -> all(s).stream().anyMatch(orc -> orc.windingUp() || orc.doing().isPresent()));
                if (!winding) continue;
                for (int i = 0; i < 4; i++) {
                    turn();
                    context.takeScreenshot("fight-%s-%02d".formatted(kind.name().toLowerCase(java.util.Locale.ROOT), taken++));
                    context.waitTicks(6);
                }
            }
            context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
            if (taken == 0) throw new AssertionError(kind + " never attacks");
            System.out.println("RPG_MINEVIEW " + kind + " pictures " + taken + ", least health " + least);
            server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.CREATIVE));
        }
        clear();
    }

    /** Looks past what is nearest, so that both stand beside each other. */
    private void turn() {
        server.runOnServer(s -> all(s).stream().findFirst().ifPresent(orc -> {
            var player = RpgWorldView.player(s);
            float yaw = (float) Math.toDegrees(Math.atan2(player.getX() - orc.getX(), orc.getZ() - player.getZ())) + 62;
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
        Goblin orc = Goblins.type(kind).spawn(s.overworld(), at, EntitySpawnReason.COMMAND);
        orc.setPersistenceRequired();
        return orc;
    }

    private void clear() {
        server.runOnServer(s -> RpgWorldView.command(s, "kill @e[type=!minecraft:player,type=!minecraft:mannequin]"));
        context.waitTicks(30);
    }

    private void mine() {
        look("mine-01-gate", 0, 66, 3, 180, 6);
        look("mine-02-above", 0, 74, 46, 180, 38);
        look("mine-03-field-west", -8, 38, 5, 60, 12);
        look("mine-04-field-east", 10, 34, 5, -50, 12);
        look("mine-05-stakes", 0, 35, 3, 180, 0);
        look("mine-06-camp", 0, 17, 4, 180, 8);
        look("mine-07-camp-west", -8, 9, 7, 85, 16);
        look("mine-08-pen", 22, 16, 5, -115, 14);
        look("mine-09-ramp", 0, -8, 3, 180, 22);
        look("mine-10-pit", 22, -14, 12, 140, 30);
        look("mine-11-floor", 0, -26, -7, 180, 2);
        look("mine-12-tunnel", 0, -44, -7, 180, 2);
        look("mine-13-rim-west", -28, -14, 5, 145, 14);
        look("mine-14-rim-east", 28, -14, 5, -145, 14);
        look("mine-15-back", 0, -70, 34, 0, 32);
        server.runOnServer(s -> RpgWorldView.command(s, "time set 18000"));
        look("mine-16-night", 0, 74, 46, 180, 38);
    }

    /** From a point of a place's own plan, so many blocks above its ground. */
    private void look(String name, int x, int z, int up, float yaw, float pitch) {
        server.runOnServer(s -> {
            var anchor = new RpgWorld().anchor(s, "plains_mine").orElseThrow();
            var middle = anchor.column(1, 3);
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
