package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusScreen;
import dev.itzgamesgd.rpgmod.client.sound.MusicPlayer;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.Musics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.GameType;

/**
 * Decision 0083: which music is heard where, and that the game's own makes room for it; that a jingle comes with its
 * notice, and what a button sounds like. Opt-in with {@code -Drpgmod.soundview=true}. Without a sound card the game
 * plays nothing at all: there, set {@code ALSOFT_DRIVERS} to {@code null}, or to {@code wave} to get a file with
 * everything one would hear.
 */
public final class SoundViewClientTest implements FabricClientGameTest {
    private ClientGameTestContext context;
    private TestDedicatedServerContext server;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.soundview")) {
            System.out.println("RPG_SOUNDVIEW_SKIPPED (set -Drpgmod.soundview=true to run)");
            return;
        }
        this.context = context;
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal"); TestDedicatedServerConnection connection = started.connect()) {
            server = started;
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(4));
            RpgWorldView.listen(context);
            server.runOnServer(s -> {
                RpgWorldView.command(s, "execute as @a run rpgmod class choose swordsman");
                RpgWorldView.player(s).setGameMode(GameType.CREATIVE);
            });
            RegionLayout layout = server.computeOnServer(s -> RpgWorld.layout(s).orElseThrow());
            jingles();
            button();

            context.runOnClient(c -> c.getMusicManager().startPlaying(Musics.GAME));
            context.waitTicks(100);
            if (!context.computeOnClient(c -> c.getMusicManager().isPlayingMusic(Musics.GAME))) throw new AssertionError("nothing can be heard here at all");
            hears("on the way", null);
            go(layout, "forest_village", 0);
            hears("in the village", "music.village");
            if (context.computeOnClient(c -> c.getMusicManager().isPlayingMusic(Musics.GAME))) throw new AssertionError("the game's own music should be over");
            context.waitTicks(200);
            go(layout, "forest_town", 0);
            hears("in the kingdom", "music.kingdom");
            context.waitTicks(200);
            go(layout, "forest_town", 300);
            hears("outside", null);

            server.runOnServer(s -> {
                // It fights nobody who cannot be hurt.
                RpgWorldView.player(s).setGameMode(GameType.SURVIVAL);
                RpgWorldView.command(s, "effect give @a minecraft:resistance infinite 4 true");
                RpgWorldView.command(s, "execute at @p run summon rpgmod:goblin_leader ~ ~ ~6");
            });
            hears("before a boss", "music.boss");
            context.waitTicks(200);
            // Out of the place's music and back within its pause: not from the start again.
            server.runOnServer(s -> RpgWorldView.command(s, "kill @e[type=rpgmod:goblin_leader]"));
            hears("after the fight", null);
            go(layout, "forest_town", 0);
            context.waitTicks(100);
            if (heard().isPresent()) throw new AssertionError("the kingdom's music has only just been heard");
            System.out.println("RPG_SOUNDVIEW_COMPLETE");
        }
    }

    /** Each comes with its notice, once, and the second waits as its notice does. */
    private void jingles() {
        server.runOnServer(s -> {
            Notices.large(RpgWorldView.player(s), Notice.Look.DONE, 40, RpgSounds.DONE, Component.literal("퀘스트 완료"));
            Notices.large(RpgWorldView.player(s), Notice.Look.LEVEL, 40, RpgSounds.LEVEL_UP, Component.literal("레벨 업"));
        });
        Identifier done = RpgIds.id(RpgSounds.DONE.path());
        Identifier level = RpgIds.id(RpgSounds.LEVEL_UP.path());
        for (int i = 0; i < 300 && RpgWorldView.heard(context, done) == 0; i++) context.waitTick();
        if (RpgWorldView.heard(context, level) > 0) throw new AssertionError("both jingles at once");
        for (int i = 0; i < 300 && RpgWorldView.heard(context, level) == 0; i++) context.waitTick();
        context.waitTicks(40);
        System.out.println("RPG_SOUNDVIEW jingles: " + RpgWorldView.heard(context, done) + " and " + RpgWorldView.heard(context, level));
        if (RpgWorldView.heard(context, done) != 1 || RpgWorldView.heard(context, level) != 1) throw new AssertionError("each jingle should be heard once");
    }

    private void button() {
        context.getInput().pressKey(InputConstants.KEY_K);
        context.waitFor(c -> c.gui.screen() instanceof StatusScreen);
        ScreenClicks.click(context, "스탯");
        int own = RpgWorldView.heard(context, RpgIds.id(RpgSounds.CLICK.path()));
        int game = RpgWorldView.heard(context, SoundEvents.UI_BUTTON_CLICK.value().location());
        System.out.println("RPG_SOUNDVIEW a button: " + own + " of ours, " + game + " of the game");
        if (own != 1 || game != 0) throw new AssertionError("a button of the mod should be heard once, as one of the mod");
        context.getInput().pressKey(InputConstants.KEY_K);
        context.waitFor(c -> c.gui.screen() == null);
    }

    /** Into the middle of a place, or so far beside it. */
    private void go(RegionLayout layout, String place, int beside) {
        RegionLayout.Point at = layout.places().stream().filter(p -> p.id().equals(place)).findFirst().map(layout::centerOf).orElseThrow();
        server.runOnServer(s -> {
            ServerPlayer player = RpgWorldView.player(s);
            BlockPos column = new BlockPos(at.blockX() + beside, 0, at.blockZ());
            player.level().getChunk(column.getX() >> 4, column.getZ() >> 4);
            RpgWorldView.command(s, "execute positioned " + column.getX() + " 0 " + column.getZ() + " positioned over motion_blocking run tp @p ~ ~ ~");
        });
    }

    private Optional<String> heard() {
        return context.computeOnClient(c -> MusicPlayer.heard().map(sound -> sound.equals(RpgIds.id(sound.getPath())) ? sound.getPath() : sound.toString()));
    }

    /** Before long, and still five seconds later. */
    private void hears(String where, String music) {
        // The server may first have land to make.
        for (int i = 0; i < 1200 && !heard().equals(Optional.ofNullable(music)); i++) context.waitTick();
        context.waitTicks(100);
        System.out.println("RPG_SOUNDVIEW " + where + ": " + heard().orElse("nothing of ours"));
        if (!heard().equals(Optional.ofNullable(music))) throw new AssertionError(where + " should be heard " + music + ", is " + heard());
    }
}
