package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.ui.NoticeHud;
import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.boss.Bosses;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.function.IntSupplier;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Captures idle, run, attack, and dark-glow screenshots for {@code goblin_leader}, {@code goblin_captain}, and
 * {@code orc_warrior}. Opt-in with {@code -Drpgmod.mobmodelsview=true} and {@code -Drpgmod.mobmodelsview.tag=before|after}.
 */
public final class MobModelsViewClientTest implements FabricClientGameTest {
    private static final String TAG = System.getProperty("rpgmod.mobmodelsview.tag", "after");

    private ClientGameTestContext context;
    private TestDedicatedServerContext server;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.mobmodelsview")) {
            System.out.println("RPG_MOBMODELSVIEW_SKIPPED (set -Drpgmod.mobmodelsview=true to run)");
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
            this.server = started;
            context.waitFor(c -> c.player != null && c.level != null);
            server.runOnServer(s -> {
                for (BlockPos at : BlockPos.betweenClosed(-20, 100, -20, 20, 100, 20)) {
                    s.overworld().setBlockAndUpdate(at, Blocks.GRASS_BLOCK.defaultBlockState());
                }
                RpgWorldView.command(s, "time set 4000");
                RpgWorldView.command(s, "weather clear");
                RpgWorldView.command(s, "gamerule advance_time false");
                RpgWorldView.command(s, "execute as @a run rpgmod class choose swordsman");
                RpgWorldView.command(s, "rpgmod moves unlock @a[limit=1]");
                ServerPlayer player = RpgWorldView.player(s);
                player.setGameMode(GameType.SURVIVAL);
                player.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
                stand(player, 4.5);
            });
            context.waitTicks(30);
            leader();
            captain();
            orcWarrior();
            System.out.println("RPG_MOBMODELSVIEW_COMPLETE " + TAG);
        }
    }

    private void leader() {
        // Idle
        Boss still = spawnBoss();
        server.runOnServer(s -> {
            still.setNoAi(true);
            still.snapTo(0.5, 101, 0.5, 0, 0);
            still.setYBodyRot(0);
            still.setYHeadRot(0);
            stand(RpgWorldView.player(s), 4.6);
        });
        context.waitTicks(5);
        picture(still, "leader-idle");

        // Dark glow
        server.runOnServer(s -> {
            RpgWorldView.command(s, "time set 18000");
            for (BlockPos at : BlockPos.betweenClosed(-8, 106, -8, 8, 106, 8)) {
                s.overworld().setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
            }
            stand(RpgWorldView.player(s), 4.2);
        });
        context.waitTicks(10);
        picture(still, "leader-dark");

        server.runOnServer(s -> {
            for (BlockPos at : BlockPos.betweenClosed(-8, 106, -8, 8, 106, 8)) {
                s.overworld().setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
            }
            RpgWorldView.command(s, "time set 4000");
            still.discard();
        });
        context.waitTicks(5);

        // Run
        Boss runner = spawnBoss();
        server.runOnServer(s -> {
            runner.only("");
            runner.snapTo(0.5, 101, -4.5, 0, 0);
            stand(RpgWorldView.player(s), 6.5);
            runner.setTarget(RpgWorldView.player(s));
        });
        context.waitTicks(18);
        picture(runner, "leader-run");
        clearMobs();

        // Attacks: sweep (16), smash (26), charge (45)
        Boss fighter = spawnBoss();
        server.runOnServer(s -> fighter.only(""));
        bossAttack(fighter, "sweep", 3.0, 16);
        bossAttack(fighter, "smash", 4.2, 26);
        bossAttack(fighter, "charge", 5.0, 45);
        clearMobs();
    }

    private void bossAttack(Boss boss, String attack, double distance, int tick) {
        server.runOnServer(s -> {
            boss.snapTo(0.5, 101, 0.5, 0, 0);
            stand(RpgWorldView.player(s), distance);
            boss.only(attack);
        });
        until("leader " + attack + " at " + tick, () -> {
            if (boss.attackName().equals(attack)) return boss.attackTicks() - tick;
            boss.snapTo(0.5, 101, 0.5, 0, 0);
            return -1;
        });
        picture(boss, "leader-" + attack);
        server.runOnServer(s -> boss.only(""));
        until("leader end of " + attack, () -> boss.attackTicks() < 0 && !boss.staggered() ? 0 : -1);
    }

    private void captain() {
        mobIdleAndRun(Goblin.Kind.CAPTAIN, "captain", 4.4);
        mobPlainAttack(Goblin.Kind.CAPTAIN, "captain", 2.8, 15);

        // Rally habit
        Goblin captain = spawnMob(Goblin.Kind.CAPTAIN, 0);
        server.runOnServer(s -> {
            for (int x : new int[] {-2, 2}) {
                Goblins.type(Goblin.Kind.MOSSEAR).spawn(s.overworld(), new BlockPos(x, 101, 1), EntitySpawnReason.COMMAND).setNoAi(true);
            }
            stand(RpgWorldView.player(s), 5.0);
        });
        until("captain rally at 24", () -> {
            captain.setTarget(RpgWorldView.player(captain.level().getServer()));
            if (captain.doing().isPresent()) return captain.doing().get().into() - 24;
            if (!captain.staggered() && !captain.windingUp()) captain.snapTo(0.5, 101, 0.5, 0, 0);
            return -1;
        });
        picture(captain, "captain-rally");
        clearMobs();
    }

    private void orcWarrior() {
        mobIdleAndRun(Goblin.Kind.ORC_WARRIOR, "orc", 4.4);
        mobPlainAttack(Goblin.Kind.ORC_WARRIOR, "orc", 2.8, 15);

        // Hew habit (strike at 26)
        Goblin orc = spawnMob(Goblin.Kind.ORC_WARRIOR, 0);
        server.runOnServer(s -> stand(RpgWorldView.player(s), 4.5));
        until("orc hew at 26", () -> {
            orc.setTarget(RpgWorldView.player(orc.level().getServer()));
            if (orc.doing().isPresent()) return orc.doing().get().into() - 26;
            if (!orc.staggered() && !orc.windingUp()) orc.snapTo(0.5, 101, 0.5, 0, 0);
            return -1;
        });
        picture(orc, "orc-hew");
        clearMobs();
    }

    private void mobIdleAndRun(Goblin.Kind kind, String prefix, double idleDist) {
        Goblin still = spawnMob(kind, 0);
        server.runOnServer(s -> {
            still.setNoAi(true);
            still.snapTo(0.5, 101, 0.5, 0, 0);
            still.setYBodyRot(0);
            still.setYHeadRot(0);
            stand(RpgWorldView.player(s), idleDist);
        });
        context.waitTicks(5);
        picture(still, prefix + "-idle");
        clearMobs();

        Goblin runner = spawnMob(kind, -4);
        server.runOnServer(s -> {
            runner.keepPlain();
            stand(RpgWorldView.player(s), 6.5);
            runner.setTarget(RpgWorldView.player(s));
        });
        context.waitTicks(18);
        picture(runner, prefix + "-run");
        clearMobs();
    }

    private void mobPlainAttack(Goblin.Kind kind, String prefix, double distance, int strikeTick) {
        Goblin mob = spawnMob(kind, 0);
        server.runOnServer(s -> {
            mob.keepPlain();
            stand(RpgWorldView.player(s), distance);
        });
        until(prefix + " plain blow at " + strikeTick, () -> {
            mob.setTarget(RpgWorldView.player(mob.level().getServer()));
            if (mob.striking() < 0) mob.setPos(0.5, 101, 0.5);
            return mob.striking() < 0 ? -1 : mob.striking() - strikeTick;
        });
        picture(mob, prefix + "-attack");
        clearMobs();
    }

    private Boss spawnBoss() {
        return server.computeOnServer(s -> Bosses.type(Bosses.Kind.GOBLIN_LEADER)
                .spawn(s.overworld(), new BlockPos(0, 101, 0), EntitySpawnReason.COMMAND));
    }

    private Goblin spawnMob(Goblin.Kind kind, int z) {
        return server.computeOnServer(s -> {
            Goblin mob = Goblins.type(kind).spawn(s.overworld(), new BlockPos(0, 101, z), EntitySpawnReason.COMMAND);
            mob.setPersistenceRequired();
            return mob;
        });
    }

    private void clearMobs() {
        server.runOnServer(s -> RpgWorldView.command(s, "kill @e[type=!minecraft:player]"));
        context.waitTicks(20);
    }

    private static void stand(ServerPlayer player, double distance) {
        player.teleportTo(player.level(), 0.5, 101, 0.5 + distance, Set.of(), 180, 0, true);
    }

    private void until(String what, IntSupplier left) {
        for (int i = 0; ; i++) {
            if (i > 1200) throw new AssertionError("never saw " + what);
            int still = server.computeOnServer(s -> {
                RpgWorldView.player(s).setHealth(RpgWorldView.player(s).getMaxHealth());
                return left.getAsInt();
            });
            if (still == 0) return;
            context.waitTick();
        }
    }

    private void picture(LivingEntity who, String name) {
        server.runOnServer(s -> {
            RpgWorldView.command(s, "tick freeze");
            look(s, who);
        });
        context.runOnClient(c -> {
            c.gui.toastManager().clear();
            NoticeHud.INSTANCE.show(Optional.empty());
        });
        context.waitTicks(3);
        context.takeScreenshot("mobmodels-" + TAG + "-" + name);
        server.runOnServer(s -> RpgWorldView.command(s, "tick unfreeze"));
        context.waitTick();
    }

    private static void look(MinecraftServer s, LivingEntity who) {
        ServerPlayer player = RpgWorldView.player(s);
        Vec3 way = who.position().add(0, who.getBbHeight() * 0.55, 0).subtract(player.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
        player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), yaw, Math.clamp(pitch, -20, 25), true);
    }
}
