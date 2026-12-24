package dev.itzgamesgd.rpgmod.gametest.playloop;

import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/**
 * First join (decision 0017): the class selection screen opens by itself, the player picks the swordsman, and the
 * swordsman's kit arrives with the class weapon in hand. The pick goes through the same command the screen's button
 * runs, so the server decides exactly as it does for a click.
 */
final class ClassStep implements PlayLoopStep {
    @Override
    public String id() {
        return "class";
    }

    @Override
    public String description() {
        return "직업 선택: 처음 접속하면 열리는 직업 선택 화면을 찍고, 기사를 골라 시작 장비를 받는다";
    }

    @Override
    public void run(PlayLoop loop) {
        boolean shown = false;
        for (int i = 0; i < 60 && !shown; i++) {
            loop.client().waitTicks(5);
            shown = loop.server().computeOnServer(s -> ClassSelection.current().wasShown(PlayLoop.player(s).getUUID()));
        }
        if (!shown) throw new AssertionError("the class selection screen should open by itself after joining");
        loop.connection().waitForClientboundPackets();
        loop.client().waitTicks(20);
        loop.shot("select");

        // Look at a class that is not open, come back, change your mind once, then start.
        ScreenClicks.click(loop.client(), "창술사");
        loop.shot("locked");
        ScreenClicks.click(loop.client(), "기사");
        ScreenClicks.click(loop.client(), "이 직업으로 시작");
        loop.shot("confirm");
        ScreenClicks.click(loop.client(), "다시 선택");
        ScreenClicks.click(loop.client(), "이 직업으로 시작");
        ScreenClicks.click(loop.client(), "시작");
        Optional<String> chosen = Optional.empty();
        for (int i = 0; i < 40 && chosen.isEmpty(); i++) {
            loop.client().waitTicks(5);
            chosen = loop.server().computeOnServer(s ->
                    ClassSelection.current().choice().classOf(s, PlayLoop.player(s).getUUID()));
        }
        if (!chosen.equals(Optional.of("swordsman"))) {
            throw new AssertionError("the server should record the swordsman after the pick, got " + chosen);
        }
        loop.connection().waitForClientboundPackets();
        loop.client().waitFor(c -> c.gui.screen() == null);
        loop.client().waitTicks(10);
        Optional<String> inHand = loop.client().computeOnClient(c -> ItemMarks.classWeapon(c.player.getMainHandItem()));
        if (!inHand.equals(Optional.of("swordsman"))) {
            throw new AssertionError("the swordsman's class weapon should be in the main hand, got " + inHand);
        }
        loop.shot("weapon");

        loop.client().setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        loop.client().waitForScreen(InventoryScreen.class);
        loop.client().waitTicks(4);
        loop.shot("kit");
        loop.client().setScreen(() -> null);
        loop.client().waitTicks(4);
    }
}
