package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusScreen;
import dev.itzgamesgd.rpgmod.client.gear.RuneEquipScreen;
import dev.itzgamesgd.rpgmod.client.gear.RuneScreen;
import dev.itzgamesgd.rpgmod.client.gear.SmithingScreen;
import dev.itzgamesgd.rpgmod.client.gear.smithing.SmithingAnimation;
import dev.itzgamesgd.rpgmod.client.gear.smithing.SmithingDevConfig;
import dev.itzgamesgd.rpgmod.client.gear.smithing.SmithingProposal;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

/**
 * Captures every smithing proposal (A–E) across all required scenes (lacking, ready, hover, enhance animation frames,
 * breakthrough animation frames, max level, E vs S grade), plus classic default, rune equip/combine glowing moments,
 * and world-space growth VFX. Opt-in with {@code -Drpgmod.growthview=true}.
 */
public final class GrowthVfxClientTest implements FabricClientGameTest {
    private static final float[] FRAME_POINTS = {0.10F, 0.28F, 0.48F, 0.64F, 0.80F, 0.94F};

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.growthview")) {
            System.out.println("RPG_GROWTHVIEW_SKIPPED (set -Drpgmod.growthview=true to run)");
            return;
        }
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

            // 1. Capture Before (default smithing screen).
            run(server,
                    "execute as @a run rpgmod ui smithing default",
                    "execute as @a run rpgmod smith set 2 1",
                    "execute as @a run rpgmod smith supply",
                    "execute as @a run rpgmod smith open");
            waitSmithing(context);
            context.takeScreenshot("growth-default-ready");
            closeScreen(context);

            // 2. Capture all 5 proposals (A–E) across all required scenes.
            for (SmithingProposal proposal : List.of(SmithingProposal.A, SmithingProposal.B, SmithingProposal.C, SmithingProposal.D, SmithingProposal.E)) {
                captureProposal(context, server, proposal);
            }

            // Reset dev config to default after testing proposals.
            context.runOnClient(c -> SmithingDevConfig.set(SmithingProposal.DEFAULT));

            // 3. Capture Rune Equip & Rune Combine glowing moments!
            captureRuneGlows(context, server);

            // 4. Capture World-space Growth VFX in 3rd-person view.
            captureWorldVfx(context, server);

            System.out.println("RPG_GROWTHVIEW_COMPLETE");
        }
    }

    private static void captureProposal(ClientGameTestContext context, TestDedicatedServerContext server, SmithingProposal proposal) {
        String id = proposal.id();
        run(server, "execute as @a run rpgmod ui smithing " + id);
        context.waitFor(c -> SmithingDevConfig.current() == proposal);

        // Scene 1: Lacking materials (E grade +2, 0 gold & 0 scrap).
        server.runOnServer(s -> {
            var p = RpgWorldView.player(s);
            PlayerProfiles.of(s).update(p.getUUID(), prof -> prof.withMoney("gold", 0));
            Materials.take(p, "iron_scrap", Materials.count(p, "iron_scrap"));
        });
        run(server, "execute as @a run rpgmod smith set 2 1", "execute as @a run rpgmod smith open");
        waitSmithing(context);
        context.runOnClient(c -> ((SmithingScreen) c.gui.screen()).setCaptureOverrides(1.2F, false));
        context.waitTicks(3);
        context.takeScreenshot("growth-p" + id + "-01-lacking");

        // Scene 2: Ready (materials & gold sufficient, E grade +2).
        run(server, "execute as @a run rpgmod smith supply", "execute as @a run rpgmod smith open");
        waitSmithing(context);
        context.runOnClient(c -> ((SmithingScreen) c.gui.screen()).setCaptureOverrides(1.8F, false));
        context.waitTicks(3);
        context.takeScreenshot("growth-p" + id + "-02-ready");

        // Scene 3: Button hovered.
        context.runOnClient(c -> ((SmithingScreen) c.gui.screen()).setCaptureOverrides(2.4F, true));
        context.waitTicks(3);
        context.takeScreenshot("growth-p" + id + "-03-hover");

        // Scene 4: Enhance animation (+2 -> +3) — 6 deterministic frames for GIF + highlight shot.
        ItemStack eWeapon = context.computeOnClient(c -> c.player.getMainHandItem().copy());
        for (int f = 0; f < FRAME_POINTS.length; f++) {
            float p = FRAME_POINTS[f];
            context.runOnClient(c -> {
                SmithingScreen s = (SmithingScreen) c.gui.screen();
                s.setCaptureOverrides(3.0F + p * 1.9F, false);
                s.animation().freezeForCapture(SmithingAnimation.Phase.ENHANCING,
                        new WeaponState(0, 2, false), new WeaponState(0, 3, false), eWeapon, eWeapon, p);
            });
            context.waitTicks(2);
            context.takeScreenshot("growth-p" + id + "-04-enhance-f" + f);
        }

        // Verify click-to-skip finishes the animation immediately.
        context.runOnClient(c -> {
            SmithingScreen s = (SmithingScreen) c.gui.screen();
            s.animation().startEnhance(new WeaponState(0, 2, false), new WeaponState(0, 3, false), eWeapon, eWeapon);
        });
        context.waitTicks(1);
        double[] center = context.computeOnClient(c -> {
            double scale = c.getWindow().getGuiScale();
            return new double[] {c.gui.screen().width * 0.5 * scale, c.gui.screen().height * 0.5 * scale};
        });
        context.getInput().setCursorPos(center[0], center[1]);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(2);
        boolean stillPlaying = context.computeOnClient(c -> ((SmithingScreen) c.gui.screen()).animation().isPlaying());
        if (stillPlaying) throw new AssertionError("proposal " + id + ": clicking should skip animation immediately");

        // Scene 5: Breakthrough animation (E +10 -> D +0) — 6 deterministic frames.
        server.runOnServer(s -> QuestSkips.to(RpgWorldView.player(s), "spreading_stones", 0));
        run(server, "execute as @a run rpgmod smith set 10 1", "execute as @a run rpgmod smith supply", "execute as @a run rpgmod smith open");
        waitSmithing(context);
        ItemStack dWeapon = eWeapon.copy();
        dWeapon.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(1.0F), List.of(), List.of(), List.of()));
        for (int f = 0; f < FRAME_POINTS.length; f++) {
            float p = FRAME_POINTS[f];
            context.runOnClient(c -> {
                SmithingScreen s = (SmithingScreen) c.gui.screen();
                s.setCaptureOverrides(5.0F + p * 2.35F, false);
                s.animation().freezeForCapture(SmithingAnimation.Phase.BREAKTHROUGH,
                        new WeaponState(0, 10, false), new WeaponState(1, 0, false), eWeapon, dWeapon, p);
            });
            context.waitTicks(2);
            context.takeScreenshot("growth-p" + id + "-05-breakthrough-f" + f);
        }

        // Scene 6: Max level reached (D +10 finished).
        run(server, "execute as @a run rpgmod smith set 10 2", "execute as @a run rpgmod smith open");
        waitSmithing(context);
        context.runOnClient(c -> {
            SmithingScreen s = (SmithingScreen) c.gui.screen();
            s.animation().finishImmediately();
            s.setCaptureOverrides(4.2F, false);
        });
        context.waitTicks(3);
        context.takeScreenshot("growth-p" + id + "-06-max");

        // Scene 7: High Grade (S grade +9) visual contrast vs Low Grade (E grade).
        context.runOnClient(c -> {
            ItemStack sWeapon = dWeapon.copy();
            sWeapon.set(DataComponents.CUSTOM_NAME, Component.literal("모험가의 검 S +9").withStyle(st -> st.withItalic(false)));
            SmithingView sView = new SmithingView(sWeapon, Optional.empty(), new WeaponState(5, 9, false), 10, 82.0, 96.0,
                    Optional.empty(), List.of(), true, Component.translatable("screen.rpgmod.smithing.never_fails"));
            SmithingScreen preview = new SmithingScreen(GearModule.smithingWindow().type(), sView);
            preview.setCaptureOverrides(2.0F, false);
            c.gui.setScreen(preview);
        });
        context.waitTicks(3);
        context.takeScreenshot("growth-p" + id + "-07-grade-s");
        closeScreen(context);
    }

    private static void captureRuneGlows(ClientGameTestContext context, TestDedicatedServerContext server) {
        run(server,
                "execute as @a run rpgmod smith set 0 2",
                "rpgmod rune clear @a",
                "rpgmod rune give @a fire_1",
                "rpgmod rune give @a fire_1",
                "rpgmod rune give @a lightning_1");
        context.waitTicks(5);
        // Rune Equip Window glow moment.
        context.getInput().pressKey(InputConstants.KEY_1);
        context.waitTicks(4);
        context.getInput().pressKey(InputConstants.KEY_G);
        context.waitFor(c -> c.gui.screen() instanceof RuneEquipScreen);
        context.waitTicks(4);
        ScreenClicks.rune(context, "fire_1");
        context.waitTicks(3);
        ScreenClicks.click(context, "장착");
        context.waitTicks(4);
        context.takeScreenshot("growth-rune-equip-glow");
        closeScreen(context);

        // Rune Combine result slot flash moment.
        context.getInput().pressKey(InputConstants.KEY_K);
        context.waitFor(c -> c.gui.screen() instanceof StatusScreen);
        ScreenClicks.click(context, "룬");
        context.waitFor(c -> c.gui.screen() instanceof RuneScreen);
        context.waitTicks(4);
        ScreenClicks.rune(context, "fire_1");
        context.waitTicks(2);
        ScreenClicks.click(context, "합성");
        context.waitTicks(2);
        ScreenClicks.click(context, "한 번 더");
        context.waitTicks(4);
        context.takeScreenshot("growth-rune-combine-glow");
        closeScreen(context);
    }

    private static void captureWorldVfx(ClientGameTestContext context, TestDedicatedServerContext server) {
        context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        context.waitTicks(6);
        for (String[] item : new String[][] {
                {"enhance_spark", "growth-world-enhance"},
                {"breakthrough_ring", "growth-world-breakthrough"},
                {"rune_infuse_fire", "growth-world-rune-fire"},
                {"rune_infuse_lightning", "growth-world-rune-lightning"},
                {"level_up", "growth-world-level-up"}
        }) {
            run(server, "execute as @a run rpgmod vfx growth " + item[0]);
            context.waitTicks(6);
            context.takeScreenshot(item[1]);
            context.waitTicks(22);
        }
        context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
    }

    private static void waitSmithing(ClientGameTestContext context) {
        context.waitFor(c -> c.gui.screen() instanceof SmithingScreen);
        context.waitTicks(5);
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
