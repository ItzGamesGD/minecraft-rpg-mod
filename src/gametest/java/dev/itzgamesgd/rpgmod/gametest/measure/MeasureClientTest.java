package dev.itzgamesgd.rpgmod.gametest.measure;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.boss.Bosses;
import dev.itzgamesgd.rpgmod.combat.fight.Action;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.pack.PackKeeper;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.npc.RpgWorldView;
import dev.itzgamesgd.rpgmod.gametest.ui.SkillInputs;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.layout.Trail;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.TreeMap;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Numbers for balancing, from a simple bot that plays with the real keys (decision 0034). It proves nothing and fails
 * only when it cannot play. {@code -Drpgmod.measure=kill}: how long each goblin takes at +0, +3 and +5
 * (or only {@code -Drpgmod.measure.level}), trading blows
 * or parrying. {@code -Drpgmod.measure=road}: from the glade to the capital in {@code -Drpgmod.measure.minutes}
 * (default 20; 0 walks straight there), and what it earned on the way. {@code -Drpgmod.measure=boss}: whether it beats
 * the bandit chief (or {@code -Drpgmod.measure.boss=goblin_leader}), once for each {@code <weapon level>:<skill>[:<men>[:<potions>[:<level>[:<pace>[:<tier>[:<rune>]]]]]]} of {@code -Drpgmod.measure.fights}; so many
 * men at the start, and as many as the file says in the second phase. Skill is how many
 * percent of the attacks it answers in time; with 0 it only trades blows, with -1 it stands still (decision 0038). Pace is how many blows it
 * strikes for every hundred it could: people strike about half as often as the bot (decision 0064).
 * {@code -Drpgmod.measure=play}: what a player of a certain strength gets out of the goblin hunting ground and how the
 * dungeon goes, with skills and parries, for each {@code hunt/<player>/<minutes>}, {@code dungeon/<player>}, {@code ruin/<player>} (up to the boss) and {@code hold/<player>} of
 * {@code -Drpgmod.measure.runs}; a player is {@code <level>:<tier>:<weapon level>:<rune or ->}, tiers counted from 0 (decision 0056).
 * The game cannot be made to run faster than real time here: the client never ticks more than 20 times a second. To run
 * parts of it side by side, give each its own copy of the project and its own {@code -Drpgmod.view.port}. To listen to a
 * fight, set {@code ALSOFT_DRIVERS=wave} and {@code -Drpgmod.measure.listen=true}.
 */
public final class MeasureClientTest implements FabricClientGameTest {
    private static final int ROUNDS = 5;

    /** What the bot knows each tick. The target is the nearest enemy it may fight. */
    private record View(double x, double y, double z, float health, float charge, double targetX, double targetY, double targetZ,
                        double targetDistance, float targetHealth, boolean winding, boolean staggered, long time) {
        boolean hasTarget() {
            return targetDistance < 1000;
        }
    }

    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private boolean forward;
    private final long begun = System.nanoTime();

    @Override
    public void runTest(ClientGameTestContext context) {
        String what = System.getProperty("rpgmod.measure", "");
        if (what.isEmpty()) {
            System.out.println("RPG_MEASURE_SKIPPED (set -Drpgmod.measure=kill, road or boss to run)");
            return;
        }
        this.context = context;
        System.setProperty("rpgmod.classSelect.autoOpen", "false");
        if (what.equals("kill")) kill();
        else if (what.equals("boss")) boss(System.getProperty("rpgmod.measure.fights", "3:80,3:80,3:0,3:-1").split(","));
        else if (what.equals("play")) new HuntMeasure(context).run(System.getProperty("rpgmod.measure.runs", "hunt/4:0:3:-/4,dungeon/4:0:3:-").split(","));
        else road(Integer.getInteger("rpgmod.measure.minutes", 20));
        System.out.println("RPG_MEASURE_COMPLETE");
    }

    // ---- kill times

    private void kill() {
        platform(() -> {
            for (int level : new int[] {0, 3, 5}) {
                if (Integer.getInteger("rpgmod.measure.level", level) != level) continue;
                command("execute as @a run rpgmod smith set " + level);
                for (Goblin.Kind kind : Goblin.Kind.values()) {
                    for (boolean parry : new boolean[] {false, true}) fights(level, kind, parry);
                }
            }
        });
    }

    private void platform(Runnable measure) {
        Properties properties = new Properties();
        properties.setProperty("online-mode", "false");
        properties.setProperty("difficulty", "normal");
        properties.setProperty("server-port", System.getProperty("rpgmod.view.port", "25565"));
        properties.setProperty("spawn-monsters", "false");
        try (TestDedicatedServerContext started = context.worldBuilder().createServer(properties);
             TestDedicatedServerConnection connection = started.connect()) {
            server = started;
            begin();
            server.runOnServer(s -> {
                for (BlockPos at : BlockPos.betweenClosed(-24, 100, -24, 24, 100, 24)) s.overworld().setBlockAndUpdate(at, Blocks.SMOOTH_STONE.defaultBlockState());
                RpgWorldView.command(s, "rpgmod moves unlock @a[limit=1]");
            });
            measure.run();
        }
    }

    private void fights(int level, Goblin.Kind kind, boolean parry) {
        long ticks = 0;
        int blows = 0;
        long began = System.nanoTime();
        long gameBegan = look(1).time;
        float hurt = 0;
        for (int round = 0; round < ROUNDS; round++) {
            server.runOnServer(s -> {
                RpgWorldView.command(s, "kill @e[type=!minecraft:player]");
                ServerPlayer player = RpgWorldView.player(s);
                player.teleportTo(s.overworld(), 0.5, 101, 0.5, java.util.Set.of(), 0, 0, true);
                player.setHealth(20);
                Goblin goblin = Goblins.type(kind).spawn(s.overworld(), new BlockPos(0, 101, 7), EntitySpawnReason.COMMAND);
                goblin.setTarget(player);
            });
            context.waitTicks(3);
            long from = -1;
            float health = 0;
            int strike = Goblins.pattern(kind).strike();
            long windingFrom = -1;
            for (int tick = 0; tick < 1200; tick++) {
                View view = look(12);
                if (!view.hasTarget()) {
                    ticks += view.time - from;
                    blows++;
                    break;
                }
                // It counts from the moment they are in each other's reach.
                if (from < 0 && view.targetDistance < 3) from = view.time;
                if (view.targetHealth < health) blows++;
                health = view.targetHealth;
                if (tick == 1199) throw new AssertionError(kind + " at +" + level + " would not die");
                face(view.targetX, view.targetY, view.targetZ, view);
                walk(view.targetDistance > 2.4);
                if (!view.winding) windingFrom = -1;
                else if (windingFrom < 0) {
                    windingFrom = view.time;
                    // How long it winds up depends on whom it swings at (decision 0110).
                    strike = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Goblin.class, RpgWorldView.player(s).getBoundingBox().inflate(16)).stream()
                            .mapToInt(Goblin::strikeTicks).findFirst().orElse(Goblins.pattern(kind).strike()));
                }
                // Someone who parries waits for the blow, then uses the opening.
                if (parry && view.winding && view.time - windingFrom >= strike - 5) context.getInput().pressKey(InputConstants.KEY_R);
                else if (view.targetDistance < 2.9 && view.charge >= 1 && (!parry || view.staggered || !view.winding)) {
                    context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                } else context.waitTick();
            }
            walk(false);
            hurt += 20 - server.computeOnServer(s -> RpgWorldView.player(s).getHealth());
        }
        double attack = server.computeOnServer(s -> RpgWorldView.player(s).getAttributeValue(Attributes.ATTACK_DAMAGE));
        double pace = (look(1).time - gameBegan) / 20.0 / ((System.nanoTime() - began) / 1.0E9);
        System.out.printf("RPG_MEASURE kill +%d (attack %.1f) %s %s: %.1f hits, %.2f s, %.1f damage taken, game ran at %.2f times real time%n", level, attack, kind,
                parry ? "parrying" : "trading", (double) blows / ROUNDS, ticks / 20.0 / ROUNDS, hurt / ROUNDS, pace);
    }

    // ---- the boss

    private static final Bosses.Kind BOSS = Bosses.Kind.valueOf(System.getProperty("rpgmod.measure.boss", "bandit_chief").toUpperCase(java.util.Locale.ROOT));

    private record BossView(double x, double z, boolean alive, float health, Action action, int into, Danger danger, boolean groggy, boolean dash, boolean area, boolean sky) {
    }

    private void boss(String[] fights) {
        platform(() -> {
            command("gamerule keep_inventory true");
            for (int i = 0; i < fights.length; i++) {
                String[] fight = fights[i].split(":");
                command("execute as @a run rpgmod smith set " + fight[0] + (fight.length > 6 ? " " + (Integer.parseInt(fight[6]) + 1) : ""));
                command("rpgmod level set @a " + (fight.length > 4 ? fight[4] : "1"));
                server.runOnServer(s -> HuntMeasure.spend(RpgWorldView.player(s)));
                command("rpgmod rune clear @a");
                if (fight.length > 7) server.runOnServer(s -> {
                    GearModule.runes().give(RpgWorldView.player(s), fight[7]);
                    GearModule.runes().wear(RpgWorldView.player(s), fight[7]);
                });
                HuntMeasure.noWindow(context);
                bossFight(Integer.parseInt(fight[0]), Integer.parseInt(fight[1]), fight.length > 2 ? Integer.parseInt(fight[2]) : 0,
                        fight.length > 3 ? Integer.parseInt(fight[3]) : 0, fight.length > 5 ? Integer.parseInt(fight[5]) : 100, new Random(i));
            }
        });
    }

    /** What the kit has beside the weapon. */
    private ItemStack potion = ItemStack.EMPTY;

    /** @param potions how many it carries; it drinks once it is down to two fifths and no blow is on its way */
    private void bossFight(int level, int skill, int men, int potions, int pace, Random luck) {
        // A sword is ready again after this many ticks.
        int rest = Math.round(13 * (100F / pace - 1));
        long mayStrike = 0;
        Boss boss = server.computeOnServer(s -> {
            RpgWorldView.command(s, "kill @e[type=!minecraft:player]");
            ServerPlayer player = RpgWorldView.player(s);
            player.teleportTo(s.overworld(), 0.5, 101, -7.5, java.util.Set.of(), 0, 0, true);
            player.setHealth(player.getMaxHealth());
            Status.current().vitals().setMana(player, 1000);
            if (potion.isEmpty()) for (ItemStack stack : player.getInventory()) if (stack.is(Items.POTION)) potion = stack.copy();
            player.getInventory().setItem(1, potion.copyWithCount(potions));
            Boss made = Bosses.type(BOSS).spawn(s.overworld(), new BlockPos(0, 101, 0), EntitySpawnReason.COMMAND);
            men(s, made, men);
            return made;
        });
        boolean more = men > 0;
        int left = potions;
        context.waitTicks(3);
        long from = look(1).time;
        Action seen = Action.NONE;
        int seenInto = 0;
        boolean[] answers = new boolean[8];
        int downs = 0;
        boolean wasDown = false;
        float hurt = 0;
        float health = look(1).health;
        float most = health;
        View view;
        BossView now;
        while (true) {
            view = look(1);
            now = server.computeOnServer(s -> new BossView(boss.getX(), boss.getZ(), boss.isAlive(), boss.getHealth(), boss.action(), boss.attackTicks(),
                    boss.attacking().map(attacking -> Danger.of(attacking, boss, RpgWorldView.player(s))).orElse(Danger.NONE), boss.staggered(),
                    HuntMeasure.ready(RpgWorldView.player(s), 0), HuntMeasure.ready(RpgWorldView.player(s), 1), HuntMeasure.ready(RpgWorldView.player(s), 2)));
            hurt += Math.max(0, health - view.health);
            health = view.health;
            if (now.groggy && !wasDown) downs++;
            if (more && now.alive && now.health <= Bosses.plan(Bosses.type(BOSS)).health() * Bosses.plan(Bosses.type(BOSS)).secondPhaseAt()) {
                more = false;
                server.runOnServer(s -> men(s, boss, Bosses.plan(Bosses.type(BOSS)).site().orElseThrow().minions().secondPhase()));
            }
            wasDown = now.groggy;
            if (health <= 0 || !now.alive || view.time - from > 300 * 20) break;
            if (skill < 0) {
                context.waitTick();
                continue;
            }
            if (!now.action.equals(seen) || now.into < seenInto) for (int i = 0; i < answers.length; i++) answers[i] = luck.nextInt(100) < skill;
            seen = now.action;
            seenInto = now.into;
            // His men first, whoever is nearest, but never with its back to a blow of the chief's that is about to fall.
            View near = men > 0 ? look(12) : view;
            int into = now.into;
            boolean blow = into >= 0 && now.action.strikes().stream().anyMatch(t -> t > into && t - into <= 5);
            boolean man = men > 0 && near.hasTarget() && near.targetHealth <= 24 && !blow;
            if (man) {
                face(near.targetX, near.targetY, near.targetZ, near);
                walk(near.targetDistance > 2.4);
                if (near.winding && luck.nextInt(100) < skill / 6) context.getInput().pressKey(InputConstants.KEY_R);
                if (near.targetDistance < 2.9 && near.charge >= 1 && near.time >= mayStrike) {
                    context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                    if (pace < 100) mayStrike = near.time + 13 + rest;
                } else context.waitTick();
                continue;
            }
            // What is left of an attack after its last blow is an opening to drink in, as long as a rest between two attacks.
            if (left > 0 && health <= most * 0.4 && !now.groggy && (now.into < 0 || now.danger.until() > 24)) {
                left--;
                context.getInput().pressKey(InputConstants.KEY_2);
                context.getInput().holdKeyFor(o -> o.keyUse, 19);
                context.getInput().pressKey(InputConstants.KEY_1);
                context.waitTick();
                health = look(1).health;
                continue;
            }
            double distance = Math.hypot(now.x - view.x, now.z - view.z);
            face(now.x, view.y + 1.4, now.z, view);
            int until = now.danger.until();
            boolean answered = until < Danger.NEVER && answers[now.danger.number()];
            // Red ground is seen as soon as it is there, and one walks off it.
            strafe(answered && now.danger.red() && until > 4);
            // Someone who watches: hits until the blow is near, then waits for it.
            if (answered && until <= 4) {
                walk(false);
                if (now.danger.red()) context.getInput().pressKey(InputConstants.KEY_LALT);
                else context.getInput().pressKey(InputConstants.KEY_R);
                context.waitTicks(3);
                continue;
            }
            walk(distance > 2.4 && !(answered && now.danger.red()));
            if (server.computeOnServer(s -> HuntMeasure.again(RpgWorldView.player(s)))) SkillInputs.press(context, 2);
            else if (distance < 3 && until > 10 && (now.dash || now.area || now.sky) && view.time >= mayStrike) {
                mayStrike = view.time + rest;
                SkillInputs.press(context, now.sky ? 2 : now.dash ? 0 : 1);
                context.waitTicks(4);
            } else if (distance < 3 && view.charge >= 1 && (until > 8 || skill == 0) && view.time >= mayStrike) {
                context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                if (pace < 100) mayStrike = view.time + 13 + rest;
            }
            else context.waitTick();
        }
        walk(false);
        strafe(false);
        System.out.printf("RPG_MEASURE boss +%d skill %d pace %d: %s after %.1f s, %.0f of %.0f health left to it, %.1f damage taken, down %d times, %d of %d potions drunk%n", level, skill, pace,
                !now.alive ? "won" : health <= 0 ? "lost" : "undecided", (view.time - from) / 20.0, now.health, Bosses.plan(Bosses.type(BOSS)).health(), hurt, downs, potions - left, potions);
        if (health > 0) return;
        context.waitFor(c -> c.gui.screen() != null);
        context.runOnClient(c -> c.player.respawn());
        context.waitFor(c -> c.player != null && c.player.isAlive() && c.gui.screen() == null);
        context.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
    }

    private boolean aside;

    private void strafe(boolean go) {
        if (go == aside) return;
        aside = go;
        if (go) context.getInput().holdKey(o -> o.keyLeft);
        else context.getInput().releaseKey(o -> o.keyLeft);
    }

    private static void men(MinecraftServer s, Boss boss, int count) {
        for (int i = 0; i < count; i++) {
            Goblin man = Goblins.type(Goblin.Kind.BANDIT).spawn(s.overworld(), BlockPos.containing(boss.getX() + (i % 2 == 0 ? 4 : -4), 101, boss.getZ() + 3), EntitySpawnReason.COMMAND);
            man.setPersistenceRequired();
        }
    }

    // ---- the road

    private void road(int minutes) {
        Map<String, Integer> kills = new TreeMap<>();
        RpgEvents.listen(MobKilled.class, e -> kills.merge((e.mob().entityTags().contains(PackKeeper.TAG) ? "pack " : "")
                + BuiltInRegistries.ENTITY_TYPE.getKey(e.mob().getType()).getPath(), 1, Integer::sum));
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal");
             TestDedicatedServerConnection connection = started.connect()) {
            server = started;
            begin();
            command("gamerule keep_inventory true");
            RegionLayout layout = server.computeOnServer(s -> RpgWorld.layout(s).orElseThrow());
            Trail road = layout.trails().getFirst();
            RegionLayout.Point village = layout.places().stream().filter(p -> p.id().equals("forest_village")).findFirst().map(layout::centerOf).orElseThrow();
            // The last point before the village: the bot hunts between here and the glade.
            int gate = 0;
            while (Math.hypot(road.way().get(gate).x() - village.x(), road.way().get(gate).z() - village.z()) > 74) gate++;
            // Makes the land first: a server that is still making it lags behind the bot, and nothing spawns.
            for (int i = 0; i < road.way().size(); i += 4) {
                RegionLayout.Point at = road.way().get(i);
                server.runOnServer(s -> {
                    for (int x = -6; x <= 6; x++) {
                        for (int z = -6; z <= 6; z++) s.overworld().getChunk((at.blockX() >> 4) + x, (at.blockZ() >> 4) + z);
                    }
                });
                // Lets the connection breathe, or it times out.
                context.waitTicks(4);
            }
            System.out.println("RPG_MEASURE land made after " + (System.nanoTime() - begun) / 1_000_000_000L + " s");
            int end = minutes * 60 * 20;
            // Walking the rest takes about 4.3 blocks a second.
            int leave = Math.max(0, end - (int) ((road.way().size() - gate) * Trail.STEP / 4.3 * 20) - 1200);
            int next = 2;
            int step = 1;
            int stuck = 0;
            int rescued = 0;
            int rested = 0;
            int deaths = 0;
            double lastX = 0;
            double lastZ = 0;
            float health = 20;
            float hurt = 0;
            int tick = 0;
            int arrivedVillage = -1;
            int lastReport = -1;
            long start = look(1).time;
            for (int round = 0; next < road.way().size(); round++) {
                View view = look(minutes == 0 ? 7 : 24);
                tick = (int) (view.time - start);
                if (tick > 60 * 60 * 20) throw new AssertionError("the bot never arrived, at point " + next);
                hurt += Math.max(0, health - view.health);
                health = view.health;
                if (health <= 0) {
                    // Back onto the road where it fell; what it carried is kept, so that the earnings can be counted.
                    context.waitFor(c -> c.gui.screen() != null);
                    context.runOnClient(c -> c.player.respawn());
                    context.waitFor(c -> c.player != null && c.player.isAlive() && c.gui.screen() == null);
                    toRoad(road.way().get(next));
                    forward = false;
                    context.getInput().releaseKey(o -> o.keyUp);
                    context.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
                    context.waitTicks(20);
                    health = 20;
                    deaths++;
                    continue;
                }
                if (health < 8) {
                    // Rests: what a retreat or a potion would do.
                    server.runOnServer(s -> RpgWorldView.player(s).setHealth(20));
                    health = 20;
                    rested++;
                }
                if (tick / 1200 > lastReport) {
                    lastReport = tick / 1200;
                    report("minute " + tick / 1200, kills, hurt, rested, deaths, rescued);
                }
                RegionLayout.Point goal = road.way().get(next);
                if (Math.hypot(goal.x() - view.x, goal.z() - view.z) < 3) {
                    next += step;
                    if (minutes > 0 && tick < leave && next >= gate) step = -1;
                    if (next <= 2) step = 1;
                    if (tick >= leave) step = 1;
                    if (arrivedVillage < 0 && next >= gate) arrivedVillage = tick;
                    continue;
                }
                if (view.hasTarget()) {
                    face(view.targetX, view.targetY, view.targetZ, view);
                    walk(view.targetDistance > 2.4);
                    if (view.targetDistance < 2.9 && view.charge >= 1) {
                        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                        stuck = 0;
                    } else context.waitTick();
                } else {
                    face(goal.x(), view.y + 1.6, goal.z(), view);
                    walk(true);
                    context.waitTick();
                }
                if (round % 10 != 0) continue;
                boolean moved = Math.hypot(view.x - lastX, view.z - lastZ) > 0.6;
                lastX = view.x;
                lastZ = view.z;
                stuck = moved ? 0 : stuck + 1;
                if (stuck > 0 && stuck < 12) context.getInput().holdKeyFor(o -> o.keyJump, 2);
                if (stuck >= 12) {
                    // Behind a tree or in a hole: back onto the road.
                    toRoad(goal);
                    rescued++;
                    stuck = 0;
                }
            }
            walk(false);
            report("arrived after " + tick / 1200.0 + " minutes, at the village after " + arrivedVillage / 1200.0, kills, hurt, rested, deaths, rescued);
        }
    }

    private void toRoad(RegionLayout.Point at) {
        server.runOnServer(s -> {
            ServerLevel level = s.overworld();
            level.getChunk(at.blockX() >> 4, at.blockZ() >> 4);
            RpgWorldView.player(s).teleportTo(level, at.blockX() + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.blockX(), at.blockZ()),
                    at.blockZ() + 0.5, java.util.Set.of(), 0, 0, true);
        });
    }

    private void report(String when, Map<String, Integer> kills, float hurt, int rested, int deaths, int rescued) {
        String earned = server.computeOnServer(s -> {
            ServerPlayer player = RpgWorldView.player(s);
            return "at " + player.blockPosition().toShortString() + ", " + PlayerProfiles.of(s).get(player.getUUID()).money(Currencies.GOLD) + " money, " + Materials.count(player, "iron_scrap") + " scrap, around: " + around(player);
        });
        System.out.println("RPG_MEASURE road " + when + ": kills " + kills + ", " + earned + ", damage taken " + Math.round(hurt) + ", rests " + rested + ", deaths " + deaths + ", rescued " + rescued
                + ", after " + (System.nanoTime() - begun) / 1_000_000_000L + " s of real time");
    }

    /** The monsters that share the game's limit, by whether they stand under the sky. */
    private static String around(ServerPlayer player) {
        int goblins = 0;
        int above = 0;
        int below = 0;
        for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(128, 256, 128), m -> m instanceof Enemy)) {
            if (mob instanceof Goblin) goblins++;
            else if (player.level().canSeeSky(mob.blockPosition())) above++;
            else below++;
        }
        return goblins + " goblins, " + above + " others in the open, " + below + " under a roof or the ground";
    }

    // ---- hands and eyes

    private void begin() {
        context.waitFor(c -> c.player != null && c.level != null);
        context.runOnClient(c -> c.options.renderDistance().set(4));
        if (Boolean.getBoolean("rpgmod.measure.listen")) RpgWorldView.listen(context);
        command("execute as @a run rpgmod class choose swordsman");
        server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.SURVIVAL));
        context.waitTicks(20);
        context.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
    }

    private void command(String text) {
        server.runOnServer(s -> RpgWorldView.command(s, text));
    }

    private View look(double sight) {
        return server.computeOnServer(s -> view(s, sight));
    }

    private static View view(MinecraftServer s, double sight) {
        ServerPlayer player = RpgWorldView.player(s);
        List<LivingEntity> enemies = player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(sight, 6, sight),
                e -> e instanceof Enemy && e.isAlive() && (player.hasLineOfSight(e) || e.distanceTo(player) < 4));
        LivingEntity target = enemies.stream().min(Comparator.comparingDouble(e -> e.distanceTo(player))).orElse(null);
        if (target == null) return new View(player.getX(), player.getY(), player.getZ(), player.getHealth(), player.getAttackStrengthScale(0), 0, 0, 0, 9999, 0, false, false, player.level().getGameTime());
        Goblin goblin = target instanceof Goblin g ? g : null;
        return new View(player.getX(), player.getY(), player.getZ(), player.getHealth(), player.getAttackStrengthScale(0), target.getX(),
                target.getY() + target.getBbHeight() * 0.6, target.getZ(), target.distanceTo(player), target.getHealth(),
                goblin != null && goblin.windingUp(), goblin != null && goblin.staggered(), player.level().getGameTime());
    }

    private void face(double x, double y, double z, View from) {
        double dx = x - from.x;
        double dz = z - from.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(y - from.y - 1.62, Math.hypot(dx, dz)));
        context.runOnClient(c -> {
            c.player.setYRot(yaw);
            c.player.setXRot(pitch);
        });
    }

    private void walk(boolean go) {
        if (go == forward) return;
        forward = go;
        if (go) context.getInput().holdKey(o -> o.keyUp);
        else context.getInput().releaseKey(o -> o.keyUp);
    }
}
