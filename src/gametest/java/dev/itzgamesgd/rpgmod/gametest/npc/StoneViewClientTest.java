package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.ui.NoticeHud;
import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.npc.Npcs;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.ZoneModule;
import dev.itzgamesgd.rpgmod.zone.dungeon.DungeonRun;
import dev.itzgamesgd.rpgmod.zone.dungeon.Dungeons;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * Decision 0072 in a real new 'RPG' world: the trade at the stones and the mercenary, the goblins the stones have spread
 * to, and the stoneclad goblin once the sword has broken through. Opt-in with {@code -Drpgmod.stoneview=true}; with
 * {@code -Drpgmod.stoneview.part=trade}, {@code back} or {@code end} only that third, {@code fight} only the fight of the first.
 */
public final class StoneViewClientTest implements FabricClientGameTest {
    /** When the stones of the mercenary come, as in its file. His smash looks the same but comes a tick earlier. */
    private static final List<Integer> LINE = List.of(24);

    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;
    private int shot = 1;
    private StoryPlay play;
    private Vec3 middle = Vec3.ZERO;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.stoneview")) {
            System.out.println("RPG_STONEVIEW_SKIPPED (set -Drpgmod.stoneview=true to run)");
            return;
        }
        this.context = context;
        String part = System.getProperty("rpgmod.stoneview.part", "");
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal"); TestDedicatedServerConnection joined = started.connect()) {
            server = started;
            connection = joined;
            play = new StoryPlay(context, server, this::picture);
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            server.runOnServer(s -> {
                for (String command : new String[] {"time set 6000", "weather clear", "execute as @a run rpgmod class choose swordsman", "rpgmod level set @a 9"}) RpgWorldView.command(s, command);
                QuestSkips.to(player(s), switch (part) {
                    case "fight" -> "stone_buyer.trade";
                    case "back" -> "stone_buyer.smith";
                    case "end" -> "breakthrough.highest";
                    default -> "stone_buyer.merchant";
                });
                GearModule.smithing().set(player(s), new WeaponState(7, false));
                player(s).setGameMode(GameType.SURVIVAL);
            });
            // The news of all that was skipped, one after the other.
            context.waitTicks(20 * 40);
            if (part.isEmpty() || part.equals("trade") || part.equals("fight")) trade(part.equals("fight"));
            if (part.isEmpty() || part.equals("back")) back();
            if (part.isEmpty() || part.equals("end")) end();
            System.out.println("RPG_STONEVIEW_COMPLETE");
        }
    }

    // ---- the trade

    private void trade(boolean fightOnly) {
        if (!fightOnly) {
            PlaceLookup.Anchor market = anchor("plains_town");
            RpgWorldView.go(server, connection, market.column(5, 65), 0, market.yaw(-90), 4);
            talk("merchant");
            dialogue("merchant");
            until("the merchant asks them along", 100, () -> stage().equals("stone_buyer.go"));
            talk("merchant");
            context.waitFor(c -> c.gui.screen() instanceof DialogueScreen, 400);
            context.waitTicks(60);
            picture("sets-out");
            ScreenClicks.click(context, "지금 출발할게요");
        }
        until("the trade is next", 100, () -> stage().equals("stone_buyer.trade"));
        PlaceLookup.Anchor stones = anchor("forest_stones");
        middle = Vec3.atCenterOf(stones.column(0, 0));
        if (!fightOnly) {
            until("they are at the stones", 100, () -> server.computeOnServer(s -> player(s).position().subtract(middle).horizontalDistance()) < 32);
            context.waitTicks(60);
            picture("arrives");
        }
        RpgWorldView.go(server, connection, stones.column(1, 40), 0, stones.yaw(180), 4);
        context.waitTicks(60);
        picture("from-the-path");
        // No nearer than one can see from without them all beginning.
        until("it begins", 400, () -> {
            BlockPos at = stones.column(0, 27);
            RpgWorldView.go(server, connection, at, 0, stones.yaw(180), 4);
            return !phase().isEmpty();
        });
        context.waitTicks(30);
        picture("hide");
        until("they talk", 400, () -> phase().equals("TALK"));
        String last = "";
        for (int i = 0; i < 20 * 90 && phase().equals("TALK"); i += 5) {
            String now = server.computeOnServer(s -> NpcModule.townsfolk().words(player(s)).map(Object::toString).orElse(""));
            if (!now.equals(last) && !now.isEmpty()) {
                context.waitTicks(16);
                picture("talk");
                last = now;
            }
            context.waitTicks(5);
        }
        until("he fights", 100, () -> phase().equals("FIGHT"));
        context.waitTicks(16);
        picture("fight-begins");
        if (!fightOnly) {
            // Falls once: no second talk.
            server.runOnServer(s -> player(s).kill(player(s).level()));
            context.waitTicks(30);
            context.runOnClient(c -> c.player.respawn());
            until("they get up", 100, this::alive);
            context.waitTicks(30);
            picture("gets-up");
            until("he fights again", 900, () -> phase().equals("FIGHT"));
        }
        mercenary();
        until("the quest goes on", 400, () -> stage().equals("stone_buyer.pay"));
        // Cards go by the real time and the dark by ticks, so where this runs slowly the card may be gone before it is light.
        until("they are told of the crystal", 20, () -> context.computeOnClient(c -> NoticeHud.INSTANCE.shown().toString()).contains("violet_crystal"));
        for (int i = 0; i < 3; i++) {
            context.waitTicks(15);
            picture("crystal");
        }
        PlaceLookup.Anchor town = anchor("plains_town");
        until("they are back in the kingdom", 200, () -> server.computeOnServer(s -> player(s).position().subtract(Vec3.atCenterOf(town.column(5, 64))).horizontalDistance()) < 3);
        context.waitTicks(40);
        picture("back-in-town");
        if (fightOnly) return;
        // He has been to the guild in the meantime, and speaks first.
        dialogue("merchant-pays");
        RpgWorldView.go(server, connection, town.column(-47, -6), 0, town.yaw(90), 2);
        talk("royal_smith");
        dialogue("smith");
        until("the stones spread", 100, () -> stage().equals("spreading_stones.ask"));
    }

    /** Hits him no faster than one does by hand, and steps aside only from the line. */
    private void mercenary() {
        int began = tick(), blows = 0, potions = 0, lines = 0;
        boolean grown = false;
        while (phase().equals("FIGHT")) {
            if (!alive()) throw new AssertionError("fell after " + (tick() - began) / 20 + " seconds and " + blows + " blows");
            String attack = server.computeOnServer(s -> bosses(s).findFirst().map(boss -> boss.action().animation() + (boss.inSecondPhase() ? " 2" : "") + (boss.action().strikes().equals(LINE) ? " line" : "")).orElse(""));
            if (attack.contains(" 2") && !grown) {
                grown = true;
                context.waitTicks(20);
                stand(4.5);
                picture("grown");
                continue;
            }
            if (attack.endsWith("line") && lines < 4) {
                lines++;
                stepAside();
                for (int i = 0; i < 6; i++) {
                    context.waitTicks(4);
                    picture("line");
                }
                continue;
            }
            stand(2.4);
            context.getInput().pressKey(options -> options.keyAttack);
            if (blows++ % 9 == 4) {
                context.waitTicks(3);
                picture("mercenary");
            }
            context.waitTicks(14);
            // He uses his long one on whoever keeps away.
            if (grown && blows % 6 == 0) {
                standInside(8);
                context.waitTicks(20);
            }
            if (sip()) potions++;
            if (tick() - began > 20 * 400) throw new AssertionError("it takes too long: " + server.computeOnServer(s -> bosses(s).map(LivingEntity::getHealth).toList().toString()));
        }
        if (lines == 0) say("he never sent the stones in a line");
        say("the mercenary took " + (tick() - began) / 20 + " seconds, " + blows + " blows and " + potions + " potions");
        context.waitTicks(20);
        picture("won");
    }

    /** That far from him towards the middle, so that they stay among the stones. */
    private void standInside(double distance) {
        double[] at = foes();
        if (at == null) return;
        server.runOnServer(s -> {
            Vec3 off = middle.subtract(at[0], 0, at[2]).multiply(1, 0, 1);
            Vec3 to = off.lengthSqr() < 1 ? new Vec3(0, 0, distance) : off.normalize().scale(distance);
            player(s).teleportTo(player(s).level(), at[0] + to.x, at[1], at[2] + to.z, Set.of(), player(s).getYRot(), 4, true);
        });
        context.waitTicks(2);
        face(this::foes);
    }

    /** Out of the line, to where one sees all of it. */
    private void stepAside() {
        double[] at = foes();
        if (at == null) return;
        server.runOnServer(s -> {
            Vec3 off = new Vec3(player(s).getX() - at[0], 0, player(s).getZ() - at[2]).normalize();
            Vec3 aside = new Vec3(-off.z, 0, off.x);
            if (aside.dot(middle.subtract(at[0], at[1], at[2])) < 0) aside = aside.scale(-1);
            Vec3 to = new Vec3(at[0], at[1], at[2]).add(off.scale(5)).add(aside.scale(6));
            Vec3 look = new Vec3(at[0], at[1], at[2]).add(off.scale(3.5)).subtract(to);
            player(s).teleportTo(player(s).level(), to.x, to.y, to.z, Set.of(), (float) Math.toDegrees(Math.atan2(-look.x, look.z)), 12, true);
        });
        context.waitTicks(1);
    }

    /** That far from the nearest enemy, looking at it. */
    private void stand(double distance) {
        double[] at = foes();
        if (at == null) return;
        if (Math.abs(away(at) - distance) > 0.8) beside(at, distance);
        face(this::foes);
    }

    // ---- what comes after it

    private void back() {
        PlaceLookup.Anchor town = anchor("plains_town");
        RpgWorldView.go(server, connection, town.column(0, 26), 0, town.yaw(180), 4);
        // He comes running, wherever they are in the kingdom.
        server.runOnServer(s -> QuestSkips.to(player(s), "spreading_stones.ask"));
        play.listen("alarm", "spreading_stones.hunt", 20 * 90);
        server.runOnServer(s -> GearModule.smithing().set(player(s), new WeaponState(8, false)));
        PlaceLookup.Anchor ground = anchor("forest_hunting");
        RpgWorldView.go(server, connection, ground.column(-18, 39), 0, ground.yaw(180), 4);
        until("they are there", 400, () -> foes() != null);
        context.waitTicks(20);
        stand(5);
        picture("stonetouched");
        int began = tick(), blows = 0, potions = 0;
        while (foes() != null && away(foes()) < 20) {
            if (!alive()) throw new AssertionError("fell among them");
            stand(2.2);
            context.getInput().pressKey(options -> options.keyAttack);
            if (blows++ % 5 == 2) {
                context.waitTicks(3);
                picture("stonetouched-fight");
            }
            context.waitTicks(14);
            if (sip()) potions++;
            if (tick() - began > 20 * 200) throw new AssertionError("it takes too long");
        }
        say("one pack took " + (tick() - began) / 20 + " seconds, " + blows + " blows and " + potions + " potions, the player has " + server.computeOnServer(s -> Math.round(player(s).getHealth() / player(s).getMaxHealth() * 100)) + "% left");
        // What he has in his hand is to be seen before anybody asks for it.
        play.look("young-man-holds", 3.5);
        // One pack is enough to see it. He has something to say afterwards.
        server.runOnServer(s -> QuestSkips.to(player(s), "spreading_stones.stone"));
        dialogue("young-man-stone");
        until("the clerk is next", 100, () -> stage().equals("spreading_stones.report"));
        RpgWorldView.go(server, connection, town.column(-23, 24), 0, town.yaw(90), 2);
        context.waitTicks(100);
        talk("guild_clerk");
        dialogue("clerk-told");
    }

    /** Down into the ruin once more, with the crystal on the sword. */
    private void end() {
        PlaceLookup.Anchor town = anchor("plains_town");
        server.runOnServer(s -> {
            QuestSkips.to(player(s), "breakthrough.highest");
            GearModule.smithing().set(player(s), new WeaponState(1, 0, false));
            player(s).setHealth(player(s).getMaxHealth());
        });
        until("it has broken through", 200, () -> stage().equals("undercroft_again.smith"));
        RpgWorldView.go(server, connection, town.column(-47, -6), 0, town.yaw(90), 2);
        dialogue("smith-ready");
        until("back to the ruins", 100, () -> stage().equals("undercroft_again.fight"));
        context.waitTicks(20 * 10);
        server.runOnServer(s -> ZoneModule.dungeons().enter(player(s), "goblin_undercroft", false));
        context.waitFor(c -> c.gui.screen() == null && c.level.dimension() == Dungeons.DIMENSION, RpgWorldView.CHUNK_TIMEOUT);
        room(1, 6);
        for (int wave = 0; wave < 2; wave++) {
            until("a wave", 100, () -> server.computeOnServer(s -> !run(s).mobs().isEmpty()));
            context.waitTicks(4);
            server.runOnServer(s -> run(s).slay(player(s).level()));
            context.waitTicks(8);
        }
        room(2, 8);
        until("he is there", 100, () -> server.computeOnServer(s -> !run(s).mobs().isEmpty()));
        face(this::foes);
        context.waitTicks(20);
        picture("stoneclad");
        stoneclad();
        until("it is paid back", 200, () -> stage().equals("undercroft_again.outside"));
        picture("paid-back");
        server.runOnServer(s -> ZoneModule.dungeons().leave(player(s)));
        context.waitFor(c -> c.gui.screen() == null && c.level.dimension() != Dungeons.DIMENSION, RpgWorldView.CHUNK_TIMEOUT);
        until("nobody outside is told when they are brought out", 60, () -> !context.computeOnClient(c -> NoticeHud.INSTANCE.shown().toString()).contains("message.rpgmod.dungeon.linger"));
        play.listen("dark", "undercroft_again.report", 20 * 90);
        RpgWorldView.go(server, connection, town.column(-23, 24), 0, town.yaw(90), 2);
        talk("guild_clerk");
        dialogue("clerk-tower");
        context.waitTicks(40);
        picture("end");
    }

    private void stoneclad() {
        int began = tick(), blows = 0, potions = 0, broke = 0;
        while (server.computeOnServer(s -> !run(s).won())) {
            if (!alive()) throw new AssertionError("fell to it again after " + (tick() - began) / 20 + " seconds");
            stand(2.4);
            context.getInput().pressKey(options -> options.keyAttack);
            blows++;
            context.waitTicks(3);
            boolean broken = server.computeOnServer(s -> run(s).mobs().stream().anyMatch(mob -> mob instanceof Goblin goblin && goblin.broken()));
            if (broken && broke == 0) {
                broke = blows;
                picture("stoneclad-breaks");
                context.waitTicks(10);
                stand(5);
                picture("stoneclad-broken");
            }
            if (blows % 6 == 2) picture("stoneclad-fight");
            context.waitTicks(11);
            if (sip()) potions++;
            if (tick() - began > 20 * 300) throw new AssertionError("it takes too long");
        }
        say("the stoneclad goblin took " + (tick() - began) / 20 + " seconds, " + blows + " blows (broken by the " + broke + "th) and " + potions + " potions");
    }

    private void room(int room, int before) {
        server.runOnServer(s -> {
            BlockPos at = run(s).middle(room).south(before);
            player(s).teleportTo(player(s).level(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 180, 0, true);
        });
    }

    private static DungeonRun run(MinecraftServer s) {
        return ZoneModule.dungeons().run(player(s)).orElseThrow();
    }

    private static Stream<Boss> bosses(MinecraftServer s) {
        return player(s).level().getEntitiesOfClass(Boss.class, player(s).getBoundingBox().inflate(40), LivingEntity::isAlive).stream();
    }

    // ---- helpers

    /** Where the nearest enemy is, or nothing. */
    private double[] foes() {
        return server.computeOnServer(s -> Stream.concat(bosses(s), player(s).level().getEntitiesOfClass(Goblin.class, player(s).getBoundingBox().inflate(40), LivingEntity::isAlive).stream())
                .min((a, b) -> Double.compare(a.distanceToSqr(player(s)), b.distanceToSqr(player(s))))
                .map(foe -> new double[] {foe.getX(), foe.getY(), foe.getZ()}).orElse(null));
    }

    private String phase() {
        return server.computeOnServer(s -> NpcModule.defences().phase(player(s)).orElse(""));
    }

    /** Once they stand there: how long that takes depends on the computer. */
    private void talk(String npc) {
        until(npc + " is there", 20 * 120, () -> server.computeOnServer(s -> person(s, npc).isPresent()));
        for (int i = 0; i < 10 && context.computeOnClient(c -> c.gui.screen() == null); i++) {
            face(() -> server.computeOnServer(s -> person(s, npc).map(who -> new double[] {who.getX(), who.getY(), who.getZ()}).orElse(null)));
            // At the chest, not over the head.
            context.runOnClient(c -> c.player.setXRot(15));
            context.waitTicks(1);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitTicks(20);
        }
        String shows = context.computeOnClient(c -> String.valueOf(c.gui.screen()));
        if (shows.contains("DialogueScreen")) return;
        picture("no-talk");
        throw new AssertionError(npc + " does not talk, at " + stage() + ", the screen is " + shows + ", the player at " + server.computeOnServer(s -> player(s).position() + " and they at " + person(s, npc).map(Entity::position)));
    }

    private static Optional<Mannequin> person(MinecraftServer s, String npc) {
        return player(s).level().getEntitiesOfClass(Mannequin.class, player(s).getBoundingBox().inflate(6), one -> Npcs.idOf(one).filter(npc::equals).isPresent()).stream().findFirst();
    }

    private void dialogue(String who) {
        play.hear(who);
        play.close();
    }

    private PlaceLookup.Anchor anchor(String place) {
        return server.computeOnServer(s -> new RpgWorld().anchor(s, place).orElseThrow());
    }

    private double away(double[] at) {
        return at == null ? 0 : server.computeOnServer(s -> Math.hypot(player(s).getX() - at[0], player(s).getZ() - at[2]));
    }

    private void near(double[] at, double distance) {
        if (at != null && away(at) > distance + 0.8) beside(at, distance);
    }

    private void beside(double[] at, double distance) {
        if (at == null) return;
        server.runOnServer(s -> {
            Vec3 off = new Vec3(player(s).getX() - at[0], 0, player(s).getZ() - at[2]).normalize().scale(distance);
            player(s).teleportTo(player(s).level(), at[0] + off.x, at[1], at[2] + off.z, Set.of(), player(s).getYRot(), 4, true);
        });
        context.waitTicks(2);
    }

    private void face(Supplier<double[]> where) {
        double[] at = where.get();
        if (at == null) return;
        context.runOnClient(c -> {
            c.player.setYRot((float) Math.toDegrees(Math.atan2(-(at[0] - c.player.getX()), at[2] - c.player.getZ())));
            c.player.setXRot(6);
        });
        context.waitTicks(1);
    }

    private boolean alive() {
        return server.computeOnServer(s -> player(s).isAlive());
    }

    /** It neither dodges nor parries, so it gets more potions than anyone carries. How many is what matters. */
    private boolean sip() {
        if (server.computeOnServer(s -> player(s).getHealth() >= player(s).getMaxHealth() * 0.4F)) return false;
        server.runOnServer(s -> {
            if (!drink(player(s))) player(s).heal(8);
        });
        context.waitTicks(16);
        return true;
    }

    private static boolean drink(ServerPlayer player) {
        for (ItemStack stack : player.getInventory()) {
            if (!stack.is(Items.POTION)) continue;
            stack.finishUsingItem(player.level(), player);
            return true;
        }
        return false;
    }

    private String stage() {
        return play.stage();
    }

    private int tick() {
        return server.computeOnServer(MinecraftServer::getTickCount);
    }

    private static ServerPlayer player(MinecraftServer s) {
        return RpgWorldView.player(s);
    }

    private void picture(String what) {
        context.runOnClient(c -> c.gui.toastManager().clear());
        context.takeScreenshot("stoneview-%02d-%s".formatted(shot++, what));
    }

    private void say(String what) {
        System.out.println("RPG_STONEVIEW " + what);
    }

    private void until(String what, int most, BooleanSupplier done) {
        for (int i = 0; i < most; i += 2) {
            if (done.getAsBoolean()) return;
            context.waitTicks(2);
        }
        throw new AssertionError(what + ": not within " + most / 20 + " seconds, in " + phase() + ", at " + stage());
    }
}
