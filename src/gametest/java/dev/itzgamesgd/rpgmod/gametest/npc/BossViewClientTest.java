package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.boss.BossAction;
import dev.itzgamesgd.rpgmod.combat.boss.Bosses;
import dev.itzgamesgd.rpgmod.combat.moves.Staggers;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * Decision 0038: what the player sees of each attack of the bandit chief, stopped in the middle of it, or with
 * {@code -Drpgmod.bossview.boss=goblin_leader} of the leader's (decision 0058). Opt-in with {@code -Drpgmod.bossview=true}.
 */
public final class BossViewClientTest implements FabricClientGameTest {
    private static final boolean LEADER = System.getProperty("rpgmod.bossview.boss", "").equals("goblin_leader");

    private ClientGameTestContext context;
    private TestDedicatedServerContext server;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.bossview")) {
            System.out.println("RPG_BOSSVIEW_SKIPPED (set -Drpgmod.bossview=true to run)");
            return;
        }
        System.setProperty("rpgmod.classSelect.autoOpen", "false");
        RpgWorldView.korean(context);
        Properties properties = new Properties();
        properties.setProperty("online-mode", "false");
        properties.setProperty("difficulty", "normal");
        properties.setProperty("server-port", System.getProperty("rpgmod.view.port", "25565"));
        properties.setProperty("spawn-monsters", "false");
        try (TestDedicatedServerContext started = context.worldBuilder().createServer(properties);
             TestDedicatedServerConnection connection = started.connect()) {
            this.context = context;
            server = started;
            context.waitFor(c -> c.player != null && c.level != null);
            server.runOnServer(s -> {
                for (BlockPos at : BlockPos.betweenClosed(-16, 100, -16, 16, 100, 16)) s.overworld().setBlockAndUpdate(at, Blocks.GRASS_BLOCK.defaultBlockState());
                RpgWorldView.command(s, "time set 4000");
                RpgWorldView.command(s, "execute as @a run rpgmod class choose swordsman");
                ServerPlayer player = RpgWorldView.player(s);
                player.setGameMode(GameType.SURVIVAL);
                player.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
                stand(player, LEADER ? 2.7 : 3.2);
                Boss boss = Bosses.type(LEADER ? Bosses.Kind.GOBLIN_LEADER : Bosses.Kind.BANDIT_CHIEF).spawn(s.overworld(), new BlockPos(0, 101, 0), EntitySpawnReason.COMMAND);
                boss.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            });
            context.waitTicks(20);
            if (LEADER) {
                leader();
                return;
            }
            stop("sweep", 11, "bossview-01-sweep-drawn");
            stop("sweep", 16, "bossview-02-sweep-through");
            stop("double", 21, "bossview-03-double-second");
            server.runOnServer(s -> stand(RpgWorldView.player(s), 4.6));
            stop("smash", 20, "bossview-04-smash-raised");
            stop("smash", 28, "bossview-05-smash-down");
            server.runOnServer(s -> boss().setHealth(boss().getMaxHealth() * 0.45F));
            stop(BossAction.ROAR, -1, "bossview-06-roar");
            // The roar has to be over: nothing fills the gauge during it.
            stop("", -1, null);
            server.runOnServer(s -> {
                for (int i = 0; i < 2; i++) boss().stagger(Staggers.Cause.PARRY, 0, 0);
            });
            stop("smash", 5, "bossview-07-gauge-half");
            server.runOnServer(s -> {
                for (int i = 0; i < 2; i++) boss().stagger(Staggers.Cause.PARRY, 0, 0);
            });
            stop(BossAction.GROGGY, -1, "bossview-08-groggy");
            System.out.println("RPG_BOSSVIEW_COMPLETE");
        }
    }

    private void leader() {
        stop("sweep", 13, "bossview-01-leader-sweep-drawn");
        stop("sweep", 18, "bossview-02-leader-sweep-through");
        server.runOnServer(s -> stand(RpgWorldView.player(s), 4.2));
        stop("smash", 22, "bossview-03-leader-smash-raised");
        stop("smash", 29, "bossview-04-leader-smash-down");
        server.runOnServer(s -> {
            for (int i = 0; i < 3; i++) boss().stagger(Staggers.Cause.PARRY, 0, 0);
        });
        stop(BossAction.GROGGY, -1, "bossview-05-leader-groggy");
        server.runOnServer(s -> {
            stand(RpgWorldView.player(s), 2.4);
            boss().hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(RpgWorldView.player(s)), 10000);
        });
        context.waitTicks(4);
        context.takeScreenshot("bossview-06-leader-stone-breaks");
        System.out.println("RPG_BOSSVIEW_COMPLETE");
    }

    private static void stand(ServerPlayer player, double distance) {
        player.teleportTo(player.level(), 0.5, 101, 0.5 + distance, Set.of(), 180, 0, true);
    }

    private Boss boss;

    private Boss boss() {
        if (boss == null) boss = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Boss.class, RpgWorldView.player(s).getBoundingBox().inflate(20)).getFirst());
        return boss;
    }

    /** Waits for that moment of that attack and holds the world there for a picture. */
    private void stop(String animation, int ticks, String name) {
        Boss boss = boss();
        for (int i = 0; ; i++) {
            if (i > 1200) throw new AssertionError("never saw " + animation + " at " + ticks);
            boolean there = server.computeOnServer(s -> {
                RpgWorldView.player(s).setHealth(20);
                return boss.action().animation().equals(animation) && (ticks < 0 || boss.attackTicks() == ticks);
            });
            context.waitTick();
            if (there) break;
        }
        if (name == null) return;
        if (ticks < 0) context.waitTicks(15);
        context.runOnClient(c -> c.gui.toastManager().clear());
        server.runOnServer(s -> RpgWorldView.command(s, "tick freeze"));
        context.waitTicks(3);
        context.takeScreenshot(name);
        server.runOnServer(s -> RpgWorldView.command(s, "tick unfreeze"));
        context.waitTick();
    }
}
