package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.quest.ObjectiveHud;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.util.ArrayList;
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
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * Decision 0079 in a real new 'RPG' world, with real clicks: the young man is home, his father hears what has happened and
 * hands over a letter, which is in the inventory from then on, also for someone who leaves and comes back. The young man
 * shows the way to the north gate, along the road. Opt-in with {@code -Drpgmod.questview=true}. The road there is {@link RoadViewClientTest}'s, and what
 * becomes of the letter {@link AmbushViewClientTest}'s.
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
                // What the young man was answered on the way his father has heard from him.
                server.runOnServer(s -> {
                    QuestSkips.to(player(s), "first_road", 5);
                    PlayerProfiles.of(s).update(player(s).getUUID(), profile -> profile.withUnlock("from_far"));
                });
                home();
                letter();
            }
            try (TestDedicatedServerConnection joined = started.connect()) {
                connection = joined;
                context.waitFor(c -> c.player != null && c.level != null);
                expect("6:0");
                until("the letter is still there", 100, () -> letters() == 1);
                farewell();
                System.out.println("RPG_QUESTVIEW_COMPLETE");
            }
        }
    }

    private void home() {
        until("he goes home", 900, () -> server.computeOnServer(s -> NpcModule.scenes().arrived(player(s))) && manAt(0, -10));
        go(-2, -8, 180);
        context.waitTicks(80);
        picture("home");
        expect("5:0");
        shows("이장 베른과 대화하기");
        talk("chief-1");
        ScreenClicks.click(context, "다음");
        context.waitTicks(50);
        picture("chief-2");
        // Whoever leaves in the middle has not talked yet, and hears it from the start.
        context.setScreen(() -> null);
        context.waitTicks(5);
        expect("5:0");
        // The view has turned to the young man, who has put in a word.
        go(-2, -8, 180);
        context.waitTicks(10);
        talk("chief-again");
    }

    /** The story goes on with the last page, not before. */
    private void letter() {
        List<String> pages = new ArrayList<>();
        new StoryPlay(context, server, page -> {
            pages.add(at());
            picture(page);
        }).hear("letter");
        if (pages.size() < 7 || pages.indexOf("6:0") != pages.size() - 1) throw new AssertionError("page after page the story is at " + pages);
        context.setScreen(() -> null);
        context.waitTicks(30);
        if (letters() != 1) throw new AssertionError("there are " + letters() + " letters");
        picture("letter-given");
        context.getInput().pressKey(o -> o.keyInventory);
        context.waitTicks(10);
        int[] at = context.computeOnClient(c -> {
            var screen = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) c.gui.screen();
            return screen.getMenu().slots.stream().filter(slot -> ItemMarks.keepsake(slot.getItem()).isPresent()).findFirst()
                    .map(slot -> new int[] {slot.x, slot.y, screen.width, screen.height}).orElseThrow(() -> new AssertionError("the letter is not to be seen"));
        });
        System.out.println("RPG_QUESTVIEW the letter is at " + java.util.Arrays.toString(at));
        picture("letter-inventory");
        context.setScreen(() -> null);
        context.waitTicks(40);
    }

    /** He goes ahead as far as the north gate, on the road. */
    private void farewell() {
        go(0, -8, 180);
        context.waitTicks(40);
        double astray = 0;
        // Where nobody sees him turn up may be beside the road.
        boolean joined = false;
        String path = "";
        for (int z = -14; z >= -52; z -= 6) {
            int at = z;
            for (int i = 0; i < 60 && !server.computeOnServer(s -> NpcModule.scenes().arrived(player(s))) && !past(at - 6); i++) {
                context.waitTicks(4);
                double[] man = plan();
                if (man == null) continue;
                joined |= man[1] < -13 && Math.abs(man[0]) < 1.5;
                if (joined) astray = Math.max(astray, Math.abs(man[0]));
                path += " " + Math.round(man[0]) + "/" + Math.round(man[1]);
            }
            go(0, z, 180);
            picture("farewell");
        }
        System.out.println("RPG_QUESTVIEW he went" + path + ", up to " + astray + " from the middle of the road");
        // He says goodbye as he gets there, which may be over before this looks.
        until("he is at the north gate", 300, () -> manAt(0, -56) && server.computeOnServer(s -> NpcModule.scenes().arrived(player(s))));
        picture("gate");
        // Outside he does not show the way back.
        go(0, -100, 180);
        context.waitTicks(100);
        go(0, -190, 180);
        context.waitTicks(100);
        if (server.computeOnServer(s -> NpcModule.scenes().figure(player(s)).isPresent())) throw new AssertionError("he comes along behind the player");
        // The road is 4 wide.
        if (!joined || astray > 2.5) throw new AssertionError("he does not follow the road");
    }

    /** Where he is in the village's plan. */
    private double[] plan() {
        return server.computeOnServer(s -> NpcModule.scenes().figure(player(s)).map(man -> {
            BlockPos middle = village.column(0, 0), south = village.column(0, 1), east = village.column(1, 0);
            double x = man.getX() - middle.getX() - 0.5, z = man.getZ() - middle.getZ() - 0.5;
            return new double[] {x * (east.getX() - middle.getX()) + z * (east.getZ() - middle.getZ()), x * (south.getX() - middle.getX()) + z * (south.getZ() - middle.getZ())};
        }).orElse(null));
    }

    private boolean past(int z) {
        double[] man = plan();
        return man != null && man[1] < z;
    }

    private int letters() {
        return server.computeOnServer(s -> {
            int found = 0;
            for (ItemStack stack : player(s).getInventory()) if (ItemMarks.keepsake(stack).isPresent()) found++;
            return found;
        });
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

    private void until(String what, int most, BooleanSupplier done) {
        for (int i = 0; i < most; i += 5) {
            if (done.getAsBoolean()) return;
            context.waitTicks(5);
        }
        throw new AssertionError(what + ": not within " + most / 20 + " seconds, at " + at() + ", he is at "
                + server.computeOnServer(s -> NpcModule.scenes().figure(player(s)).map(man -> man.position().toString()).orElse("nowhere")) + " and says " + said());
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
