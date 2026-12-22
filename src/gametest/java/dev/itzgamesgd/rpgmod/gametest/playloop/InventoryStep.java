package dev.itzgamesgd.rpgmod.gametest.playloop;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/** Opens and closes the survival inventory screen. Experiments that add items or UI capture them here or after. */
final class InventoryStep implements PlayLoopStep {
    @Override
    public String id() {
        return "inventory";
    }

    @Override
    public String description() {
        return "인벤토리: 인벤토리 화면을 열어 찍고 닫는다";
    }

    @Override
    public void run(PlayLoop loop) {
        loop.client().setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        loop.client().waitForScreen(InventoryScreen.class);
        loop.client().waitTicks(4);
        loop.shot("open");
        loop.client().setScreen(() -> null);
        loop.client().waitTicks(4);
    }
}
