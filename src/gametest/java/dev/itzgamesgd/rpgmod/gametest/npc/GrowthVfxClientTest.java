package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusScreen;
import dev.itzgamesgd.rpgmod.client.gear.CoreEquipScreen;
import dev.itzgamesgd.rpgmod.client.gear.RuneEquipScreen;
import dev.itzgamesgd.rpgmod.client.gear.RuneScreen;
import dev.itzgamesgd.rpgmod.client.gear.SmithingScreen;
import dev.itzgamesgd.rpgmod.client.gear.forge.ForgeActionButton;
import dev.itzgamesgd.rpgmod.client.gear.forge.ForgeAnimation;
import dev.itzgamesgd.rpgmod.client.gear.forge.ForgeDevConfig;
import dev.itzgamesgd.rpgmod.client.gear.forge.ForgeMode;
import dev.itzgamesgd.rpgmod.client.gear.forge.ForgePieceButton;
import dev.itzgamesgd.rpgmod.client.ui.NoticeHud;
import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.Piece;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

/**
 * Captures the full-screen Rune Forge across all required states (ready, lacking, hover, opening mid-frame,
 * enhance 6-frame sequence, breakthrough 6-frame sequence, max level, E/C/S grade contrast, old fallback screen,
 * small 854x480@scale3 and large 2560x1440 layouts), unchanged RpgScreen panels, rune glows, and world-space growth VFX.
 * Opt-in with {@code -Drpgmod.growthview=true}; optional {@code -Drpgmod.growthview.only_res=small|large} for resolution passes.
 */
public final class GrowthVfxClientTest implements FabricClientGameTest {
    private static final float[] ENHANCE_FRAMES = {0.12F, 0.22F, 0.27F, 0.36F, 0.56F, 0.76F};
    private static final float[] BREAK_FRAMES = {0.16F, 0.34F, 0.48F, 0.62F, 0.76F, 0.90F};

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.growthview")) {
            System.out.println("RPG_GROWTHVIEW_SKIPPED (set -Drpgmod.growthview=true to run)");
            return;
        }
        String onlyRes = System.getProperty("rpgmod.growthview.only_res", "").trim();
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "peaceful");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(6));
            run(server,
                    "time set 6000", "weather clear",
                    "execute as @a run rpgmod class choose swordsman",
                    "rpgmod level set @a 5",
                    "execute at @p run fill ~-8 ~ ~-8 ~8 ~6 ~8 minecraft:air",
                    "execute at @p run fill ~-8 ~-1 ~-8 ~8 ~-1 ~8 minecraft:stone_bricks",
                    "execute as @p at @s run tp @s ~ ~ ~ 0 12");
            context.waitTicks(10);

            if (!onlyRes.isEmpty()) {
                captureResolutionPass(context, server, onlyRes);
                System.out.println("RPG_GROWTHVIEW_COMPLETE");
                return;
            }

            clean(context);

            // Force GUI scale 2 on 1280x720 (640x360 logical) for crisp standard composition.
            context.runOnClient(c -> {
                c.options.guiScale().set(2);
                c.resizeGui();
            });
            context.waitTicks(4);

            // 1. Capture Before (old compact smithing panel via /rpgmod ui smithing old).
            if (wanted("old")) {
                run(server,
                        "execute as @a run rpgmod ui smithing old",
                        "execute as @a run rpgmod smith set 2 1",
                        "execute as @a run rpgmod smith supply",
                        "execute as @a run rpgmod smith open");
                context.waitFor(c -> ForgeDevConfig.current() == ForgeMode.OLD);
                waitSmithing(context);
                context.takeScreenshot("growth-forge-old");
                closeScreen(context);
            }

            // 2. Switch back to default full-screen Rune Forge and capture every scene.
            run(server, "execute as @a run rpgmod ui smithing forge");
            context.waitFor(c -> ForgeDevConfig.current() == ForgeMode.FORGE);
            if (wanted("forge")) captureForgeScenes(context, server);
            if (wanted("swords")) swords(context, server);
            if (wanted("click")) smithByClicking(context, server);
            if (wanted("armor")) armor(context, server);
            if (wanted("cores")) cores(context, server);
            if (wanted("ornaments")) ornaments(context, server);
            // After the others: it is a fight, and in one no core is set.
            if (wanted("hardens")) hardens(context, server);

            // 3. Verify other RpgScreen windows (Status & Rune) are visually untouched + capture rune glows.
            if (wanted("others")) captureOtherScreensAndRuneGlows(context, server);

            // 4. Capture World-space Growth VFX in 3rd-person view.
            if (wanted("world")) captureWorldVfx(context, server);

            System.out.println("RPG_GROWTHVIEW_COMPLETE");
        }
    }

    private static boolean wanted(String part) {
        String parts = System.getProperty("rpgmod.growthview.part", "");
        return parts.isEmpty() || List.of(parts.split(",")).contains(part);
    }

    /** Every sword that can lie on the anvil, turned to all sides, and under the hammer. */
    private static void swords(ClientGameTestContext context, TestDedicatedServerContext server) {
        for (String rune : List.of("", "fire_1", "lightning_1", "wind_1", "ice_1")) {
            server.runOnServer(s -> {
                ServerPlayer player = RpgWorldView.player(s);
                if (rune.isEmpty()) return;
                GearModule.runes().give(player, rune);
                GearModule.runes().wear(player, rune);
            });
            run(server, "execute as @a run rpgmod smith set 4 1", "execute as @a run rpgmod smith supply");
            context.waitTicks(5);
            openForge(context, server);
            String name = "forge-sword-" + (rune.isEmpty() ? "plain" : rune);
            for (float moment : new float[] {0, 2.24F, 6.73F}) {
                context.runOnClient(c -> ((SmithingScreen) c.gui.screen()).setCaptureOverrides(moment, false));
                context.waitTicks(2);
                context.takeScreenshot(name + "-" + Math.round(moment));
            }
            ItemStack weapon = context.computeOnClient(c -> c.player.getMainHandItem().copy());
            context.runOnClient(c -> ((SmithingScreen) c.gui.screen()).animation().freezeForCapture(ForgeAnimation.Phase.ENHANCING,
                    new WeaponState(0, 4, false), new WeaponState(0, 5, false), weapon, weapon, 0.3F));
            context.waitTicks(2);
            context.takeScreenshot(name + "-lies");
            context.runOnClient(c -> ((SmithingScreen) c.gui.screen()).animation().finishOpenImmediately());
            context.runOnClient(c -> c.gui.setScreen(null));
            context.waitTicks(4);
        }
    }

    /** Decision 0097: what a boss leaves behind, as the player reads it, and what two of them look like when they do something. */
    private static void cores(ClientGameTestContext context, TestDedicatedServerContext server) {
        clean(context);
        for (String core : List.of("goblin_horn", "bandit_pauldron", "stone_heart", "broken_stone")) {
            run(server, "rpgmod core give @a " + core);
            context.waitTicks(25);
            context.takeScreenshot("growth-core-" + core);
            clean(context);
        }
        for (String piece : List.of("helmet", "chest", "legs")) run(server, "execute as @a run rpgmod smith armor " + piece + " set 0 2");
        // They are in the inventory, and say what they do (decision 0104).
        context.getInput().pressKey(options -> options.keyInventory);
        context.waitTicks(4);
        context.getInput().setCursorPos(317, 256);
        context.waitTicks(3);
        context.takeScreenshot("growth-core-inventory");
        closeScreen(context);
        setting(context, server);
    }

    /** The stone heart answers a hard blow. */
    private static void hardens(ClientGameTestContext context, TestDedicatedServerContext server) {
        for (String piece : List.of("helmet", "chest", "legs")) run(server, "execute as @a run rpgmod smith armor " + piece + " set 0 2");
        run(server, "rpgmod core forge @a stone_heart", "rpgmod core set @a stone_heart");
        context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        context.waitTicks(10);
        clean(context);
        run(server, "damage @p 12 minecraft:mob_attack");
        context.waitTicks(3);
        context.takeScreenshot("growth-core-stone_heart-hardens");
        context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
    }

    /** Decision 0100: worked at the anvil once and then set in the window behind G, with real clicks, and seen on the body. */
    private static void setting(ClientGameTestContext context, TestDedicatedServerContext server) {
        openForge(context, server);
        click(context, context.computeOnClient(c -> ((SmithingScreen) c.gui.screen()).middleOfCore(Optional.empty())));
        context.waitFor(c -> ((SmithingScreen) c.gui.screen()).shownCore().isPresent());
        click(context, context.computeOnClient(c -> ((SmithingScreen) c.gui.screen()).middleOfCore(Optional.of("stone_heart"))));
        context.waitFor(c -> ((SmithingScreen) c.gui.screen()).shownCore().filter(core -> core.id().equals("stone_heart")).isPresent());
        clean(context);
        context.waitTicks(2);
        context.takeScreenshot("core-forge-poor");
        server.runOnServer(s -> {
            ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
            PlayerProfiles.of(s).update(player.getUUID(), p -> p.addMoney("gold", 600));
            Materials.add(player, "steel", 12);
        });
        // Looking at another one fills the window in again.
        click(context, context.computeOnClient(c -> ((SmithingScreen) c.gui.screen()).middleOfCore(Optional.of("goblin_horn"))));
        context.waitFor(c -> ((SmithingScreen) c.gui.screen()).shownCore().filter(core -> core.id().equals("goblin_horn")).isPresent());
        clean(context);
        context.waitTicks(2);
        context.takeScreenshot("core-forge-free");
        click(context, context.computeOnClient(c -> ((SmithingScreen) c.gui.screen()).middleOfCore(Optional.of("stone_heart"))));
        context.waitFor(c -> ((SmithingScreen) c.gui.screen()).shownCore().filter(core -> core.id().equals("stone_heart")).isPresent());
        clean(context);
        context.waitTicks(2);
        context.takeScreenshot("core-forge-ready");
        for (int guiScale : new int[] {4, 3, 2}) {
            context.runOnClient(c -> {
                c.options.guiScale().set(guiScale);
                c.resizeGui();
            });
            context.waitTicks(3);
            context.takeScreenshot("core-forge-scale-" + guiScale);
        }
        click(context, context.computeOnClient(c -> {
            var button = c.gui.screen().children().stream().filter(ForgeActionButton.class::isInstance).map(ForgeActionButton.class::cast).findFirst().orElseThrow();
            return new int[] {button.getX() + button.getWidth() / 2, button.getY() + button.getHeight() / 2};
        }));
        context.waitFor(c -> ((SmithingScreen) c.gui.screen()).animation().isPlaying());
        context.waitFor(c -> ((SmithingScreen) c.gui.screen()).animation().progress() > 0.27F);
        context.takeScreenshot("core-forge-strike");
        context.waitFor(c -> ((SmithingScreen) c.gui.screen()).animation().progress() > 0.72F);
        context.takeScreenshot("core-forge-done");
        context.waitFor(c -> !((SmithingScreen) c.gui.screen()).animation().isPlaying());
        clean(context);
        context.takeScreenshot("core-forge-after");
        closeScreen(context);

        run(server, "rpgmod core forge @a goblin_horn", "execute as @a run rpgmod ui smithing old", "execute as @a run rpgmod smith open");
        waitSmithing(context);
        click(context, context.computeOnClient(c -> ((SmithingScreen) c.gui.screen()).middleOfCore(Optional.empty())));
        context.waitFor(c -> ((SmithingScreen) c.gui.screen()).shownCore().isPresent());
        clean(context);
        context.waitTicks(2);
        context.takeScreenshot("core-forge-old");
        closeScreen(context);
        run(server, "execute as @a run rpgmod ui smithing forge");
        context.getInput().pressKey(InputConstants.KEY_G);
        context.waitFor(c -> c.gui.screen() instanceof RuneEquipScreen);
        clean(context);
        context.waitTicks(3);
        context.takeScreenshot("core-g-weapon");
        click(context, context.computeOnClient(c -> {
            var place = c.gui.screen().children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast).findFirst().orElseThrow();
            return new int[] {place.getX() + place.getWidth() / 2, place.getY() + place.getHeight() / 2};
        }));
        context.waitFor(c -> c.gui.screen() instanceof CoreEquipScreen);
        for (String core : List.of("bandit_pauldron", "goblin_horn", "stone_heart")) {
            click(context, context.computeOnClient(c -> ((CoreEquipScreen) c.gui.screen()).middleOf(core)));
            context.getInput().setCursorPos(500, 330);
            context.waitTicks(3);
            context.takeScreenshot("core-g-" + core);
        }
        click(context, context.computeOnClient(c -> {
            var buttons = c.gui.screen().children().stream().filter(RpgButton.class::isInstance).map(RpgButton.class::cast).toList();
            var button = buttons.get(buttons.size() - 1);
            return new int[] {button.getX() + button.getWidth() / 2, button.getY() + button.getHeight() / 2};
        }));
        context.waitFor(c -> ItemMarks.bossCore(c.player.getItemBySlot(EquipmentSlot.CHEST)).filter("stone_heart"::equals).isPresent());
        context.getInput().setCursorPos(400, 500);
        context.waitTicks(3);
        context.takeScreenshot("core-g-set");
        run(server, "item replace entity @p hotbar.7 from entity @p armor.head", "item replace entity @p armor.head with air");
        context.waitTicks(30);
        context.runOnClient(c -> c.gui.setScreen(null));
        context.waitTicks(3);
        context.getInput().pressKey(InputConstants.KEY_G);
        context.waitFor(c -> c.gui.screen() instanceof RuneEquipScreen);
        closeScreen(context);
        if (context.computeOnClient(c -> ItemMarks.bossCore(c.player.getItemBySlot(EquipmentSlot.CHEST)).isPresent())) throw new AssertionError("without the helmet the ornament should be gone");
        context.getInput().pressKey(InputConstants.KEY_K);
        context.waitFor(c -> c.gui.screen() instanceof StatusScreen);
        context.waitTicks(4);
        context.takeScreenshot("core-status-rests");
        closeScreen(context);
        run(server, "item replace entity @p armor.head from entity @p hotbar.7", "item replace entity @p hotbar.7 with air");
        context.waitTicks(25);
    }

    /** Every ornament on the body, from before and behind. */
    private static void ornaments(ClientGameTestContext context, TestDedicatedServerContext server) {
        for (String piece : List.of("helmet", "chest", "legs")) run(server, "execute as @a run rpgmod smith armor " + piece + " set 0 2");
        context.runOnClient(c -> c.options.fov().set(40));
        for (String core : List.of("goblin_horn", "bandit_pauldron", "stone_heart", "broken_stone")) {
            run(server, "rpgmod core forge @a " + core, "rpgmod core set @a " + core);
            context.waitFor(c -> ItemMarks.bossCore(c.player.getItemBySlot(EquipmentSlot.CHEST)).filter(core::equals).isPresent());
            for (CameraType camera : List.of(CameraType.THIRD_PERSON_FRONT, CameraType.THIRD_PERSON_BACK)) {
                for (int turn : new int[] {0, camera == CameraType.THIRD_PERSON_FRONT ? -32 : 32}) {
                    context.runOnClient(c -> {
                        c.options.setCameraType(camera);
                        c.player.setYRot(turn);
                        c.player.setYBodyRot(0);
                        c.player.yBodyRotO = 0;
                        c.player.setXRot(5);
                    });
                    clean(context);
                    context.waitTicks(2);
                    context.takeScreenshot("core-worn-" + core + (camera == CameraType.THIRD_PERSON_FRONT ? "-front" : "-back") + (turn == 0 ? "" : "-turned"));
                }
            }
        }
        context.runOnClient(c -> {
            c.options.fov().set(70);
            c.player.setYRot(0);
            c.options.setCameraType(CameraType.FIRST_PERSON);
        });
    }

    private static void click(ClientGameTestContext context, int[] at) {
        double scale = context.computeOnClient(c -> (double) c.getWindow().getGuiScale());
        context.getInput().setCursorPos((at[0] + 0.5) * scale, (at[1] + 0.5) * scale);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(1);
    }

    /** Toasts and cards would cover what is to be seen, and so would the tooltip of whatever the mouse is over. */
    private static void clean(ClientGameTestContext context) {
        context.getInput().setCursorPos(2, 2);
        context.runOnClient(c -> {
            c.gui.toastManager().clear();
            NoticeHud.INSTANCE.show(Optional.empty());
        });
        context.waitTicks(1);
    }

    private static void captureResolutionPass(ClientGameTestContext context, TestDedicatedServerContext server, String mode) {
        int guiScale = 3;
        context.runOnClient(c -> {
            ForgeDevConfig.set(ForgeMode.FORGE);
            c.options.guiScale().set(guiScale);
            c.resizeGui();
        });
        context.waitTicks(4);
        run(server,
                "execute as @a run rpgmod smith set 4 1",
                "execute as @a run rpgmod smith supply",
                "execute as @a run rpgmod smith open");
        waitSmithing(context);
        context.runOnClient(c -> {
            SmithingScreen s = (SmithingScreen) c.gui.screen();
            s.animation().finishOpenImmediately();
            s.setCaptureOverrides(2.4F, false);
        });
        context.waitTicks(3);
        context.takeScreenshot("small".equals(mode) ? "growth-forge-res-small-854x480" : "growth-forge-res-large-2560x1440");
        // The step with the most to say: three costs and a new technique. None of them may be left out.
        closeScreen(context);
        run(server, "execute as @a run rpgmod smith set 9 1", "execute as @a run rpgmod smith supply", "execute as @a run rpgmod smith open");
        waitSmithing(context);
        context.runOnClient(c -> ((SmithingScreen) c.gui.screen()).animation().finishOpenImmediately());
        context.waitTicks(3);
        context.takeScreenshot("growth-forge-res-" + mode + "-most");
        closeScreen(context);
        run(server, "execute as @a run rpgmod smith set 10 1", "execute as @a run rpgmod smith supply", "execute as @a run rpgmod smith open");
        waitSmithing(context);
        context.runOnClient(c -> ((SmithingScreen) c.gui.screen()).animation().finishOpenImmediately());
        context.waitTicks(3);
        context.takeScreenshot("growth-forge-res-" + mode + "-break");
        closeScreen(context);
        run(server, "execute as @a run rpgmod smith set 0 2", "execute as @a run rpgmod smith armor chest set 9 2", "execute as @a run rpgmod smith armor chest supply");
        openForge(context, server);
        context.takeScreenshot("growth-forge-res-" + mode + "-pieces");
        choose(context, Piece.CHEST);
        context.takeScreenshot("growth-forge-res-" + mode + "-armor");
        closeScreen(context);
    }

    private static void captureForgeScenes(ClientGameTestContext context, TestDedicatedServerContext server) {
        // Scene 1: Lacking materials (E grade +2, 0 gold & 0 scrap).
        server.runOnServer(s -> {
            var p = RpgWorldView.player(s);
            PlayerProfiles.of(s).update(p.getUUID(), prof -> prof.withMoney("gold", 0));
            Materials.take(p, "iron_scrap", Materials.count(p, "iron_scrap"));
        });
        run(server, "execute as @a run rpgmod smith set 2 1", "execute as @a run rpgmod smith open");
        waitSmithing(context);
        context.runOnClient(c -> {
            SmithingScreen s = (SmithingScreen) c.gui.screen();
            s.animation().finishOpenImmediately();
            s.setCaptureOverrides(1.2F, false);
        });
        context.waitTicks(3);
        context.takeScreenshot("growth-forge-01-lacking");

        // Scene 2: Ready (materials & gold sufficient, E grade +4).
        run(server, "execute as @a run rpgmod smith set 4 1", "execute as @a run rpgmod smith supply", "execute as @a run rpgmod smith open");
        waitSmithing(context);
        context.runOnClient(c -> {
            SmithingScreen s = (SmithingScreen) c.gui.screen();
            s.animation().finishOpenImmediately();
            s.setCaptureOverrides(1.8F, false);
        });
        context.waitTicks(3);
        context.takeScreenshot("growth-forge-02-ready");

        // Scene 3: Button hovered.
        context.runOnClient(c -> ((SmithingScreen) c.gui.screen()).setCaptureOverrides(2.4F, true));
        context.waitTicks(3);
        context.takeScreenshot("growth-forge-03-hover");

        // Scene 4: Mid-opening transition (R5: panels sliding in + magic circle drawing + weapon settling).
        context.runOnClient(c -> {
            SmithingScreen s = (SmithingScreen) c.gui.screen();
            s.setCaptureOverrides(0.32F, false);
            s.animation().freezeOpenForCapture(0.52F);
        });
        context.waitTicks(3);
        context.takeScreenshot("growth-forge-04-open-mid");

        // Verify click-to-skip works during opening transition too.
        context.runOnClient(c -> ((SmithingScreen) c.gui.screen()).animation().resetOpen());
        context.waitTicks(1);
        clickStageCenter(context);
        context.waitTicks(2);
        clean(context);
        boolean stillOpening = context.computeOnClient(c -> ((SmithingScreen) c.gui.screen()).animation().isOpening());
        if (stillOpening) throw new AssertionError("clicking should skip open transition immediately");

        // Scene 5: Enhance animation (+4 -> +5) — 6 deterministic frames for 4-step strip & GIF.
        ItemStack eWeapon = context.computeOnClient(c -> c.player.getMainHandItem().copy());
        for (int f = 0; f < ENHANCE_FRAMES.length; f++) {
            float p = ENHANCE_FRAMES[f];
            context.runOnClient(c -> {
                SmithingScreen s = (SmithingScreen) c.gui.screen();
                s.setCaptureOverrides(3.0F + p * 1.95F, false);
                s.animation().freezeForCapture(ForgeAnimation.Phase.ENHANCING,
                        new WeaponState(0, 4, false), new WeaponState(0, 5, false), eWeapon, eWeapon, p);
            });
            context.waitTicks(2);
            context.takeScreenshot("growth-forge-05-enhance-f" + f);
        }

        // Verify click-to-skip finishes enhance animation immediately.
        context.runOnClient(c -> {
            SmithingScreen s = (SmithingScreen) c.gui.screen();
            s.animation().startEnhance(new WeaponState(0, 4, false), new WeaponState(0, 5, false), eWeapon, eWeapon);
        });
        context.waitTicks(1);
        clickStageCenter(context);
        context.waitTicks(2);
        clean(context);
        boolean stillPlaying = context.computeOnClient(c -> ((SmithingScreen) c.gui.screen()).animation().isPlaying());
        if (stillPlaying) throw new AssertionError("clicking stage should skip enhance animation immediately");

        // Scene 6: Breakthrough animation (E +10 -> D +0) — 6 deterministic frames for 4-step strip & GIF.
        server.runOnServer(s -> QuestSkips.to(RpgWorldView.player(s), "spreading_stones", 0));
        run(server, "execute as @a run rpgmod smith set 10 1", "execute as @a run rpgmod smith supply", "execute as @a run rpgmod smith open");
        waitSmithing(context);
        context.runOnClient(c -> {
            SmithingScreen s = (SmithingScreen) c.gui.screen();
            s.animation().finishOpenImmediately();
            s.setCaptureOverrides(2.0F, false);
        });
        context.waitTicks(2);
        context.takeScreenshot("growth-forge-06-break-ready");

        ItemStack dWeapon = eWeapon.copy();
        dWeapon.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(1.0F), List.of(), List.of(), List.of()));
        for (int f = 0; f < BREAK_FRAMES.length; f++) {
            float p = BREAK_FRAMES[f];
            context.runOnClient(c -> {
                SmithingScreen s = (SmithingScreen) c.gui.screen();
                s.setCaptureOverrides(5.0F + p * 2.55F, false);
                s.animation().freezeForCapture(ForgeAnimation.Phase.BREAKTHROUGH,
                        new WeaponState(0, 10, false), new WeaponState(1, 0, false), eWeapon, dWeapon, p);
            });
            context.waitTicks(2);
            context.takeScreenshot("growth-forge-07-breakthrough-f" + f);
        }

        // Scene 7: Max level reached (D +10 finished).
        run(server, "execute as @a run rpgmod smith set 10 2", "execute as @a run rpgmod smith open");
        waitSmithing(context);
        context.runOnClient(c -> {
            SmithingScreen s = (SmithingScreen) c.gui.screen();
            s.animation().finishOpenImmediately();
            s.animation().finishImmediately();
            s.setCaptureOverrides(4.2F, false);
        });
        context.waitTicks(3);
        context.takeScreenshot("growth-forge-08-max");

        // Scene 8: Grade richness progression (E vs C vs S).
        captureGradePreview(context, eWeapon, 0, 2, 16.0, 19.0, "견습 철검", "growth-forge-09-grade-e");
        captureGradePreview(context, dWeapon, 2, 6, 38.0, 44.0, "청강 장검", "growth-forge-10-grade-c");
        captureGradePreview(context, dWeapon, 5, 9, 86.0, 102.0, "태양의 대검", "growth-forge-11-grade-s");
        closeScreen(context);
    }

    private static void captureGradePreview(ClientGameTestContext context, ItemStack baseWeapon, int tier, int level,
                                            double atk, double nextAtk, String label, String shotName) {
        context.runOnClient(c -> {
            ItemStack w = baseWeapon.copy();
            w.set(DataComponents.CUSTOM_NAME, Component.literal(label).withStyle(st -> st.withItalic(false)));
            SmithingView view = new SmithingView(Piece.WEAPON, List.of(), w, Optional.empty(), new WeaponState(tier, level, false), 10, atk, nextAtk,
                    Optional.empty(), List.of(), true, Component.translatable("screen.rpgmod.smithing.never_fails"), List.of(), Optional.empty());
            SmithingScreen preview = new SmithingScreen(GearModule.smithingWindow().type(), view);
            preview.animation().finishOpenImmediately();
            preview.setCaptureOverrides(2.2F, false);
            c.gui.setScreen(preview);
        });
        context.waitTicks(3);
        context.takeScreenshot(shotName);
    }

    /** Nothing is set by hand here: the button is clicked, the server smiths, and the window shows it on its own. */
    private static void smithByClicking(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runOnServer(s -> QuestSkips.to(RpgWorldView.player(s), "spreading_stones", 0));
        clickButton(context, server, 4, ForgeAnimation.Phase.ENHANCING, new WeaponState(0, 5, false), "growth-forge-12-clicked-enhance");
        clickButton(context, server, 10, ForgeAnimation.Phase.BREAKTHROUGH, new WeaponState(1, 0, false), "growth-forge-13-clicked-breakthrough");
    }

    private static void clickButton(ClientGameTestContext context, TestDedicatedServerContext server, int level,
                                    ForgeAnimation.Phase expected, WeaponState after, String shotName) {
        run(server, "execute as @a run rpgmod smith set " + level + " 1", "execute as @a run rpgmod smith supply");
        openForge(context, server);
        pressButton(context, expected, after, shotName);
        closeScreen(context);
    }

    private static void openForge(ClientGameTestContext context, TestDedicatedServerContext server) {
        run(server, "execute as @a run rpgmod smith open");
        waitSmithing(context);
        clean(context);
        context.runOnClient(c -> ((SmithingScreen) c.gui.screen()).animation().finishOpenImmediately());
        context.waitTicks(2);
    }

    private static void pressButton(ClientGameTestContext context, ForgeAnimation.Phase expected, WeaponState after, String shotName) {
        double[] button = context.computeOnClient(c -> {
            var widget = c.gui.screen().children().stream().filter(ForgeActionButton.class::isInstance)
                    .map(ForgeActionButton.class::cast).findFirst().orElseThrow();
            double scale = c.getWindow().getGuiScale();
            return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
        });
        context.getInput().setCursorPos(button[0], button[1]);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitFor(c -> ((SmithingScreen) c.gui.screen()).animation().phase() == expected);
        WeaponState shown = context.computeOnClient(c -> ((SmithingScreen) c.gui.screen()).animation().toState());
        clean(context);
        if (Boolean.getBoolean("rpgmod.growthview.film")) film(context, shotName);
        context.waitFor(c -> !((SmithingScreen) c.gui.screen()).animation().isPlaying());
        if (!shown.equals(after)) throw new AssertionError("after the click the window shows " + shown + " instead of " + after);
        context.waitTicks(3);
        context.takeScreenshot(shotName);
    }

    /** Clicks the small picture of a piece, as a player would, and waits until it lies on the anvil. */
    private static void choose(ClientGameTestContext context, Piece piece) {
        double[] at = context.computeOnClient(c -> {
            var buttons = c.gui.screen().children().stream().filter(ForgePieceButton.class::isInstance).map(ForgePieceButton.class::cast).toList();
            if (buttons.size() < Piece.values().length) throw new AssertionError("there should be a button for every piece, there are " + buttons.size());
            var widget = buttons.get(piece.ordinal());
            double scale = c.getWindow().getGuiScale();
            return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitFor(c -> c.gui.screen() instanceof SmithingScreen s && s.shownPiece() == piece);
        clean(context);
        context.waitTicks(2);
    }

    /** Decision 0096: the armor waits for the weapon, and then each piece is smithed with real clicks. */
    private static void armor(ClientGameTestContext context, TestDedicatedServerContext server) {
        run(server, "execute as @a run rpgmod smith set 7 1", "execute as @a run rpgmod smith armor chest set 0");
        openForge(context, server);
        context.takeScreenshot("growth-armor-01-pieces");
        choose(context, Piece.CHEST);
        context.takeScreenshot("growth-armor-02-locked");
        closeScreen(context);
        run(server, "execute as @a run rpgmod smith set 0 2", "execute as @a run rpgmod smith armor helmet set 2",
                "execute as @a run rpgmod smith armor helmet supply", "execute as @a run rpgmod smith armor chest set 10",
                "execute as @a run rpgmod smith armor chest supply", "execute as @a run rpgmod smith armor legs set 5 2");
        openForge(context, server);
        choose(context, Piece.HELMET);
        context.takeScreenshot("growth-armor-03-helmet");
        pressButton(context, ForgeAnimation.Phase.ENHANCING, new WeaponState(0, 3, false), "growth-armor-04-helmet-done");
        choose(context, Piece.CHEST);
        context.takeScreenshot("growth-armor-05-chest");
        pressButton(context, ForgeAnimation.Phase.BREAKTHROUGH, new WeaponState(1, 0, false), "growth-armor-06-chest-done");
        choose(context, Piece.LEGS);
        context.takeScreenshot("growth-armor-07-legs");
        for (Piece piece : List.of(Piece.HELMET, Piece.CHEST, Piece.LEGS)) {
            choose(context, piece);
            for (float p : new float[] {0.24F, 0.30F}) moment(context, ForgeAnimation.Phase.ENHANCING, p, "growth-armor-08-" + piece.getSerializedName() + "-strike-" + Math.round(p * 100));
            moment(context, ForgeAnimation.Phase.BREAKTHROUGH, 0.62F, "growth-armor-09-" + piece.getSerializedName() + "-light");
            context.runOnClient(c -> ((SmithingScreen) c.gui.screen()).animation().finishImmediately());
        }
        closeScreen(context);
        context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        context.waitTicks(10);
        context.takeScreenshot("growth-armor-10-worn");
        context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
        context.getInput().pressKey(InputConstants.KEY_K);
        context.waitFor(c -> c.gui.screen() instanceof StatusScreen);
        context.waitTicks(4);
        context.takeScreenshot("growth-armor-11-status");
        closeScreen(context);
    }

    private static void moment(ClientGameTestContext context, ForgeAnimation.Phase phase, float p, String name) {
        context.runOnClient(c -> {
            SmithingScreen s = (SmithingScreen) c.gui.screen();
            ItemStack item = s.shownItem();
            s.setCaptureOverrides(3.0F + p * 1.95F, false);
            s.animation().freezeForCapture(phase, new WeaponState(0, 4, false), phase == ForgeAnimation.Phase.ENHANCING ? new WeaponState(0, 5, false) : new WeaponState(1, 0, false), item, item, p);
        });
        context.waitTicks(2);
        context.takeScreenshot(name);
    }

    /** Every moment of the motion that is playing, for a moving picture of it. */
    private static void film(ClientGameTestContext context, String name) {
        float seconds = context.computeOnClient(c -> ((SmithingScreen) c.gui.screen()).animation().phase()) == ForgeAnimation.Phase.ENHANCING ? 1.95F : 2.55F;
        int frames = Math.round(seconds * 14);
        ForgeAnimation.Phase phase = context.computeOnClient(c -> ((SmithingScreen) c.gui.screen()).animation().phase());
        for (int i = 0; i <= frames; i++) {
            float p = Math.min(0.999F, i / (float) frames);
            context.runOnClient(c -> {
                SmithingScreen s = (SmithingScreen) c.gui.screen();
                ForgeAnimation a = s.animation();
                s.setCaptureOverrides(10.0F + p * seconds, false);
                a.freezeForCapture(phase, a.fromState(), a.toState(), a.fromWeapon(), a.toWeapon(), p);
            });
            context.waitTicks(1);
            context.takeScreenshot("film-" + name + "-" + (100 + i));
        }
        context.runOnClient(c -> ((SmithingScreen) c.gui.screen()).animation().finishImmediately());
    }

    private static void clickStageCenter(ClientGameTestContext context) {
        double[] center = context.computeOnClient(c -> {
            double scale = c.getWindow().getGuiScale();
            return new double[] {c.gui.screen().width * 0.5 * scale, c.gui.screen().height * 0.45 * scale};
        });
        context.getInput().setCursorPos(center[0], center[1]);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
    }

    private static void captureOtherScreensAndRuneGlows(ClientGameTestContext context, TestDedicatedServerContext server) {
        // Nobody merges runes or puts one on in the middle of a fight, and there may have been one just now.
        context.waitTicks(130);
        run(server,
                "execute as @a run rpgmod smith set 0 2",
                "rpgmod rune clear @a",
                "rpgmod rune give @a fire_1",
                "rpgmod rune give @a fire_1",
                "rpgmod rune give @a fire_1",
                "rpgmod rune give @a lightning_1");
        context.waitTicks(5);

        // Verify StatusScreen (uses RpgScreen frame) is unchanged.
        context.getInput().pressKey(InputConstants.KEY_K);
        context.waitFor(c -> c.gui.screen() instanceof StatusScreen);
        context.waitTicks(4);
        context.takeScreenshot("growth-other-status");

        // Rune Combine window (also verifies RpgScreen frame unchanged + combine glow).
        ScreenClicks.click(context, "룬");
        context.waitFor(c -> c.gui.screen() instanceof RuneScreen);
        context.waitTicks(4);
        context.takeScreenshot("growth-other-rune");
        ScreenClicks.rune(context, "fire_1");
        context.waitTicks(2);
        ScreenClicks.click(context, "합성");
        context.waitTicks(2);
        ScreenClicks.click(context, "한 번 더");
        context.waitTicks(3);
        clean(context);
        context.takeScreenshot("growth-rune-combine-glow");
        closeScreen(context);

        // Rune Equip Window glow moment.
        context.getInput().pressKey(InputConstants.KEY_1);
        context.waitTicks(4);
        context.getInput().pressKey(InputConstants.KEY_G);
        context.waitFor(c -> c.gui.screen() instanceof RuneEquipScreen);
        context.waitTicks(4);
        ScreenClicks.rune(context, "fire_1");
        context.waitTicks(3);
        ScreenClicks.click(context, "장착");
        // The window makes room for what happens now (decision 0104).
        context.waitFor(c -> c.gui.screen() == null);
        for (int moment = 0; moment < 6; moment++) {
            context.waitTicks(6);
            context.takeScreenshot("growth-rune-equip-" + moment);
        }
    }

    private static void captureWorldVfx(ClientGameTestContext context, TestDedicatedServerContext server) {
        // With the story over nobody comes to talk, and high above everything nothing stands before the camera.
        server.runOnServer(s -> QuestSkips.over(RpgWorldView.player(s)));
        context.waitTicks(20);
        run(server,
                "execute at @p run fill ~-12 ~60 ~-12 ~12 ~60 ~12 minecraft:polished_andesite",
                "execute as @p at @s run tp @s ~ ~61 ~ 0 0");
        context.waitTicks(40);
        context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        context.waitTicks(6);
        for (String[] item : new String[][] {
                {"enhance_spark", "growth-world-enhance"},
                {"breakthrough_ring", "growth-world-breakthrough"},
                {"rune_infuse_fire", "growth-world-rune-fire"},
                {"rune_infuse_lightning", "growth-world-rune-lightning"},
                {"rune_infuse_wind", "growth-world-rune-wind"},
                {"rune_infuse_ice", "growth-world-rune-ice"},
                {"level_up", "growth-world-level-up"}
        }) {
            clean(context);
            run(server, "execute as @a run rpgmod vfx growth " + item[0]);
            // It lasts about a second: how it begins, stands and goes.
            for (int frame = 0; frame < 3; frame++) {
                context.waitTicks(frame == 0 ? 4 : 6);
                context.takeScreenshot(item[1] + "-" + frame);
            }
            context.waitTicks(20);
        }
        context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
    }

    private static void waitSmithing(ClientGameTestContext context) {
        context.waitFor(c -> c.gui.screen() instanceof SmithingScreen);
        context.waitTicks(4);
        clean(context);
    }

    private static void closeScreen(ClientGameTestContext context) {
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitFor(c -> c.gui.screen() == null);
        context.waitTicks(4);
    }

    private static void run(TestDedicatedServerContext server, String... commands) {
        server.runOnServer(s -> {
            for (String command : commands) RpgWorldView.command(s, command);
        });
    }
}
