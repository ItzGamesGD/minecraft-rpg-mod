package dev.itzgamesgd.rpgmod.gametest.playloop;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.gear.SmithingScreen;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/** The smithing window (decision 0024), opened by command until the smith exists: crack the sword, mend it, raise it once more. */
final class SmithStep implements PlayLoopStep {
    @Override
    public String id() {
        return "smith";
    }

    @Override
    public String description() {
        return "강화: 금 간 검을 첫 강화로 고치고 한 번 더 강화한다 (강화 창)";
    }

    @Override
    public void run(PlayLoop loop) {
        // Earlier steps may have smithed already.
        smith(loop, "set 0");
        smith(loop, "crack");
        expect(loop, new WeaponState(0, true));
        loop.server().runOnServer(s -> Materials.ids().forEach(id -> Materials.take(PlayLoop.player(s), id, Materials.count(PlayLoop.player(s), id))));
        smith(loop, "open");
        loop.client().waitForScreen(SmithingScreen.class);
        loop.shot("cracked");
        // Too little: the button is off, so nothing may happen.
        ScreenClicks.click(loop.client(), "수리 후 +1 강화");
        expect(loop, new WeaponState(0, true));
        smith(loop, "supply");
        smith(loop, "open");
        loop.shot("ready");
        ScreenClicks.click(loop.client(), "수리 후 +1 강화");
        loop.connection().waitForServerboundPackets();
        expect(loop, new WeaponState(1, false));
        smith(loop, "supply");
        smith(loop, "open");
        ScreenClicks.click(loop.client(), "+2 강화");
        loop.connection().waitForServerboundPackets();
        expect(loop, new WeaponState(2, false));
        loop.shot("raised");
        smith(loop, "set 10");
        smith(loop, "open");
        loop.shot("maximum");
        smith(loop, "set 2");
        loop.client().getInput().pressKey(InputConstants.KEY_ESCAPE);
        loop.client().waitFor(c -> c.gui.screen() == null);

        loop.client().setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        loop.client().waitForScreen(InventoryScreen.class);
        double[] sword = loop.client().computeOnClient(c -> {
            double scale = c.getWindow().getGuiScale();
            // The first hotbar slot of the 176 x 166 inventory window.
            return new double[] {(c.getWindow().getGuiScaledWidth() / 2.0 - 88 + 16) * scale,
                    (c.getWindow().getGuiScaledHeight() / 2.0 - 83 + 150) * scale};
        });
        loop.client().getInput().setCursorPos(sword[0], sword[1]);
        loop.client().waitTicks(4);
        loop.shot("tooltip");
        loop.client().setScreen(() -> null);
        loop.client().waitTicks(4);
    }

    private static void smith(PlayLoop loop, String action) {
        loop.command("execute as @a run rpgmod smith " + action);
        loop.connection().waitForClientboundPackets();
        loop.client().waitTicks(4);
    }

    private static void expect(PlayLoop loop, WeaponState wanted) {
        WeaponState now = loop.server().computeOnServer(s -> GearModule.smithing().state(PlayLoop.player(s)));
        if (!now.equals(wanted)) throw new AssertionError("the weapon should be " + wanted + ", got " + now);
    }
}
