package dev.itzgamesgd.rpgmod.gametest.playloop;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.gear.SmithingScreen;
import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;

/** The smith (decision 0026): right click, the dialogue, the window, and walking away from it. */
final class SmithNpcStep implements PlayLoopStep {
    @Override
    public String id() {
        return "npc";
    }

    @Override
    public String description() {
        return "대장장이: 우클릭해 말을 걸고 강화 창을 열어 강화한다. 멀어지면 창이 닫힌다";
    }

    @Override
    public void run(PlayLoop loop) {
        loop.command("execute as @a run rpgmod smith set 0");
        loop.command("execute as @a run rpgmod smith supply");
        // Stand on the platform looking south, with the smith two blocks ahead facing back.
        loop.command("tp @a 0.5 " + (PlayLoop.FLOOR_Y + 1) + " 0.5 0 0");
        loop.command("execute as @a at @s positioned ~ ~ ~2 rotated 180 0 run rpgmod npc summon royal_smith");
        loop.client().runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
        loop.connection().waitForClientboundPackets();
        loop.client().waitTicks(20);
        loop.shot("smith");
        loop.client().getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        loop.client().waitFor(c -> c.gui.screen() instanceof DialogueScreen);
        loop.client().waitTicks(30);
        loop.shot("dialogue");
        ScreenClicks.click(loop.client(), "검을 잃어버렸어요");
        loop.client().waitTicks(60);
        loop.shot("answer");
        ScreenClicks.click(loop.client(), "검을 강화할게요");
        loop.client().waitFor(c -> c.gui.screen() instanceof SmithingScreen);
        loop.shot("window");
        ScreenClicks.click(loop.client(), "+1 강화");
        loop.connection().waitForServerboundPackets();
        loop.client().waitTicks(4);
        WeaponState now = loop.server().computeOnServer(s -> GearModule.smithing().state(PlayLoop.player(s)));
        if (!now.equals(new WeaponState(1, false))) throw new AssertionError("the smith should have raised the sword, got " + now);

        loop.command("execute as @a run rpgmod smith supply");
        loop.command("execute as @a run rpgmod smith open");
        // Opened by an operator it works anywhere, so ask the smith again and then leave.
        loop.client().getInput().pressKey(InputConstants.KEY_ESCAPE);
        loop.client().waitFor(c -> c.gui.screen() == null);
        loop.client().waitTicks(4);
        loop.client().getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        loop.client().waitFor(c -> c.gui.screen() instanceof DialogueScreen);
        ScreenClicks.click(loop.client(), "검을 강화할게요");
        loop.client().waitFor(c -> c.gui.screen() instanceof SmithingScreen);
        loop.command("tp @a 0.5 " + (PlayLoop.FLOOR_Y + 1) + " -14.5 0 0");
        loop.connection().waitForClientboundPackets();
        loop.client().waitTicks(10);
        ScreenClicks.click(loop.client(), "+2 강화");
        loop.client().waitFor(c -> c.gui.screen() == null);
        now = loop.server().computeOnServer(s -> GearModule.smithing().state(PlayLoop.player(s)));
        if (now.level() != 1) throw new AssertionError("far from the smith nothing should happen, got " + now);
        loop.shot("walked-away");
        loop.command("kill @e[type=minecraft:mannequin]");
    }
}
