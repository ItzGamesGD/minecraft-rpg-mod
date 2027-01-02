package dev.itzgamesgd.rpgmod.gametest.measure;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.skill.SkillBar;
import dev.itzgamesgd.rpgmod.combat.skill.Skills;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import dev.itzgamesgd.rpgmod.combat.status.Vitals;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.Stat;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.npc.RpgWorldView;
import dev.itzgamesgd.rpgmod.gametest.ui.SkillInputs;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.ZoneModule;
import dev.itzgamesgd.rpgmod.zone.dungeon.DungeonRun;
import dev.itzgamesgd.rpgmod.zone.dungeon.Dungeons;
import dev.itzgamesgd.rpgmod.zone.training.TrainingRun;
import dev.itzgamesgd.rpgmod.zone.training.Trainings;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * What a player of a certain strength gets out of the goblin hunting ground, and how the dungeon goes (decision 0056).
 * A simple bot with the real keys: it trades blows, uses every skill as soon as it is ready and worth it, and parries as
 * many percent of the blows as it is told to.
 */
final class HuntMeasure {
    /** Blocks a second between two clearings. */
    private static final double PACE = 5.2;
    /** The way around the hunting ground, in its plan: three packs outside, one inside, the captain, the other inside. */
    private static final int[][] CLEARINGS = {{-18, 27}, {20, 19}, {33, -6}, {7, -4}, {1, -31}, {-27, -5}};
    /** And around the sapphire mine: the burnt fields, the camp, the rims of the pit, the centurion in it (decision 0091). */
    private static final int[][] MINE = {{24, 40}, {-25, 44}, {-27, 6}, {1, 3}, {28, 6}, {37, -25}, {0, -38}, {-37, -25}};

    /** @param x and below: the nearest goblin; {@code near} is how many stand within four blocks */
    private record Eyes(double myX, double myY, double myZ, float health, float most, float charge, boolean target, double x, double y, double z, double distance,
                        boolean winding, int strike, Danger danger, int near, boolean dash, boolean area, boolean sky, long time) {
    }

    private final ClientGameTestContext context;
    private final Random luck = new Random(7);
    private final Map<String, Integer> kills = new TreeMap<>();
    private TestDedicatedServerContext server;
    private boolean forward;
    private long windingFrom = -1;
    private boolean answers;
    private float last;
    private float hurt;
    private int deaths;
    /** For how many ticks there was somebody to fight. */
    private long fought;

    HuntMeasure(ClientGameTestContext context) {
        this.context = context;
    }

    void run(String[] runs) {
        RpgEvents.listen(MobKilled.class, e -> kills.merge(BuiltInRegistries.ENTITY_TYPE.getKey(e.mob().getType()).getPath().replace("_goblin", ""), 1, Integer::sum));
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal");
             TestDedicatedServerConnection connection = started.connect()) {
            server = started;
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(4));
            command("execute as @a run rpgmod class choose swordsman");
            command("rpgmod moves unlock @a[limit=1]");
            command("gamerule keep_inventory true");
            // Past the first quest, or its goblins would come after the bot.
            server.runOnServer(s -> {
                QuestSkips.to(RpgWorldView.player(s), "guild_start.take");
                RpgWorldView.player(s).setGameMode(GameType.SURVIVAL);
            });
            PlaceLookup.Anchor ground = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_hunting").orElseThrow());
            to(ground.column(8, 38));
            context.waitTicks(200);
            for (String run : runs) {
                String[] parts = run.split("/");
                become(parts[1].split(":"));
                if (parts[0].equals("hunt")) hunt("hunt", ground, CLEARINGS, parts[1], Double.parseDouble(parts[2]));
                else if (parts[0].equals("mine")) {
                    PlaceLookup.Anchor mine = server.computeOnServer(s -> new RpgWorld().anchor(s, "plains_mine").orElseThrow());
                    to(mine.column(0, 56));
                    context.waitTicks(200);
                    hunt("mine", mine, MINE, parts[1], Double.parseDouble(parts[2]));
                }
                else if (parts[0].equals("hold")) hold(parts[1]);
                else dungeon(ground, parts[0].equals("ruin") ? "old_ruin" : "goblin_undercroft", parts[1]);
            }
        }
    }

    private void command(String text) {
        server.runOnServer(s -> RpgWorldView.command(s, text));
    }

    /** Half of the points into attack, a third into health, the rest into defense; skill points one by one. */
    private void become(String[] as) {
        command("rpgmod level set @p " + as[0]);
        command("execute as @p run rpgmod smith set " + as[2] + " " + (Integer.parseInt(as[1]) + 1));
        // A fifth part, such as "1.10", is the tier and level of every piece of armor (decision 0096).
        String[] armor = (as.length > 4 ? as[4] : "0.0").split("\\.");
        for (String piece : new String[] {"helmet", "chest", "legs"}) {
            command("execute as @p run rpgmod smith armor " + piece + " set " + armor[1] + " " + (Integer.parseInt(armor[0]) + 1));
        }
        server.runOnServer(s -> {
            ServerPlayer player = RpgWorldView.player(s);
            GearModule.runes().clear(player);
            if (!as[3].equals("-")) {
                GearModule.runes().give(player, as[3]);
                GearModule.runes().wear(player, as[3]);
            }
            spend(player);
        });
        noWindow(context);
    }

    /** Spending points opens the status window, which would swallow every key. */
    static void noWindow(ClientGameTestContext context) {
        context.waitTicks(20);
        context.setScreen(() -> null);
        context.waitTicks(5);
    }

    static void spend(ServerPlayer player) {
        Stat[] order = {Stat.ATTACK, Stat.HEALTH, Stat.ATTACK, Stat.HEALTH, Stat.ATTACK, Stat.DEFENSE};
        for (int i = 0; i < 100; i++) Status.current().screen().handler().handle(player, Status.SPEND, order[i % order.length].id());
        for (int i = 0; i < 40; i++) Skills.current().spend(player, i % 3);
        player.setHealth(player.getMaxHealth());
    }

    /** Whether the skill in this slot can be used now. */
    static boolean ready(ServerPlayer player, int slot) {
        List<SkillBar.Slot> slots = Skills.current().bar(player).map(SkillBar::slots).orElse(List.of());
        if (slot >= slots.size()) return false;
        SkillBar.Slot at = slots.get(slot);
        return at.level() == 0 && at.readyAt() <= player.level().getGameTime() && at.mana() <= Status.current().vitals().mana(player);
    }

    /** Whether the skill in the last slot waits for a second press now, and its player has begun to fall. */
    static boolean again(ServerPlayer player) {
        List<SkillBar.Slot> slots = Skills.current().bar(player).map(SkillBar::slots).orElse(List.of());
        return slots.size() > 2 && slots.get(2).again() && !player.onGround() && player.getKnownMovement().y < 0;
    }

    private void start() {
        kills.clear();
        hurt = 0;
        deaths = 0;
        fought = 0;
        last = 0;
    }

    private void hunt(String what, PlaceLookup.Anchor ground, int[][] clearings, String as, double minutes) {
        start();
        int[] before = server.computeOnServer(HuntMeasure::purse);
        long from = look().time;
        long resting = 0;
        int laps = 0;
        int at = 0;
        double[] stood = {clearings[0][0], clearings[0][1] + 15};
        while (look().time - from < minutes * 1200) {
            int[] next = clearings[at];
            // Whoever is hurt waits a little before the next ones.
            long rest = look().time;
            for (Eyes now = look(); now.health < now.most * 0.55; now = look()) {
                // Or is struck from farther away.
                if (now.health <= 0 || now.target && (now.distance < 8 || now.health < last)) fight(200);
                else {
                    last = now.health;
                    context.waitTicks(10);
                }
            }
            resting += look().time - rest;
            context.waitTicks((int) (Math.max(0, Math.hypot(next[0] - stood[0], next[1] - stood[1]) - 9) / PACE * 20));
            if (look().health <= 0) fight(1);
            to(ground.column(next[0], next[1] + 7));
            stood = new double[] {next[0], next[1]};
            context.waitTicks(4);
            long begins = look().time;
            fight(1200);
            Eyes after = look();
            fought += after.time - begins;
            if (after.target) System.out.println("RPG_MEASURE_LEFT " + server.computeOnServer(s -> left(RpgWorldView.player(s))));
            System.out.printf("RPG_MEASURE_AT %s %d after %.1f min: %d kills, health %.0f, %d deaths%n", what, at, (look().time - from) / 1200.0, kills.values().stream().mapToInt(i -> i).sum(), look().health, deaths);
            at = (at + 1) % clearings.length;
            if (at == 0) laps++;
        }
        double spent = (look().time - from) / 1200.0;
        int[] now = server.computeOnServer(HuntMeasure::purse);
        System.out.printf("RPG_MEASURE %s %s: %.1f min, %.1f laps, %d kills %s; a minute: %.1f kills, %.0f experience, %.0f gold, %.1f scrap, %.1f steel, %.0f damage taken; %d deaths, %.0f%% resting, %.1f s of fighting for each%n",
                what, as, spent, laps + at / (double) clearings.length, kills.values().stream().mapToInt(i -> i).sum(), kills, kills.values().stream().mapToInt(i -> i).sum() / spent, experience() / spent,
                (now[0] - before[0]) / spent, (now[1] - before[1]) / spent, (now[2] - before[2]) / spent, hurt / spent, deaths, resting / 12.0 / spent, fought / 20.0 / Math.max(1, kills.values().stream().mapToInt(i -> i).sum()));
    }

    /** Who is still there after a fight that never ended, and what everyone stands on, to see who cannot get to whom. */
    private static String left(ServerPlayer player) {
        return Stream.concat(Stream.of(player), player.level().getEntitiesOfClass(Goblin.class, player.getBoundingBox().inflate(15, 6, 15), Goblin::isAlive).stream())
                .map(e -> "%s at %.1f %.1f %.1f, %s, on %s".formatted(e.getType().toShortString(), e.getX(), e.getY(), e.getZ(), e.onGround() ? "standing" : "in the air",
                        BuiltInRegistries.BLOCK.getKey(e.getBlockStateOn().getBlock()).getPath()))
                .collect(Collectors.joining("; "));
    }

    /** From the numbers in the hunting files: at the highest level the player gathers no more. */
    private double experience() {
        Map<String, Integer> each = Map.of("mossear", 4, "oliveear", 6, "coinpouch", 8, "goblin_captain", 35,
                "orc_warrior", 14, "orc_shield", 16, "orc_javelin", 12, "orc_centurion", 130);
        return kills.entrySet().stream().mapToDouble(e -> e.getValue() * each.getOrDefault(e.getKey(), 0)).sum();
    }

    private void dungeon(PlaceLookup.Anchor ground, String id, String as) {
        if (id.equals("old_ruin")) {
            // Open to whoever has done all there is, but as strong as asked.
            server.runOnServer(s -> QuestSkips.over(RpgWorldView.player(s)));
            become(as.split(":"));
        }
        for (int round = 0; round < (id.equals("old_ruin") ? 1 : 2); round++) {
            // Nobody goes in out of a fight.
            context.waitTicks(Vitals.REST_TICKS);
            while (server.computeOnServer(s -> Status.current().vitals().fighting(RpgWorldView.player(s)))) {
                fight(100);
                context.waitTicks(Vitals.REST_TICKS / 5);
            }
            start();
            long from = look().time;
            server.runOnServer(s -> {
                ServerPlayer player = RpgWorldView.player(s);
                player.setHealth(player.getMaxHealth());
                Dungeons.Outcome outcome = ZoneModule.dungeons().enter(player, id, false);
                if (outcome != Dungeons.Outcome.DONE) throw new AssertionError("cannot go in: " + outcome);
            });
            context.waitFor(c -> c.level != null && c.level.dimension() == Dungeons.DIMENSION && c.player != null);
            context.waitTicks(20);
            boolean won = false;
            float lowest = 1;
            int last = -1;
            boolean boss = false;
            while (deaths == 0 && !won && !boss) {
                int room = server.computeOnServer(s -> ZoneModule.dungeons().run(RpgWorldView.player(s)).map(run -> run.won() ? -1 : run.room()).orElse(-2));
                if (room == -2) break;
                won = room == -1;
                if (won) break;
                if (room != last) {
                    last = room;
                    // The way there, and what little rest it gives.
                    context.waitTicks(80);
                    server.runOnServer(s -> {
                        ServerPlayer player = RpgWorldView.player(s);
                        BlockPos to = ZoneModule.dungeons().run(player).map(run -> run.middle(room)).orElseThrow().south(6);
                        player.teleportTo(player.level(), to.getX() + 0.5, to.getY(), to.getZ() + 0.5, Set.of(), 180, 0, true);
                    });
                }
                context.waitTicks(6);
                int stones = server.computeOnServer(s -> ZoneModule.dungeons().run(RpgWorldView.player(s)).flatMap(DungeonRun::device).map(device -> device.order().size()).orElse(0));
                if (stones > 0) {
                    // About as long as somebody needs to look at the stones and to wake them. It does not walk over the floor that shoots up, and would only stand in it.
                    context.waitTicks(stones > 1 ? 400 : 10);
                    server.runOnServer(s -> ZoneModule.dungeons().run(RpgWorldView.player(s)).flatMap(DungeonRun::device).ifPresent(device -> device.solve(RpgWorldView.player(s).level())));
                    context.waitTicks(6);
                }
                // That fight is measured by itself.
                boss = server.computeOnServer(s -> ZoneModule.dungeons().run(RpgWorldView.player(s)).stream().flatMap(run -> run.mobs().stream()).anyMatch(mob -> mob instanceof dev.itzgamesgd.rpgmod.combat.boss.Boss));
                if (!boss) lowest = Math.min(lowest, fight(1200));
            }
            System.out.printf("RPG_MEASURE dungeon %s: %s after %.0f s, %.0f damage taken, health down to %.0f%%, %s%n", as, won ? "won" : boss ? "at the boss" : "lost", (look().time - from) / 20.0, hurt, lowest * 100, kills);
            server.runOnServer(s -> ZoneModule.dungeons().leave(RpgWorldView.player(s)));
            context.waitFor(c -> c.level != null && c.level.dimension() != Dungeons.DIMENSION && c.player != null);
            to(ground.column(8, 38));
            context.waitTicks(20);
            server.runOnServer(s -> RpgWorldView.player(s).setHealth(RpgWorldView.player(s).getMaxHealth()));
        }
    }

    /** How many it beats in the training yard (decision 0063). */
    private void hold(String as) {
        server.runOnServer(s -> {
            ServerPlayer player = RpgWorldView.player(s);
            for (int i = 0; i < 5; i++) RpgEvents.post(new MobKilled(player, Goblins.type(Goblin.Kind.MOSSEAR).create(player.level(), EntitySpawnReason.COMMAND)));
        });
        start();
        server.runOnServer(s -> ZoneModule.trainings().start(RpgWorldView.player(s), "goblin_hold").ifPresent(why -> {
            throw new AssertionError(why.getString());
        }));
        TrainingRun run = server.computeOnServer(s -> ZoneModule.trainings().run(RpgWorldView.player(s)).orElseThrow());
        long begun = 0;
        float lowest = 1;
        while (!server.computeOnServer(s -> run.over())) {
            if (begun == 0 && server.computeOnServer(s -> run.running())) begun = look().time;
            context.waitTick();
            lowest = Math.min(lowest, fight(20));
        }
        long end = look().time;
        System.out.printf("RPG_MEASURE hold %s: %d in %.0f s, %.0f damage taken, health down to %.0f%%%n", as, run.count(), (end - begun) / 20.0, hurt, lowest * 100);
        context.waitFor(c -> c.level != null && c.level.dimension() != Trainings.DIMENSION && c.player != null);
        context.waitTicks(20);
    }

    /** Until nobody is left or it falls. How far down the health went, from 0 to 1. */
    private float fight(int most) {
        float lowest = 1;
        long from = look().time;
        while (true) {
            Eyes now = look();
            hurt += Math.max(0, last - now.health);
            last = now.health;
            lowest = Math.min(lowest, now.health / now.most);
            if (now.health <= 0) {
                deaths++;
                walk(false);
                context.waitFor(c -> c.gui.screen() instanceof DeathScreen);
                context.waitTicks(25);
                context.runOnClient(c -> c.player.respawn());
                context.waitFor(c -> c.player != null && c.player.isAlive() && c.gui.screen() == null);
                context.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
                // Back from where one gets up again.
                context.waitTicks(400);
                last = 0;
                return 0;
            }
            if (!now.target || now.time - from > most) {
                walk(false);
                return lowest;
            }
            face(now);
            walk(now.distance > 2.4);
            if (!now.winding && now.danger.until() == Danger.NEVER) windingFrom = -1;
            else if (windingFrom < 0) {
                windingFrom = now.time;
                answers = luck.nextInt(100) < skill;
            }
            if (answers && now.danger.until() <= 4) context.getInput().pressKey(now.danger.red() ? InputConstants.KEY_LALT : InputConstants.KEY_R);
            else if (now.winding && answers && now.distance < 3.5 && now.time - windingFrom >= now.strike - 5) context.getInput().pressKey(InputConstants.KEY_R);
            else if (server.computeOnServer(s -> again(RpgWorldView.player(s)))) SkillInputs.press(context, 2);
            else if (now.sky && now.near >= 3) SkillInputs.press(context, 2);
            else if (now.area && now.near >= 2) SkillInputs.press(context, 1);
            else if (now.dash && now.distance < 6) SkillInputs.press(context, 0);
            else if (now.distance < 2.9 && now.charge >= 1) context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            else context.waitTick();
        }
    }

    private final int skill = Integer.getInteger("rpgmod.measure.skill", 50);

    private static int[] purse(MinecraftServer s) {
        ServerPlayer player = RpgWorldView.player(s);
        return new int[] {PlayerProfiles.of(s).get(player.getUUID()).money(Currencies.GOLD), Materials.count(player, "iron_scrap"), Materials.count(player, "steel")};
    }

    private Eyes look() {
        return server.computeOnServer(s -> {
            ServerPlayer player = RpgWorldView.player(s);
            List<Goblin> goblins = player.level().getEntitiesOfClass(Goblin.class, player.getBoundingBox().inflate(15, 6, 15), Goblin::isAlive);
            Goblin nearest = goblins.stream().min(Comparator.comparingDouble(e -> e.distanceTo(player))).orElse(null);
            long time = player.level().getGameTime();
            int near = (int) goblins.stream().filter(e -> e.distanceTo(player) < 3).count();
            return nearest == null
                    ? new Eyes(player.getX(), player.getY(), player.getZ(), player.getHealth(), player.getMaxHealth(), 0, false, 0, 0, 0, 99, false, 0, Danger.NONE, 0, false, false, false, time)
                    : new Eyes(player.getX(), player.getY(), player.getZ(), player.getHealth(), player.getMaxHealth(), player.getAttackStrengthScale(0), true, nearest.getX(),
                            nearest.getY() + nearest.getBbHeight() * 0.6, nearest.getZ(), nearest.distanceTo(player), nearest.windingUp(), nearest.strikeTicks(),
                            nearest.doing().map(doing -> Danger.of(doing, nearest, player)).orElse(Danger.NONE), near, ready(player, 0), ready(player, 1), ready(player, 2), time);
        });
    }

    private void to(BlockPos column) {
        server.runOnServer(s -> {
            ServerLevel level = s.overworld();
            level.getChunk(column);
            RpgWorldView.player(s).teleportTo(level, column.getX() + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()), column.getZ() + 0.5, Set.of(), 0, 0, true);
        });
        context.waitTicks(2);
    }

    private void face(Eyes now) {
        double dx = now.x - now.myX;
        double dz = now.z - now.myZ;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(now.y - now.myY - 1.62, Math.hypot(dx, dz)));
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
