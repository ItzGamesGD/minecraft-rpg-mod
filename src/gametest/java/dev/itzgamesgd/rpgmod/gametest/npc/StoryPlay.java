package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.dungeon.DungeonGate;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What the picture tests that play the story share: where in it the player is, the young man, and a talk from its first page to its last. */
final class StoryPlay {
    private static final int PAGES = 20;
    /** Nanoseconds in which a new page takes no answer yet. */
    private static final long QUICK = 500_000_000;

    private final ClientGameTestContext context;
    private final TestDedicatedServerContext server;
    private final Consumer<String> picture;

    /** @param picture takes one with this name */
    StoryPlay(ClientGameTestContext context, TestDedicatedServerContext server, Consumer<String> picture) {
        this.context = context;
        this.server = server;
        this.picture = picture;
    }

    /** The quest the player is at and what its stage is called, as in {@code merchant_road.ride}. Nothing once all is over. */
    String stage() {
        return server.computeOnServer(s -> QuestModule.quests().current(RpgWorldView.player(s)).map(now -> now.stage().text().substring("quest.rpgmod.".length())).orElse(""));
    }

    /** All they have to say, with a picture of every page. Where they ask something the first answer is the player's. Leaves the last page open. */
    void hear(String who) {
        context.waitFor(c -> c.gui.screen() instanceof DialogueScreen, 400);
        for (int page = 1; page <= PAGES; page++) {
            context.waitTicks(60);
            picture.accept(who + "-" + page);
            List<String> on = on();
            if (on.isEmpty()) return;
            Component before = page();
            long turned = System.nanoTime();
            ScreenClicks.click(context, on.getFirst());
            context.waitFor(c -> c.gui.screen() instanceof DialogueScreen talk && !talk.words().equals(before), 40);
            if (on().size() < 2) continue;
            // Whoever clicks on without looking has not answered yet. On a slow computer it is no quick click any more.
            Component asked = page();
            if (System.nanoTime() - turned > QUICK / 2) continue;
            ScreenClicks.click(context, on().getFirst());
            boolean quick = System.nanoTime() - turned < QUICK;
            context.waitTicks(4);
            if (quick && !page().equals(asked)) throw new AssertionError("a click too quick answers " + asked.getString());
        }
        throw new AssertionError(who + " never comes to an end");
    }

    private Component page() {
        return context.computeOnClient(c -> ((DialogueScreen) c.gui.screen()).words());
    }

    /** What leads to the next page: the button for it, or the answers. */
    private List<String> on() {
        return context.computeOnClient(c -> c.gui.screen().children().stream().filter(RpgButton.class::isInstance).map(button -> ((RpgButton) button).getMessage())
                .filter(text -> text.getContents() instanceof TranslatableContents says && (says.getKey().equals("dialogue.rpgmod.next") || says.getKey().startsWith("answer.rpgmod.")))
                .map(Component::getString).toList());
    }

    void close() {
        context.setScreen(() -> null);
        context.waitTicks(10);
    }

    /** The young man, or whoever else of the story is around. */
    private static Mannequin man(ServerPlayer player) {
        return NpcModule.scenes().figure(player).orElse(null);
    }

    /** Him as he is there now, from that far. */
    void look(String name, double far) {
        await();
        beside(far);
        picture.accept(name);
    }

    private void await() {
        until("he is there", 600, () -> server.computeOnServer(s -> man(RpgWorldView.player(s)) != null));
    }

    /** Goes up to him and talks with him, up to his last page. */
    void talkToHim(String name) {
        await();
        for (int i = 0; i < 10 && context.computeOnClient(c -> c.gui.screen() == null); i++) {
            beside(2);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitTicks(20);
        }
        // Above his head it no longer says that he waits for an answer.
        String called = server.computeOnServer(s -> ((TranslatableContents) man(RpgWorldView.player(s)).getCustomName().getContents()).getKey());
        if (called.equals("npc.rpgmod.asks")) throw new AssertionError("he still calls for an answer while they talk");
        if (server.computeOnServer(s -> man(RpgWorldView.player(s)).isUsingItem())) throw new AssertionError("he hides behind his shield while they talk");
        hear(name);
    }

    /** Stands that far from him, on the side the player is on, and looks at him. */
    void beside(double far) {
        float[] look = server.computeOnServer(s -> {
            ServerPlayer player = RpgWorldView.player(s);
            Mannequin man = man(player);
            if (man == null) return null;
            Vec3 off = player.position().subtract(man.position()).multiply(1, 0, 1);
            Vec3 to = (off.length() < 0.1 ? new Vec3(0, 0, 1) : off.normalize()).scale(far);
            // Inside a gate one would see nothing but its violet light.
            for (int turn = 0; turn < 8 && inGate(player.level(), man.position().add(to)); turn++) to = to.yRot(Mth.PI / 4);
            Vec3 at = man.position().add(to);
            BlockPos column = BlockPos.containing(at);
            int y = player.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
            float yaw = (float) Math.toDegrees(Math.atan2(at.x - man.getX(), man.getZ() - at.z));
            // Under a roof or on another ledge: from where the player is.
            if (Math.abs(y - man.getY()) <= 1) player.teleportTo(player.level(), at.x, y, at.z, Set.of(), yaw, 10, true);
            return new float[] {(float) Math.toDegrees(Math.atan2(player.getX() - man.getX(), man.getZ() - player.getZ()))};
        });
        context.waitTicks(3);
        if (look == null) return;
        context.runOnClient(c -> {
            c.player.setYRot(look[0]);
            c.player.setXRot(10);
        });
        context.waitTicks(2);
    }

    private static boolean inGate(ServerLevel level, Vec3 at) {
        return level.getEntities((Entity) null, new AABB(at, at).inflate(1.5), part -> DungeonGate.idOf(part).isPresent()).stream().findAny().isPresent();
    }

    /** What is said over somebody's head to this player now, by its key. */
    String said() {
        return server.computeOnServer(s -> NpcModule.townsfolk().words(RpgWorldView.player(s))
                .map(words -> words.getContents() instanceof TranslatableContents says ? says.getKey() : words.getString()).orElse(""));
    }

    /** Lets whoever is there say all they have to, with a picture of every line, until the story is at that stage. Nothing happens to the player meanwhile. */
    void listen(String who, String until, int most) {
        String last = "";
        server.runOnServer(s -> RpgWorldView.player(s).getAbilities().invulnerable = true);
        for (int i = 0; i < most && !stage().equals(until); i += 5) {
            String now = said();
            if (!now.isEmpty() && !now.equals(last)) {
                last = now;
                beside(3);
                context.waitTicks(12);
                picture.accept(who + "-says");
            }
            context.waitTicks(5);
        }
        if (!stage().equals(until)) throw new AssertionError(who + " never came to an end: at " + stage() + ", last said " + last);
        server.runOnServer(s -> RpgWorldView.player(s).getAbilities().invulnerable = false);
    }

    private void until(String what, int most, BooleanSupplier done) {
        for (int i = 0; i < most; i += 5) {
            if (done.getAsBoolean()) return;
            context.waitTicks(5);
        }
        throw new AssertionError(what + ": not within " + most / 20 + " seconds, at " + stage());
    }
}
