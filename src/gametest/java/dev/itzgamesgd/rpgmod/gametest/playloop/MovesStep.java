package dev.itzgamesgd.rpgmod.gametest.playloop;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.moves.CombatMoves;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Dodge and parry (decision 0034) with the real keys: closed, opened, a slide, and a goblin whose blows are answered. */
final class MovesStep implements PlayLoopStep {
    private static final int GROUND = PlayLoop.FLOOR_Y + 1;

    @Override
    public String id() {
        return "moves";
    }

    @Override
    public String description() {
        return "회피와 패링: 잠긴 상태, 해금, 회피 거리, 예고, 회피 성공과 반격, 패링 성공";
    }

    @Override
    public void run(PlayLoop loop) {
        loop.command("difficulty easy");
        loop.command("rpgmod moves lock @a[limit=1]");
        loop.command("tp @a 0.5 " + GROUND + " 0.5 0 6");
        loop.connection().waitForClientboundPackets();
        loop.client().waitTicks(20);
        double locked = slide(loop);
        loop.shot("locked");
        if (locked > 0.1) throw new AssertionError("a locked dodge moved the player " + locked);
        loop.command("rpgmod moves unlock @a[limit=1]");
        loop.connection().waitForClientboundPackets();
        loop.client().waitTicks(14);
        loop.shot("unlocked");
        double slid = slide(loop);
        System.out.printf("RPG_PLAYLOOP_DODGE slid %.2f blocks%n", slid);
        if (slid < 2.5 || slid > 3.5) throw new AssertionError("a dodge should slide about 3 blocks, not " + slid);
        loop.client().waitTicks(80);

        fight(loop, 4, InputConstants.KEY_LALT, "dodge");
        if (!loop.server().computeOnServer(s -> CombatMoves.current().counterOpen(PlayLoop.player(s)))) throw new AssertionError("the dodge opened no counter");
        fight(loop, 4, InputConstants.KEY_R, "parry");
        if (!loop.server().computeOnServer(s -> goblin(loop, s).staggered())) throw new AssertionError("the parry did not stagger");
        loop.client().waitTicks(10);
        loop.shot("staggered");
        loop.command("kill @e[type=!minecraft:player]");
        loop.command("difficulty peaceful");
    }

    /** Presses the dodge key and says how far the player went. */
    private static double slide(PlayLoop loop) {
        Vec3 from = loop.server().computeOnServer(s -> PlayLoop.player(s).position());
        loop.client().getInput().pressKey(InputConstants.KEY_LALT);
        loop.client().waitTicks(4);
        loop.connection().waitForServerboundPackets();
        loop.connection().waitForClientboundPackets();
        loop.client().waitTicks(12);
        loop.connection().waitForServerboundPackets();
        return loop.server().computeOnServer(s -> PlayLoop.player(s).position()).distanceTo(from);
    }

    /** Lets a goblin swing and answers this many ticks before the blow, with pictures of the warning and of the moment. */
    private static void fight(PlayLoop loop, int early, int key, String name) {
        loop.command("kill @e[type=!minecraft:player]");
        loop.command("tp @a 0.5 " + GROUND + " 0.5 0 12");
        loop.connection().waitForClientboundPackets();
        loop.client().waitTicks(20);
        loop.server().runOnServer(s -> {
            PlayLoop.player(s).setHealth(20);
            Goblin goblin = Goblins.type(Goblin.Kind.COINPOUCH).spawn(PlayLoop.player(s).level(), new BlockPos(0, GROUND, 4), EntitySpawnReason.COMMAND);
            goblin.keepPlain();
            goblin.setTarget(PlayLoop.player(s));
        });
        // How long it winds up depends on whom it swings at (decision 0110), so it is read once it does.
        int strike = Integer.MAX_VALUE;
        int winding = 0;
        for (int i = 0; i < 200 && winding < strike - early - 1; i++) {
            loop.client().waitTick();
            if (loop.server().computeOnServer(s -> goblin(loop, s).windingUp())) {
                winding++;
                strike = loop.server().computeOnServer(s -> goblin(loop, s).strikeTicks());
            }
            if (winding == 4) loop.client().takeScreenshot("playloop-moves-warning-" + name);
        }
        loop.client().getInput().pressKey(key);
        loop.client().waitTicks(early + 3);
        loop.connection().waitForServerboundPackets();
        float health = loop.server().computeOnServer(s -> PlayLoop.player(s).getHealth());
        loop.shot(name);
        if (winding < strike - early - 1 || health < 20) throw new AssertionError(name + " did not work: swing ticks " + winding + ", health " + health);
    }

    private static Goblin goblin(PlayLoop loop, net.minecraft.server.MinecraftServer s) {
        return PlayLoop.player(s).level().getEntitiesOfClass(Goblin.class, new AABB(-20, 90, -20, 20, 120, 20)).getFirst();
    }
}
