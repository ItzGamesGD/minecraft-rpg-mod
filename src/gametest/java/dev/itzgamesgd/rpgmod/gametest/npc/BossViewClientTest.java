package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.ui.NoticeHud;
import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.boss.Bosses;
import dev.itzgamesgd.rpgmod.combat.fight.Action;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.moves.Staggers;
import java.util.List;
import java.util.Map;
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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Decisions 0038 and 0082: what the player sees of each attack, stopped in the middle of it. Opt-in with
 * {@code -Drpgmod.bossview=true}; {@code -Drpgmod.bossview.part=} is one of the bosses, {@code small} or {@code ruin} for
 * what the other fighters do besides their usual blow, {@code received} for the goblin captain and the orc warrior from all
 * sides, at a run and in each attack, or {@code own} for the player's own blows. With
 * {@code -Drpgmod.bossview.only=} a boss shows that attack alone.
 */
public final class BossViewClientTest implements FabricClientGameTest {
    private static final String PART = System.getProperty("rpgmod.bossview.part", "bandit_chief");
    private static final String ONLY = System.getProperty("rpgmod.bossview.only", "");

    /** @param ticks into the attack, for a picture each; a cut has run all the way two or three after its blow */
    private record Shots(String attack, double distance, int... ticks) {
    }

    private static final Map<String, List<Shots>> BOSSES = Map.of(
            "fallen_elf", List.of(new Shots("volley", 9, 13, 22, 25, 38), new Shots("circles", 8, 18, 27, 40, 46), new Shots("fade", 3.4, 14, 27, 34, 40), new Shots("lash", 9, 16, 26, 29, 43, 53), new Shots("rain", 9, 22, 34, 60)),
            "goblin_leader", List.of(new Shots("sweep", 2.7, 11, 18, 20), new Shots("smash", 4.2, 14, 22, 27), new Shots("charge", 4.5, 8, 20, 36, 45, 50, 56, 70)),
            "bandit_chief", List.of(new Shots("sweep", 3.2, 10, 16, 18), new Shots("double", 3.2, 27), new Shots("chop", 4.4, 14, 22, 26, 44), new Shots("throw", 5, 8, 24, 32, 36, 39, 50),
                    new Shots("whirl", 4.5, 12, 26, 39, 51, 84)),
            "stone_mercenary", List.of(new Shots("sweep", 3.2, 14, 16), new Shots("flurry", 3.2, 13, 24, 35, 50, 55), new Shots("feint", 4, 10, 13, 30, 39), new Shots("behind", 4, 10, 13, 24, 29),
                    new Shots("stones", 7, 14, 25), new Shots("following", 4, 16, 27, 38, 43, 59)));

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
                for (BlockPos at : BlockPos.betweenClosed(-20, 100, -20, 20, 100, 20)) s.overworld().setBlockAndUpdate(at, Blocks.GRASS_BLOCK.defaultBlockState());
                RpgWorldView.command(s, "time set 4000");
                RpgWorldView.command(s, "gamerule advance_time false");
                RpgWorldView.command(s, "execute as @a run rpgmod class choose swordsman");
                RpgWorldView.command(s, "rpgmod moves unlock @a[limit=1]");
                ServerPlayer player = RpgWorldView.player(s);
                player.setGameMode(GameType.SURVIVAL);
                player.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
                stand(player, 4);
            });
            context.waitTicks(40);
            if (PART.equals("small")) small();
            else if (PART.equals("ruin")) ruin();
            else if (PART.equals("received")) received();
            else if (PART.equals("own")) own();
            else boss();
            System.out.println("RPG_BOSSVIEW_COMPLETE " + PART);
        }
    }

    // ---- bosses

    private void boss() {
        Bosses.Kind kind = Bosses.Kind.valueOf(PART.toUpperCase(java.util.Locale.ROOT));
        Boss boss = server.computeOnServer(s -> Bosses.type(kind).spawn(s.overworld(), new BlockPos(0, 101, 0), EntitySpawnReason.COMMAND));
        server.runOnServer(s -> boss.only(""));
        if (kind == Bosses.Kind.GOBLIN_LEADER && ONLY.isEmpty()) {
            turned(boss, "goblin_leader");
            server.runOnServer(s -> RpgWorldView.command(s, "time set 18000"));
            turned(boss, "goblin_leader-dark");
            server.runOnServer(s -> RpgWorldView.command(s, "time set 4000"));
            running(boss, "goblin_leader");
        }
        for (Shots shots : BOSSES.get(PART)) {
            if (!ONLY.isEmpty() && !ONLY.equals(shots.attack)) continue;
            server.runOnServer(s -> {
                boss.snapTo(0.5, 101, 0.5, 0, 0);
                stand(RpgWorldView.player(s), shots.distance);
                boss.only(shots.attack);
            });
            if (kind == Bosses.Kind.FALLEN_ELF) server.runOnServer(s -> boss.breakStones(boss.phaseOf(shots.attack) - boss.phase()));
            for (int tick : shots.ticks) {
                until(boss, shots.attack + " at " + tick, () -> {
                    if (boss.attackName().equals(shots.attack)) return boss.attackTicks() - tick;
                    // It does not come nearer before it begins.
                    boss.snapTo(0.5, 101, 0.5, 0, 0);
                    return -1;
                });
                picture(boss, shots.attack + "-" + tick);
            }
            server.runOnServer(s -> boss.only(""));
            until(boss, "the end of " + shots.attack, () -> boss.attackTicks() < 0 && !boss.staggered() ? 0 : -1);
        }
        if (!ONLY.isEmpty()) return;
        if (kind == Bosses.Kind.FALLEN_ELF) {
            freed(boss);
            return;
        }
        if (kind != Bosses.Kind.GOBLIN_LEADER) {
            server.runOnServer(s -> {
                boss.snapTo(0.5, 101, 0.5, 0, 0);
                stand(RpgWorldView.player(s), 4.6);
                boss.setHealth(boss.getMaxHealth() * 0.45F);
            });
            until(boss, "the roar", () -> boss.action().animation().equals(Action.ROAR) ? 0 : -1);
            context.waitTicks(15);
            picture(boss, "roar");
            until(boss, "the end of the roar", () -> boss.action().none() ? 0 : -1);
        }
        server.runOnServer(s -> {
            for (int i = 0; i < 4 && !boss.staggered(); i++) boss.stagger(Staggers.Cause.PARRY, 0, 0);
        });
        context.waitTicks(15);
        picture(boss, "groggy");
        if (kind != Bosses.Kind.GOBLIN_LEADER) return;
        server.runOnServer(s -> {
            stand(RpgWorldView.player(s), 2.4);
            boss.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(RpgWorldView.player(s)), 10000);
        });
        context.waitTicks(4);
        picture(boss, "stone-breaks");
    }

    /** Down with its last stone bare, that stone broken, and what it is then. */
    private void freed(Boss boss) {
        server.runOnServer(s -> {
            boss.snapTo(0.5, 101, 0.5, 0, 0);
            stand(RpgWorldView.player(s), 3);
            for (int i = 0; i < 8 && !boss.staggered(); i++) boss.stagger(Staggers.Cause.PARRY, 0, 0);
        });
        context.waitTicks(15);
        picture(boss, "groggy");
        server.runOnServer(s -> boss.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(RpgWorldView.player(s)), 10000));
        for (int ticks : new int[] {5, 20, 60, 60}) {
            context.waitTicks(ticks);
            picture(boss, "freed-" + boss.tickCount);
        }
    }

    // ---- the others

    /** Those whose models came as files (decision 0113). */
    private void received() {
        for (Goblin.Kind kind : new Goblin.Kind[] {Goblin.Kind.CAPTAIN, Goblin.Kind.ORC_WARRIOR}) {
            Goblin plain = spawn(kind, 0);
            server.runOnServer(s -> plain.keepPlain());
            turned(plain, kind.id());
            running(plain, kind.id());
            server.runOnServer(s -> stand(RpgWorldView.player(s), 2.6));
            for (int tick : new int[] {7, 12, 15, 17, 22}) {
                until(plain, "its blow at " + tick, () -> {
                    plain.setTarget(RpgWorldView.player(plain.level().getServer()));
                    if (plain.striking() < 0) plain.snapTo(0.5, 101, 0.5, 0, 0);
                    return plain.striking() < 0 ? -1 : plain.striking() - tick;
                });
                picture(plain, kind.id() + "-blow-" + tick);
            }
            server.runOnServer(s -> RpgWorldView.command(s, "kill @e[type=!minecraft:player]"));
            context.waitTicks(30);
        }
        habit(Goblin.Kind.CAPTAIN, 6, 10, 30, 45);
        habit(Goblin.Kind.ORC_WARRIOR, 4, 12, 22, 26, 30, 45);
    }

    /** It stands still and shows its front, a side and its back. */
    private void turned(Mob who, String name) {
        for (int yaw : new int[] {0, 60, 180}) {
            server.runOnServer(s -> {
                who.setNoAi(true);
                who.snapTo(0.5, 101, 0.5, yaw, 0);
                who.setYBodyRot(yaw);
                who.setYHeadRot(yaw);
                stand(RpgWorldView.player(s), 4.5);
            });
            context.waitTicks(12);
            picture(who, name + "-turned-" + yaw);
        }
        server.runOnServer(s -> who.setNoAi(false));
    }

    /** On its way to the player, seen from beside it. */
    private void running(Mob who, String name) {
        for (int blocks : new int[] {3, 4, 5}) {
            server.runOnServer(s -> {
                who.snapTo(0.5, 101, -8.5, 0, 0);
                stand(RpgWorldView.player(s), 6);
            });
            until(who, "it runs", () -> {
                who.setTarget(RpgWorldView.player(who.level().getServer()));
                return who.getZ() > blocks - 8.5 ? 0 : -1;
            });
            server.runOnServer(s -> {
                ServerPlayer player = RpgWorldView.player(s);
                player.teleportTo(player.level(), 4, 101, who.getZ() + 2.5, Set.of(), 120, 0, true);
            });
            picture(who, name + "-run-" + blocks);
        }
    }

    /** Those of the old ruin (decision 0094): from all sides, their usual blow, what only they do, and what a blow from behind does. */
    private void ruin() {
        for (Goblin.Kind kind : new Goblin.Kind[] {Goblin.Kind.RUIN_KEEPER, Goblin.Kind.RUIN_GOBLIN}) {
            for (int yaw : new int[] {0, 60, 180}) {
                Goblin still = spawn(kind, 0);
                server.runOnServer(s -> {
                    still.setNoAi(true);
                    still.setYRot(yaw);
                    still.setYBodyRot(yaw);
                    still.setYHeadRot(yaw);
                    stand(RpgWorldView.player(s), 4.5);
                });
                context.waitTicks(4);
                picture(still, kind.id() + "-turned-" + yaw);
                server.runOnServer(s -> still.discard());
            }
            Goblin plain = spawn(kind, 0);
            server.runOnServer(s -> {
                plain.keepPlain();
                stand(RpgWorldView.player(s), kind == Goblin.Kind.RUIN_KEEPER ? 3.3 : 2.4);
            });
            for (int tick : kind == Goblin.Kind.RUIN_KEEPER ? new int[] {4, 11, 17, 19, 26} : new int[] {4, 10, 13}) {
                until(plain, "its blow at " + tick, () -> {
                    plain.setTarget(RpgWorldView.player(plain.level().getServer()));
                    // Not come nearer than one can look at it.
                    if (plain.striking() < 0) plain.setPos(0.5, 101, 0.5);
                    return plain.striking() < 0 ? -1 : plain.striking() - tick;
                });
                picture(plain, kind.id() + "-blow-" + tick);
            }
            server.runOnServer(s -> RpgWorldView.command(s, "kill @e[type=!minecraft:player]"));
            context.waitTicks(30);
        }
        habit(Goblin.Kind.RUIN_KEEPER, 3, 10, 18, 24, 27, 45);
        habit(Goblin.Kind.RUIN_GOBLIN, 7, 12, 22);
        rolling();
    }

    private void small() {
        habit(Goblin.Kind.MOSSEAR, 4.5, 5, 12, 16, 20, 25, 30);
        habit(Goblin.Kind.OLIVEEAR, 2, 9, 12, 18, 23);
        habit(Goblin.Kind.COINPOUCH, 2, 6, 15, 21);
        habit(Goblin.Kind.CAPTAIN, 6, 10, 30, 45);
        habit(Goblin.Kind.STONECLAD, 6, 12, 22, 30, 35, 42);
        habit(Goblin.Kind.BANDIT, 6, 8, 16, 20, 23);
        habit(Goblin.Kind.BANDIT_DEPUTY, 2.8, 14, 22, 25, 36);
        burst();
    }

    /** From beside its way, which only then shows whether it keeps to the ground. */
    private void rolling() {
        Goblin goblin = spawn(Goblin.Kind.RUIN_GOBLIN, 0);
        server.runOnServer(s -> stand(RpgWorldView.player(s), 7));
        for (int tick : new int[] {20, 27, 29, 31, 33, 35, 38, 42, 46, 52}) {
            until(goblin, "it rolls at " + tick, () -> {
                goblin.setTarget(RpgWorldView.player(goblin.level().getServer()));
                if (goblin.doing().isEmpty() && !goblin.staggered()) goblin.snapTo(0.5, 101, 0.5, 0, 0);
                return goblin.doing().isEmpty() ? -1 : goblin.doing().get().into() - tick;
            });
            server.runOnServer(s -> {
                ServerPlayer player = RpgWorldView.player(s);
                player.teleportTo(player.level(), 6, 101, goblin.getZ(), Set.of(), 90, 0, true);
            });
            picture(goblin, "ruin_goblin-beside-" + tick);
        }
        server.runOnServer(s -> RpgWorldView.command(s, "kill @e[type=!minecraft:player]"));
        context.waitTicks(30);
    }

    /** Whoever it is stays where it is until it does what only its kind does. */
    private void habit(Goblin.Kind kind, double distance, int... ticks) {
        Goblin goblin = spawn(kind, 0);
        if (kind == Goblin.Kind.CAPTAIN) server.runOnServer(s -> {
            for (int x : new int[] {-2, 2}) Goblins.type(Goblin.Kind.MOSSEAR).spawn(s.overworld(), new BlockPos(x, 101, 1), EntitySpawnReason.COMMAND).setNoAi(true);
        });
        if (kind == Goblin.Kind.STONECLAD) server.runOnServer(s -> {
            RpgWorldView.command(s, "execute as @p run rpgmod smith set 0 2");
            goblin.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(RpgWorldView.player(s)), goblin.getMaxHealth() * 0.7F);
        });
        server.runOnServer(s -> stand(RpgWorldView.player(s), distance));
        for (int tick : ticks) {
            until(goblin, kind.id() + " at " + tick, () -> {
                goblin.setTarget(RpgWorldView.player(goblin.level().getServer()));
                if (goblin.doing().isPresent()) return goblin.doing().get().into() - tick;
                if (!goblin.staggered() && !goblin.windingUp()) goblin.snapTo(0.5, 101, 0.5, 0, 0);
                return -1;
            });
            picture(goblin, kind.id() + "-" + tick);
        }
        server.runOnServer(s -> RpgWorldView.command(s, "kill @e[type=!minecraft:player]"));
        context.waitTicks(30);
    }

    private Goblin spawn(Goblin.Kind kind, int z) {
        return server.computeOnServer(s -> {
            Goblin goblin = Goblins.type(kind).spawn(s.overworld(), new BlockPos(0, 101, z), EntitySpawnReason.COMMAND);
            goblin.setPersistenceRequired();
            return goblin;
        });
    }

    private void burst() {
        Goblin goblin = spawn(Goblin.Kind.STONETOUCHED, 0);
        server.runOnServer(s -> stand(RpgWorldView.player(s), 3.4));
        context.waitTicks(10);
        server.runOnServer(s -> goblin.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(RpgWorldView.player(s)), 1000));
        for (int tick : new int[] {10, 18}) {
            until(goblin, "the burst at " + tick, () -> goblin.deathTime - tick);
            picture(goblin, "stonetouched-" + tick);
        }
        context.waitTicks(30);
    }

    // ---- the player

    /** Three blows, the last of which is a wider one, each a tick later than the one before, and a parry. */
    private void own() {
        Goblin goblin = spawn(Goblin.Kind.COINPOUCH, 0);
        server.runOnServer(s -> {
            goblin.setNoAi(true);
            goblin.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400);
            goblin.setHealth(400);
            stand(RpgWorldView.player(s), 2.4);
        });
        for (int i = 0; i < 9; i++) {
            context.waitTicks(15);
            context.getInput().pressKey(options -> options.keyAttack);
            context.waitTicks(i / 3 + 1);
            picture(goblin, "own-swing-" + (i % 3 + 1) + "-after-" + (i / 3 + 1));
        }
        // What is left of the fallen must not hide who comes next.
        server.runOnServer(s -> goblin.setHealth(1));
        context.waitTicks(15);
        context.getInput().pressKey(options -> options.keyAttack);
        until(goblin, "its fall", () -> goblin.isRemoved() ? 0 : -1);
        context.waitTicks(2);
        picture(goblin, "own-fallen");
        context.waitTicks(4);
        picture(goblin, "own-fallen-after");
        server.runOnServer(s -> RpgWorldView.command(s, "kill @e[type=!minecraft:player]"));
        context.waitTicks(30);
        Goblin other = spawn(Goblin.Kind.OLIVEEAR, 1);
        server.runOnServer(s -> {
            other.keepPlain();
            other.setTarget(RpgWorldView.player(s));
        });
        // A busy computer may miss the moment, so it tries again with the next swing.
        boolean parried = false;
        for (int tries = 0; tries < 10 && !parried; tries++) {
            until(other, "a swing", () -> other.windingUp() ? 0 : -1);
            context.waitTicks(5);
            context.getInput().pressKey(InputConstants.KEY_R);
            for (int i = 0; i < 12 && !parried; i++) {
                context.waitTick();
                parried = server.computeOnServer(s -> other.staggered());
            }
            if (!parried) until(other, "the end of the swing", () -> other.windingUp() ? -1 : 0);
        }
        if (!parried) throw new AssertionError("never saw the parry");
        picture(other, "own-parry");
        context.waitTicks(3);
        picture(other, "own-parry-after");
    }

    // ----

    private static void stand(ServerPlayer player, double distance) {
        player.teleportTo(player.level(), 0.5, 101, 0.5 + distance, Set.of(), 180, 0, true);
    }

    /** Waits until that is 0 on the server. The player is whole all the while. */
    private void until(LivingEntity who, String what, IntSupplier left) {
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

    /** Holds the world there and looks at them. */
    private void picture(LivingEntity who, String name) {
        server.runOnServer(s -> {
            RpgWorldView.command(s, "tick freeze");
            look(s, who);
        });
        // News would cover some of it.
        context.runOnClient(c -> {
            c.gui.toastManager().clear();
            NoticeHud.INSTANCE.show(Optional.empty());
        });
        context.waitTicks(3);
        context.takeScreenshot("bossview-" + name);
        server.runOnServer(s -> RpgWorldView.command(s, "tick unfreeze"));
        context.waitTick();
    }

    private static void look(MinecraftServer s, LivingEntity who) {
        ServerPlayer player = RpgWorldView.player(s);
        Vec3 way = who.position().add(0, who.getBbHeight() * 0.6, 0).subtract(player.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
        player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), yaw, Math.clamp(pitch, -20, 25), true);
    }
}
