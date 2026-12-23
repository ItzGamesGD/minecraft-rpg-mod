package dev.itzgamesgd.rpgmod.gametest.playloop;

import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.AABB;

/** The goblins (decision 0028): a portrait of each, their animations, and one that really comes running. */
final class GoblinStep implements PlayLoopStep {
    private static final int GROUND = PlayLoop.FLOOR_Y + 1;

    @Override
    public String id() {
        return "goblins";
    }

    @Override
    public String description() {
        return "고블린 세 종류: 서 있는 모습, 휘두르기, 놀라 뛰기, 달려오기";
    }

    @Override
    public void run(PlayLoop loop) {
        loop.command("difficulty easy");
        loop.command("effect give @a minecraft:resistance 600 4 true");
        loop.command("tp @a 0.5 " + GROUND + " 0.5 0 4");
        Goblin.Kind[] kinds = Goblin.Kind.values();
        for (int i = 0; i < kinds.length; i++) {
            loop.command("summon rpgmod:" + kinds[i].id() + " " + (2.5 - 2 * i) + " " + GROUND + " 3.6 {NoAI:1b,Rotation:[180f,0f]}");
        }
        settle(loop);
        loop.shot("front");
        turn(loop, 60);
        loop.shot("side");
        turn(loop, 0);
        loop.shot("back");
        turn(loop, 150);
        event(loop, 70);
        loop.client().waitTicks(6);
        loop.shot("swing");
        loop.client().waitTicks(30);
        event(loop, 71);
        loop.client().waitTicks(8);
        loop.shot("hop");
        loop.command("kill @e[type=!minecraft:player]");

        // One of each comes from the side, so that the run can be seen.
        loop.command("tp @a 0.5 " + GROUND + " 0.5 -35 2");
        loop.server().runOnServer(s -> {
            for (int i = 0; i < kinds.length; i++) {
                Goblins.type(kinds[i]).spawn(PlayLoop.player(s).level(), new BlockPos(9 + i, GROUND, 9 + 2 * i), EntitySpawnReason.COMMAND);
            }
        });
        loop.client().waitTicks(44);
        loop.shot("run");
        loop.command("kill @e[type=!minecraft:player]");
        loop.command("effect clear @a");
        loop.command("difficulty peaceful");
    }

    private static void settle(PlayLoop loop) {
        loop.connection().waitForClientboundPackets();
        loop.client().waitTicks(12);
    }

    private static void turn(PlayLoop loop, float yaw) {
        each(loop, g -> {
            g.setYRot(yaw);
            g.setYBodyRot(yaw);
            g.setYHeadRot(yaw);
        });
        settle(loop);
    }

    private static void event(PlayLoop loop, int event) {
        each(loop, g -> g.level().broadcastEntityEvent(g, (byte) event));
        loop.connection().waitForClientboundPackets();
    }

    private static void each(PlayLoop loop, java.util.function.Consumer<Goblin> action) {
        loop.server().runOnServer(s -> PlayLoop.player(s).level()
                .getEntitiesOfClass(Goblin.class, new AABB(-20, 90, -20, 20, 120, 20)).forEach(action));
    }
}
