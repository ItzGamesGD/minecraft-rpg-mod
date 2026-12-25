package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.quest.ObjectiveHud;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * Decision 0059 in a real new 'RPG' world, with real clicks: the young man is home, goblins raid the field while the chief
 * talks, the plough is mended, and the chief's letter goes to the kingdom. The player leaves and comes back in the middle
 * of the raid. Opt-in with {@code -Drpgmod.questview=true}. The road there is {@link RoadViewClientTest}'s.
 */
public final class QuestViewClientTest implements FabricClientGameTest {
    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;
    private PlaceLookup.Anchor village;
    private int shot = 1;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.questview")) {
            System.out.println("RPG_QUESTVIEW_SKIPPED (set -Drpgmod.questview=true to run)");
            return;
        }
        this.context = context;
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal")) {
            server = started;
            try (TestDedicatedServerConnection joined = started.connect()) {
                connection = joined;
                context.waitFor(c -> c.player != null && c.level != null);
                context.runOnClient(c -> c.options.renderDistance().set(8));
                server.runOnServer(s -> {
                    for (String command : new String[] {"time set 6000", "weather clear", "execute as @a run rpgmod class choose swordsman"}) RpgWorldView.command(s, command);
                    player(s).setGameMode(GameType.SURVIVAL);
                });
                village = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_village").orElseThrow());
                go(0, 40, 180);
                server.runOnServer(s -> QuestSkips.to(player(s), "first_road", 4));
                home();
                raid();
            }
            // Out and in again in the middle of the raid: they come again, and the one that fell still counts.
            try (TestDedicatedServerConnection joined = started.connect()) {
                connection = joined;
                context.waitFor(c -> c.player != null && c.level != null);
                expect("5:1");
                until("they come again", 400, () -> goblins() == 3);
                kill(2);
                context.waitTicks(20);
                expect("6:0");
                farmer();
                letter();
                kingdom();
                System.out.println("RPG_QUESTVIEW_COMPLETE");
            }
        }
    }

    private void home() {
        until("he goes home", 900, () -> server.computeOnServer(s -> NpcModule.scenes().arrived(player(s))) && manAt(0, -10));
        go(-2, -8, 180);
        context.waitTicks(80);
        picture("home");
        expect("4:0");
        shows("이장과 대화하기");
        talk("chief-1");
        ScreenClicks.click(context, "다음");
        context.waitTicks(50);
        picture("chief-2");
        // Whoever leaves in the middle has not talked yet, and hears it from the start.
        context.setScreen(() -> null);
        context.waitTicks(5);
        expect("4:0");
        talk("chief-again");
        next();
        expect("4:0");
        next();
        picture("chief-3");
        expect("5:0");
        context.setScreen(() -> null);
    }

    private void raid() {
        until("the goblins come", 200, () -> goblins() == 3);
        context.waitTicks(20);
        shows("0/3");
        until("he runs to the field", 600, () -> manAt(18, 25));
        go(16, 26, -90);
        context.waitTicks(60);
        picture("field");
        if (!server.computeOnServer(s -> goblins(s).stream().allMatch(goblin -> goblin.distanceToSqr(Vec3.atBottomCenterOf(village.column(37, 25).atY((int) goblin.getY()))) < 12 * 12))) {
            throw new AssertionError("they are not in the field");
        }
        go(28, 25, -90);
        until("they turn on the player inside the village", 200, () -> server.computeOnServer(s -> goblins(s).stream().anyMatch(goblin -> goblin.getTarget() == player(s))
                && Goblins.isSafe(s.overworld(), player(s).getX(), player(s).getZ())));
        until("one strikes", 200, () -> server.computeOnServer(s -> player(s).getHealth() < player(s).getMaxHealth()));
        picture("fight");
        kill(1);
        context.waitTicks(10);
        expect("5:1");
    }

    private void farmer() {
        if (server.computeOnServer(s -> Materials.count(player(s), "iron_scrap")) < 3) throw new AssertionError("the goblins left no scrap");
        until("he runs to the farmer", 400, () -> manAt(30, 24));
        go(32, 22, -20);
        context.waitTicks(60);
        picture("plough");
        talk("farmer");
        ScreenClicks.click(context, "쇳조각 3개 건네주기");
        context.waitTicks(60);
        picture("farmer-done");
        expect("7:0");
        context.setScreen(() -> null);
    }

    private void letter() {
        until("he tells his father", 900, () -> manAt(0, -10));
        go(-2, -8, 180);
        context.waitTicks(40);
        talk("letter-1");
        for (int page = 2; page <= 4; page++) {
            next();
            picture("letter-" + page);
        }
        expect("8:0");
        context.setScreen(() -> null);
        context.waitTicks(60);
        go(0, -14, 180);
        context.waitTicks(30);
        picture("farewell");
        for (int z = -24; z >= -52; z -= 7) {
            int at = z;
            until("he goes ahead", 200, () -> !manAt(0, at + 10));
            go(0, z, 180);
            context.waitTicks(20);
        }
        // He says goodbye as he gets there, which may be over before this looks.
        until("he is at the north gate", 300, () -> manAt(0, -54) && server.computeOnServer(s -> NpcModule.scenes().arrived(player(s))));
        picture("gate");
        // Outside he does not show the way back.
        go(0, -100, 180);
        context.waitTicks(100);
        go(0, -190, 180);
        context.waitTicks(100);
        if (server.computeOnServer(s -> NpcModule.scenes().figure(player(s)).isPresent())) throw new AssertionError("he comes along behind the player");
    }

    private void kingdom() {
        int money = money();
        PlaceLookup.Anchor capital = server.computeOnServer(s -> new RpgWorld().anchor(s, "plains_town").orElseThrow());
        RpgWorldView.go(server, connection, capital.column(0, 92), 0, capital.yaw(180), 0);
        context.waitTicks(30);
        picture("finished");
        expect("0:0");
        if (money() != money + 100) throw new AssertionError("paid " + (money() - money));
        context.waitTicks(25);
        String next = context.computeOnClient(c -> ObjectiveHud.INSTANCE.shown().orElseThrow().text().toString());
        if (!next.contains("guild_start.smith")) throw new AssertionError("the smith should come next, says " + next);
    }

    private static ServerPlayer player(MinecraftServer s) {
        return RpgWorldView.player(s);
    }

    /** To a spot of the village's plan, looking that way: 180 is north there. */
    private void go(int x, int z, float yaw) {
        RpgWorldView.go(server, connection, village.column(x, z), 0, village.yaw(yaw), 4);
    }

    /** Right click on whoever is in front, and the whole first line. */
    private void talk(String shot) {
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitFor(c -> c.gui.screen() != null);
        context.waitTicks(50);
        picture(shot);
    }

    private void next() {
        ScreenClicks.click(context, "다음");
        context.waitTicks(50);
    }

    private void picture(String what) {
        context.runOnClient(c -> c.gui.toastManager().clear());
        context.takeScreenshot("questview-%02d-%s".formatted(shot++, what));
    }

    /** Whether the young man is within a few blocks of that spot of the village. */
    private boolean manAt(int x, int z) {
        BlockPos spot = village.column(x, z);
        Vec3 man = server.computeOnServer(s -> NpcModule.scenes().figure(player(s)).map(Mannequin::position).orElse(null));
        return man != null && Math.hypot(man.x - spot.getX() - 0.5, man.z - spot.getZ() - 0.5) < 3;
    }

    private String said() {
        return server.computeOnServer(s -> NpcModule.townsfolk().words(player(s)).map(words -> ((TranslatableContents) words.getContents()).getKey()).orElse(""));
    }

    private static List<Goblin> goblins(MinecraftServer s) {
        return s.overworld().getEntitiesOfClass(Goblin.class, player(s).getBoundingBox().inflate(80), LivingEntity::isAlive);
    }

    private int goblins() {
        return server.computeOnServer(s -> goblins(s).size());
    }

    private void kill(int count) {
        server.runOnServer(s -> {
            goblins(s).stream().limit(count).forEach(goblin -> goblin.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(player(s)), 1000));
            player(s).setHealth(player(s).getMaxHealth());
        });
    }

    private int money() {
        return server.computeOnServer(s -> PlayerProfiles.of(s).get(player(s).getUUID()).money(Currencies.GOLD));
    }

    private void until(String what, int most, BooleanSupplier done) {
        for (int i = 0; i < most; i += 5) {
            if (done.getAsBoolean()) return;
            context.waitTicks(5);
        }
        throw new AssertionError(what + ": not within " + most / 20 + " seconds, at " + at() + ", he is at "
                + server.computeOnServer(s -> NpcModule.scenes().figure(player(s)).map(man -> man.position().toString()).orElse("nowhere")) + " and says " + said() + ", goblins " + goblins());
    }

    private String at() {
        return server.computeOnServer(s -> QuestModule.quests().current(player(s)).map(c -> c.index() + ":" + c.count()).orElse("finished"));
    }

    private void expect(String where) {
        if (!at().equals(where)) throw new AssertionError("expected " + where + ", got " + at());
    }

    /** The objective on the client's screen ends with this. */
    private void shows(String end) {
        String text = context.computeOnClient(c -> ObjectiveHud.INSTANCE.shown().map(v -> v.text().getString()).orElse("nothing"));
        if (!text.endsWith(end)) throw new AssertionError("the screen says " + text + ", not " + end);
    }
}
